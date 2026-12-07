#!/bin/sh
# nemesis-favicon.sh <package.zip> <icon.png> <usb.zip>
# Gives the HMG-API version's NEMESIS package an icon for the NEMESIS Store (and My Packages,
# Package Manager). HMG-API's tools/mknemesismod.sh writes NEMESIS.data with metadata 1.1 and no
# favicon, so its packages show the generic icon. This adds icon.png at the package's top and
# "favicon=icon.png" (metadata 1.2, NEMESIS 05-Packages.md) to NEMESIS.data, then puts the same
# package in the USB zip. The HMG-API mod inside (mod/package.zip) is not touched: nothing
# changes in HMG-API or on the car's screens.
set -eu
abs() { echo "$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"; }
P=$(abs "${1:?package.zip}") I=$(abs "${2:?icon.png}") U=$(abs "${3:?usb.zip}")
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir "$W/p" "$W/u"
(cd "$W/p" && unzip -q "$P")
sed -i -e 's/^version=1\.[01]$/version=1.2/' -e '/^type=/a favicon=icon.png' "$W/p/NEMESIS.data"
grep -q '^version=1\.[2-9]$' "$W/p/NEMESIS.data" && [ "$(grep -c '^favicon=icon.png$' "$W/p/NEMESIS.data")" = 1 ] \
    || { echo "nemesis-favicon: unexpected NEMESIS.data in $P" >&2; exit 1; }
cp "$I" "$W/p/icon.png"
rm -f "$P"
(cd "$W/p" && find . -exec touch -d '2026-01-01 00:00:00' {} + && find . -type f | sed 's#^\./##' | LC_ALL=C sort | zip -X -q "$P" -@)
(cd "$W/u" && unzip -q "$U")
for z in "$W"/u/packages/*.zip; do cp "$P" "$z"; done
rm -f "$U"
(cd "$W/u" && find . -exec touch -d '2026-01-01 00:00:00' {} + && find . -type f | sed 's#^\./##' | LC_ALL=C sort | zip -X -q "$U" -@)
