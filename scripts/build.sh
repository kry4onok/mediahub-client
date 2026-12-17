#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$root"
target=${1:-android}
case "$target" in
  android|all)
    ./gradlew ktlintCheck :shared:testAndroidHostTest :androidApp:assembleDebug --max-workers=1
    ;;
  ios) ;;
  --help|-h)
    echo 'Usage: sh scripts/build.sh [android|ios|all] (default: android)'
    exit 0
    ;;
  *) echo 'Expected android, ios or all' >&2; exit 2 ;;
esac
if [ "$target" = ios ] || [ "$target" = all ]; then
  xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
    -sdk iphonesimulator -configuration Debug \
    -destination 'generic/platform=iOS Simulator' -derivedDataPath build/ios \
    ARCHS=arm64 ONLY_ACTIVE_ARCH=YES CODE_SIGN_IDENTITY=- CODE_SIGNING_REQUIRED=NO build
fi
