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
# An iPhone knows a swipe back by a mark on the touch that says it came from the edge, not by where it starts. Maestro can't send one, AXe can.
if [[ " ${*:-2-friend} " = *" 2-friend "* ]]; then
    mkdir -p build/axe; curl -fsSL -o build/axe.tgz https://github.com/cameroncooke/AXe/releases/download/v2.4.1/AXe-macOS-v2.4.1-universal.tar.gz
    echo "8863d3a5dea5d03347dcea593591556b71dec601b307135e659ac1848eb951bb  build/axe.tgz" | shasum -a 256 -c; tar xzf build/axe.tgz -C build/axe
fi
# AXe only swipes if it saw the screen within the last second, which a busy Mac can miss. It sends nothing when it refuses, so trying again can't swipe twice.
edge() { for i in 1 2 3 4 5 6 7 8; do build/axe/axe gesture swipe-from-left-edge --edge-inset 2 --delta 4 --udid $phone "$@" 2>&1 | tee "$out/axe.txt"; grep -q "No input was sent" "$out/axe.txt" || return 0; sleep 2; done; echo "The swipe was never sent"; bad=1; }
back() {
    # A swipe stops 20 short of the width it's told, so this one goes a quarter of the way.
    edge --screen-width 120 --screen-height 852 --duration 2.5; sleep 2; xcrun simctl io $phone screenshot "$out/2-after-short-drag.png"
    edge --duration 0.9; sleep 2
}
set +e
for n in ${*:-$(cd flows; ls *.yaml | sed s/.yaml//)}; do
    f=flows/$n.yaml; real=; [ $n = 6-import ] && real=-real
    xcrun simctl terminate $phone $id 2>/dev/null
    # Someone new: nothing left over from the sample payments in the flows before.
    [ $real ] && { xcrun simctl uninstall $phone $id; xcrun simctl install $phone "$app"; }
    xcrun simctl launch --console-pty $phone $id $real > "$out/$n.log" 2>&1 & sleep 6
    xcrun simctl io $phone recordVideo --codec h264 --force "$out/$n.mp4" 2>/dev/null & film=$!; sleep 1
    play() { maestro --udid=$phone test --test-output-dir "$out/$n" "$1" || { bad=1; xcrun simctl io $phone screenshot "$out/$n-failed.png"; maestro --udid=$phone hierarchy > "$out/$n-failed.json" 2>/dev/null; }; }
    play $f
    # Maestro mustn't be running during the swipes: it reads the screen all the time, which slows AXe down.
    [ -f flows/then/$n.yaml ] && { back; play flows/then/$n.yaml; }
    sleep 1; find "$out/$n" -name device-simulator.log -delete; kill -INT $film; wait $film
done
cp ~/Library/Logs/DiagnosticReports/Dhukuti* "$out" 2>/dev/null
exit $bad
