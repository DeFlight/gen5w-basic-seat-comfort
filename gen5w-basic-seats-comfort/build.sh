#!/bin/sh
# Builds Gen5W Basic Seat Comfort into out/, both versions:
#   gen5w-basic-seats-comfort-v<version>.zip                        the HMG-API mod (signed)
#   gen5w-basic-seats-comfort-v<version>-hmgapi-usb.zip             a USB drive for the HMG-API app
#   gen5w-basic-seats-comfort-v<version>-hmgapi-nemesis-package.zip the HMG-API mod as a NEMESIS package
#   gen5w-basic-seats-comfort-v<version>-hmgapi-nemesis-usb.zip     (both only with MKNEMESISMOD; for the
#                                                                    NEMESIS Store, not the release)
#   gen5w-basic-seats-comfort-v<version>-nemesis-only-package.zip   the NEMESIS-only package
#   gen5w-basic-seats-comfort-v<version>-nemesis-only-usb.zip       a USB drive for it
#   SHA256SUMS                                                      the release files
#
# Needs JDK 17 javac (d8 from build-tools 30 fails on JDK 21 classes) and:
#   ANDROID_JAR    android.jar for API 19 (Android 4.4)
#   BUILD_TOOLS    an Android build-tools folder (d8, aapt, zipalign, apksigner)
#   APP_KEYSTORE   keystore (.p12) that signs the app; APP_KEYSTORE_PASS its password
#   HMGAPI_CP      classpath holding hmgapi.engine.Signing (HMG-API's mod SDK)
#   MOD_KEY        the mod's HMG-API author key
#   MKNEMESISMOD   HMG-API's tools/mknemesismod.sh (optional: the HMG-API version's NEMESIS zips)
# Keys never go in this repository.
set -eu
cd "$(dirname "$0")"
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}" "${APP_KEYSTORE:?}" "${APP_KEYSTORE_PASS:?}" "${HMGAPI_CP:?}" "${MOD_KEY:?}"
JAVAC=${JAVAC:-javac}
ID=gen5w-basic-seats-comfort
V=$(sed -n 's/.*"version": *"\([^"]*\)".*/\1/p' mod.json | head -1)
B=out/build
rm -rf out && mkdir -p $B/root/cls $B/root/dex $B/mod/app $B/mod/svc $B/mod/icon $B/usb/HMGAPI/updates

# the app, one build per version: Route.NEMESIS_ONLY (files) or not (HMG-API's settings)
app() {   # app <work dir> <nemesis-only: true|false> <out apk>
    W=$1
    rm -rf $W && mkdir -p $W/src $W/cls $W/dex
    cp -r app/java/. $W/src/
    if [ "$2" = true ]; then
        sed -i 's/NEMESIS_ONLY = false/NEMESIS_ONLY = true/' $W/src/com/deflight/comfort/Route.java
        # HMG-API's connection isn't in this build at all: a stand-in that can't connect to anything
        printf 'package com.deflight.comfort;\nfinal class Daemon {\n    private Daemon() {}\n    static String settingGet() throws java.io.IOException { throw new java.io.IOException("not in the NEMESIS-only build"); }\n    static void settingSet(String json) throws java.io.IOException { throw new java.io.IOException("not in the NEMESIS-only build"); }\n}\n' > $W/src/com/deflight/comfort/Daemon.java
    else
        cp common/com/deflight/comfort/Daemon.java $W/src/com/deflight/comfort/
    fi
    $JAVAC --release 8 -encoding UTF-8 -nowarn -cp "$ANDROID_JAR" -d $W/cls $(find $W/src -name '*.java')
    (cd $W/cls && jar cf ../classes.jar .)
    "$BUILD_TOOLS/d8" --min-api 19 --lib "$ANDROID_JAR" --output $W/dex $W/classes.jar
    "$BUILD_TOOLS/aapt" package -f -M app/AndroidManifest.xml -S app/res -I "$ANDROID_JAR" -F $W/unsigned.apk
    (cd $W/dex && "$BUILD_TOOLS/aapt" add ../unsigned.apk classes.dex >/dev/null)
    "$BUILD_TOOLS/zipalign" -f 4 $W/unsigned.apk $W/aligned.apk
    "$BUILD_TOOLS/apksigner" sign --v4-signing-enabled false --ks "$APP_KEYSTORE" --ks-pass "pass:$APP_KEYSTORE_PASS" \
        --out $3 $W/aligned.apk
}

# the service (both versions; it picks by HMGAPI_MOD)
$JAVAC --release 8 -encoding UTF-8 -nowarn -cp "$ANDROID_JAR" -d $B/root/cls $(find root/java common -name '*.java')
(cd $B/root/cls && jar cf ../classes.jar .)
"$BUILD_TOOLS/d8" --min-api 19 --lib "$ANDROID_JAR" --output $B/root/dex $B/root/classes.jar
(cd $B/root/dex && jar cfM ../comfort.jar classes.dex)

# the HMG-API mod, fixed timestamps so the same sources give the same bytes
app $B/app-hmgapi false $B/mod/app/Comfort.apk
cp $B/root/comfort.jar mod.json settings.json $B/mod/ && cp svc/comfort.sh $B/mod/svc/ && cp icon/icon*.png $B/mod/icon/
java -cp "$HMGAPI_CP" hmgapi.engine.Signing sign $B/mod "$MOD_KEY"
(cd $B/mod && find . -exec touch -d '2026-01-01 00:00:00' {} + && \
    zip -X -q ../../$ID-v$V.zip META-HMGAPI/manifest.json META-HMGAPI/signature \
        app/Comfort.apk comfort.jar svc/comfort.sh mod.json settings.json icon/*.png)
cp out/$ID-v$V.zip $B/usb/HMGAPI/updates/
(cd $B/usb && zip -r -q ../../$ID-v$V-hmgapi-usb.zip HMGAPI)
if [ -n "${MKNEMESISMOD:-}" ]; then
    sh "$MKNEMESISMOD" "$PWD/out/$ID-v$V.zip" "$PWD/$B/nemesis" >/dev/null
    mv $B/nemesis/*-nemesis.zip out/$ID-v$V-hmgapi-nemesis-usb.zip
    mv $B/nemesis/*-nemesis-package.zip out/$ID-v$V-hmgapi-nemesis-package.zip
    # the NEMESIS Store's icon, on the NEMESIS package only (HMG-API's tool adds none)
    sh tools/nemesis-favicon.sh out/$ID-v$V-hmgapi-nemesis-package.zip icon/icon.png out/$ID-v$V-hmgapi-nemesis-usb.zip
fi

# the NEMESIS-only package (no HMG-API)
N=$B/nemesis-only/pkg && mkdir -p $N/app $N/bin $B/nemesis-only/usb/packages
app $B/app-nemesis true $N/app/Comfort.apk
cp $B/root/comfort.jar $N/bin/
sed "s/@VERSION@/$V/g" pkg/NEMESIS.data.in > $N/NEMESIS.data
cp -r pkg/svc pkg/scripts $N/ && chmod 755 $N/svc/*.sh $N/scripts/*.sh
cp icon/icon.png $N/icon.png   # favicon: the Store, My Packages and Package Manager
(cd $N && find . -exec touch -d '2026-01-01 00:00:00' {} + && find . -type f | LC_ALL=C sort | sed 's|^\./||' | TZ=UTC zip -X -D -q ../../../$ID-v$V-nemesis-only-package.zip -@)
cp out/$ID-v$V-nemesis-only-package.zip $B/nemesis-only/usb/packages/deflight.comfort.zip
printf '[nemesis]\nversion=1.0\ntype=install\npath=packages/deflight.comfort.zip\n' > $B/nemesis-only/usb/NEMESIS.data
(cd $B/nemesis-only/usb && TZ=UTC zip -X -D -q -r ../../../$ID-v$V-nemesis-only-usb.zip NEMESIS.data packages)

# the release: not the HMG-API version's NEMESIS zips (those are for the NEMESIS Store)
(cd out && sha256sum $(ls $ID-v$V*.zip | grep -v -- -hmgapi-nemesis-) > SHA256SUMS && cat SHA256SUMS)
