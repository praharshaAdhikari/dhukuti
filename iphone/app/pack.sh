#!/bin/bash
# Makes the app from what Gradle built, on a Mac: pack.sh <IosArm64|IosSimulatorArm64>
# For an iPhone it also makes Dhukuti.ipa, which whoever installs it signs with their own Apple ID.
set -euo pipefail; cd "$(dirname "$0")/.."
case $1 in IosArm64) p=iPhoneOS;; IosSimulatorArm64) p=iPhoneSimulator;; *) exit 2;; esac
out=build/app/$1; app=$out/Payload/Dhukuti.app; rm -rf "$out"; mkdir -p "$app"
t=$(tr '[:upper:]' '[:lower:]' <<<"${1:0:1}")${1:1}
cp "build/bin/$t/releaseExecutable/Dhukuti.kexe" "$app/Dhukuti"; strip -x "$app/Dhukuti" 2>/dev/null || true
cp ../app/src/main/res/font/*.ttf app/Icon@2x.png app/Icon@3x.png app/Info.plist "$app"
set_() { /usr/libexec/PlistBuddy -c "Add :$1 $2 $3" "$app/Info.plist"; }
v() { sed -nE "s/^ *$1 '?([0-9.]+)'?$/\1/p" ../app/build.gradle; }
set_ CFBundleShortVersionString string "$(v versionName)"; set_ CFBundleVersion string "$(v versionCode)"
set_ MinimumOSVersion string "$(vtool -show-build "$app/Dhukuti" | awk '/minos/ {print $2; exit}')"
set_ CFBundleSupportedPlatforms array ""; set_ CFBundleSupportedPlatforms:0 string $p
plutil -lint "$app/Info.plist"; codesign --force --sign - "$app"
if [ $1 = IosArm64 ]; then (cd "$out" && zip -qry Dhukuti.ipa Payload); fi
du -sh "$out"/*
