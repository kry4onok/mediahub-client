#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
if [ "$#" -ne 2 ]; then
  echo 'Usage: sh scripts/run.sh android EMULATOR_SERIAL | ios BOOTED_SIMULATOR_UDID'
  echo 'Build first; start the selected emulator/simulator before running this script.'
  exit 2
fi
case "$1" in
  android)
    sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Library/Android/sdk"}}
    "$sdk/platform-tools/adb" -s "$2" install -r "$root/androidApp/build/outputs/apk/debug/androidApp-debug.apk"
    "$sdk/platform-tools/adb" -s "$2" shell am start -n io.github.kry4onok.mediahub.client/.MainActivity
    ;;
  ios)
    xcrun simctl install "$2" "$root/build/ios/Build/Products/Debug-iphonesimulator/MediaHub.app"
    xcrun simctl launch "$2" io.github.kry4onok.mediahub.client
    ;;
  *) echo 'Expected android or ios' >&2; exit 2 ;;
esac
