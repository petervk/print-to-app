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

if [[ $status -ne 0 ]]; then
  # Print the failure where CI logs show it, without needing to download the artifact.
  echo "::group::Failure: test result XML"
  cat app/build/outputs/androidTest-results/connected/debug/*.xml 2>/dev/null || true
  echo "::endgroup::"
  echo "::group::Failure: test log and UI tree (logcat)"
  grep -E "PrintToShareE2E|TestRunner|AndroidRuntime|printtoshare|[Pp]rint[Ss]pooler|PrintActivity|PrintManager" "$out/logcat.txt" | cut -c1-4000 || true
  echo "::endgroup::"
fi
# Always show how many print taps were needed, so hidden retries are visible.
grep -E "PrintToShareE2E: (print dialog closed|RETRY|FALLBACK|PDF arrived)" "$out/logcat.txt" || true
exit $status
