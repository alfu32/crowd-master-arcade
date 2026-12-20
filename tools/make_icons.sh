#!/bin/sh
# Renders assets/appicon.svg into every icon the packages use. Needs python3-gi with librsvg, and ImageMagick for the .ico.
set -eu
cd "$(dirname "$0")/.."
render() { /usr/bin/python3 tools/render_svg.py assets/appicon.svg "$1" "$2"; }
render 1024 assets/appicon.png
render 512 snap/gui/icon.png
mkdir -p core/src/main/resources/icons assets/icons assets/msix
for s in 16 24 32 48 64 128 256 512; do render "$s" "assets/icons/icon-$s.png"; done
for s in 32 64 128; do cp "assets/icons/icon-$s.png" "core/src/main/resources/icons/"; done
convert assets/icons/icon-16.png assets/icons/icon-24.png assets/icons/icon-32.png assets/icons/icon-48.png \
  assets/icons/icon-64.png assets/icons/icon-128.png assets/icons/icon-256.png assets/appicon.ico
render 44 assets/msix/Square44x44Logo.png
render 150 assets/msix/Square150x150Logo.png
render 50 assets/msix/StoreLogo.png
render 300 store/msstore/logo-300x300.png
for pair in mdpi:48 hdpi:72 xhdpi:96 xxhdpi:144 xxxhdpi:192; do
  dir="android/src/main/res/mipmap-${pair%:*}"
  render "${pair#*:}" "$dir/ic_launcher.png"
  render "${pair#*:}" "$dir/ic_launcher_round.png"
done
