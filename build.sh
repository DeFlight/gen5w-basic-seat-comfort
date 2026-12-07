#!/bin/sh
# Builds Gen5W Basic Seat Comfort (NEMESIS only) into out/:
#   gen5w-basic-seats-comfort-v<version>-nemesis-only-package.zip   the NEMESIS package
#   gen5w-basic-seats-comfort-v<version>-nemesis-only-usb.zip       a USB drive for it
#   SHA256SUMS
# Needs JDK 17 javac (d8 from build-tools 30 fails on JDK 21 classes) and:
#   ANDROID_JAR (API 19), BUILD_TOOLS (d8, aapt, zipalign, apksigner), APP_KEYSTORE / APP_KEYSTORE_PASS
set -eu
cd "$(dirname "$0")"
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}" "${APP_KEYSTORE:?}" "${APP_KEYSTORE_PASS:?}"
JAVAC=${JAVAC:-javac}
V=1.1.0
B=out/build
rm -rf out && mkdir -p $B/app/cls $B/app/dex $B/root/cls $B/root/dex $B/pkg/app $B/pkg/bin $B/usb/packages

$JAVAC --release 8 -encoding UTF-8 -nowarn -cp "$ANDROID_JAR" -d $B/app/cls $(find app/java -name '*.java')
(cd $B/app/cls && jar cf ../classes.jar .)
"$BUILD_TOOLS/d8" --min-api 19 --lib "$ANDROID_JAR" --output $B/app/dex $B/app/classes.jar
"$BUILD_TOOLS/aapt" package -f -M app/AndroidManifest.xml -S app/res -I "$ANDROID_JAR" -F $B/app/unsigned.apk
(cd $B/app/dex && "$BUILD_TOOLS/aapt" add ../unsigned.apk classes.dex >/dev/null)
"$BUILD_TOOLS/zipalign" -f 4 $B/app/unsigned.apk $B/app/aligned.apk
"$BUILD_TOOLS/apksigner" sign --v4-signing-enabled false --ks "$APP_KEYSTORE" --ks-pass "pass:$APP_KEYSTORE_PASS" \
    --out $B/pkg/app/Comfort.apk $B/app/aligned.apk

$JAVAC --release 8 -encoding UTF-8 -nowarn -cp "$ANDROID_JAR" -d $B/root/cls $(find root/java -name '*.java')
(cd $B/root/cls && jar cf ../classes.jar .)
"$BUILD_TOOLS/d8" --min-api 19 --lib "$ANDROID_JAR" --output $B/root/dex $B/root/classes.jar
(cd $B/root/dex && jar cfM ../../pkg/bin/comfort.jar classes.dex)

sed "s/@VERSION@/$V/g" pkg/NEMESIS.data.in > $B/pkg/NEMESIS.data
cp -r pkg/svc $B/pkg/ && chmod 755 $B/pkg/svc/*.sh
cp app/res/drawable/ic_launcher.png $B/pkg/icon.png   # favicon: the Store, My Packages and Package Manager
P=gen5w-basic-seats-comfort-v$V-nemesis-only-package.zip
(cd $B/pkg && find . -exec touch -d '2026-01-01 00:00:00' {} + && find . -type f | LC_ALL=C sort | sed 's|^\./||' | TZ=UTC zip -X -D -q ../../$P -@)
cp out/$P $B/usb/packages/deflight.comfort.zip
printf '[nemesis]\nversion=1.0\ntype=install\npath=packages/deflight.comfort.zip\n' > $B/usb/NEMESIS.data
(cd $B/usb && TZ=UTC zip -X -D -q -r ../../gen5w-basic-seats-comfort-v$V-nemesis-only-usb.zip NEMESIS.data packages)
(cd out && sha256sum *.zip > SHA256SUMS && cat SHA256SUMS)
