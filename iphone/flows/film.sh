#!/bin/bash
# Taps through the app on a simulated iPhone 15 and films each flow, on a Mac: film.sh [flow...]
# The videos and pictures land in build/film. Everything in them is made up.
cd "$(dirname "$0")/.."; out=$PWD/build/film; rm -rf "$out"; mkdir -p "$out"
export MAESTRO_CLI_NO_ANALYTICS=true MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true MAESTRO_DISABLE_UPDATE_CHECK=true MAESTRO_DRIVER_STARTUP_TIMEOUT=240000
unzip -qo build/app/IosSimulatorArm64/Dhukuti.ipa -d "$out/.."; app=build/Payload/Dhukuti.app; id=np.dhukuti; bad=0
set -e
phone=$(xcrun simctl create Dhukuti com.apple.CoreSimulator.SimDeviceType.iPhone-15 com.apple.CoreSimulator.SimRuntime.iOS-26-2)
trap 'xcrun simctl delete $phone' EXIT
xcrun simctl boot $phone; xcrun simctl bootstatus $phone -b >/dev/null
xcrun simctl status_bar $phone override --time 9:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
xcrun simctl install $phone "$app"
# A statement in the phone's own files, to choose when importing.
files=$(grep -l group.com.apple.FileProvider.LocalStorage ~/Library/Developer/CoreSimulator/Devices/$phone/data/Containers/Shared/AppGroup/*/.com.apple.mobile_container_manager.metadata.plist | head -1 || true)
if [ -n "$files" ]; then mkdir -p "$(dirname "$files")/File Provider Storage"; cp ../app/src/test/resources/siddhartha.pdf "$(dirname "$files")/File Provider Storage/"; else echo "No folder for the phone's files"; fi
# The window is only for swiping from the edge, which takes a mouse. Without the phone drawn around it.
swiftc -o build/edge flows/edge.swift
defaults write com.apple.iphonesimulator ShowChrome -bool false; open -a Simulator --args -CurrentDeviceUDID $phone; sleep 8
back() {
    until [ -n "$(find "$out/2-friend" -name 2-friend.png 2>/dev/null)" ]; do sleep 1; done; sleep 2
    open -a Simulator; sleep 1; build/edge 5 0.25 2.5; sleep 2; xcrun simctl io $phone screenshot "$out/2-after-short-drag.png"; screencapture -x "$out/2-desktop.png"
    for x in 5 4 7 3; do grep -aq "BACK done" "$out/2-friend.log" || { build/edge $x 0.9 0.9; sleep 4; }; done
}
set +e
for n in ${*:-$(cd flows; ls *.yaml | sed s/.yaml//)}; do
    f=flows/$n.yaml; real=; [ $n = 6-import ] && real=-real
    xcrun simctl terminate $phone $id 2>/dev/null; xcrun simctl launch --console-pty $phone $id $real > "$out/$n.log" 2>&1 & sleep 6
    xcrun simctl io $phone recordVideo --codec h264 --force "$out/$n.mp4" 2>/dev/null & film=$!; sleep 1
    [ $n = 2-friend ] && { back & }
    maestro --udid=$phone test --test-output-dir "$out/$n" "$f" || { bad=1; xcrun simctl io $phone screenshot "$out/$n-failed.png"; maestro --udid=$phone hierarchy > "$out/$n-failed.json" 2>/dev/null; }
    sleep 1; find "$out/$n" -name device-simulator.log -delete; grep -aE "BACK |ASK " "$out/$n.log" | cut -c1-200 | uniq | head -60; kill -INT $film; wait $film
done
cp ~/Library/Logs/DiagnosticReports/Dhukuti* "$out" 2>/dev/null
exit $bad
