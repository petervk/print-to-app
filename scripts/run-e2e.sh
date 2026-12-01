#!/usr/bin/env bash
# Runs the tier 4 end-to-end test on a booted emulator, then collects diagnostics into build/e2e/.
# Used by .github/workflows/e2e.yml; also works locally with one emulator or phone attached.
set -u
out=build/e2e
mkdir -p "$out"

adb shell settings delete secure disabled_print_services || true
adb logcat -c || true

status=0
./gradlew --stacktrace :app:connectedDebugAndroidTest || status=$?

adb pull /data/local/tmp/e2e "$out/" || true
adb logcat -d > "$out/logcat.txt" || true
adb shell dumpsys print > "$out/dumpsys-print.txt" || true
exit $status
