#!/usr/bin/env bash
# Runs the tier 4 end-to-end test on a booted emulator, then collects diagnostics into build/e2e/.
# Used by .github/workflows/e2e.yml; also works locally with one emulator and no other device attached.
# Never run it against a phone: it changes system settings.
set -u
out=build/e2e
mkdir -p "$out"

# Refuse anything but a single emulator before changing anything on the device (#66): with two
# devices Gradle tests on both, and adb root and the test's settings changes must never reach a phone.
serials=$(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
if [[ $(printf '%s\n' "$serials" | grep -c .) -ne 1 ]]; then
  echo "run-e2e.sh: connect exactly one emulator and no other device. Found: ${serials:-none}" >&2
  exit 2
fi
# Same test as the instrumented tests' isEmulator(): the emulator's hardware name, or the qemu flag.
hardware=$(adb shell getprop ro.hardware | tr -d '\r')
qemu=$(adb shell getprop ro.kernel.qemu | tr -d '\r')
if [[ $hardware != ranchu && $hardware != goldfish && $qemu != 1 ]]; then
  echo "run-e2e.sh: $serials is not an emulator. Never run this against a phone." >&2
  exit 2
fi

# Root (emulator images allow it) so the watcher below can take thread dumps. The test itself
# enables the print services and puts the list back afterwards.
adb root >/dev/null 2>&1 && sleep 3 && adb wait-for-device || true

# When the test reports a stalled print job (it creates $flag), dump the print spooler's and the
# app's threads, so the log shows what they are waiting on.
flag=/data/local/tmp/e2e/stalled
adb shell rm -f "$flag" || true
(
  while true; do
    if adb shell "[ -e $flag ]" 2>/dev/null; then
      # Every print spooler process (dialog, renderer, PDF tools) plus the app.
      adb shell ps -A -o PID,NAME | grep -E "printspooler|printtoapp" > "$out/processes.txt"
      while read -r pid name; do
        adb shell debuggerd -j "$pid" < /dev/null > "$out/threads-$name.txt" 2>&1
      done < <(tr -d '\r' < "$out/processes.txt")
      adb shell rm -f "$flag"
    fi
    sleep 3
  done
) &
watcher=$!
adb logcat -c || true

status=0
./gradlew --stacktrace :app:connectedDebugAndroidTest || status=$?

kill $watcher 2>/dev/null || true
adb pull /data/local/tmp/e2e "$out/" || true
adb logcat -d > "$out/logcat.txt" || true
adb shell dumpsys print > "$out/dumpsys-print.txt" || true

if [[ $status -ne 0 ]]; then
  # Print the failure where CI logs show it, without needing to download the artifact.
  echo "::group::Failure: test result XML"
  cat app/build/outputs/androidTest-results/connected/debug/*.xml 2>/dev/null || true
  echo "::endgroup::"
  echo "::group::Failure: test log and UI tree (logcat)"
  grep -E "PrintToShareE2E|TestRunner|AndroidRuntime|printtoapp|[Pp]rint[Ss]pooler|PrintActivity|PrintManager" "$out/logcat.txt" | cut -c1-4000 || true
  echo "::endgroup::"
  echo "::group::Failure: print processes"
  cat "$out/processes.txt" 2>/dev/null || true
  echo "::endgroup::"
  for f in "$out"/threads-*.txt; do
    [[ -e "$f" ]] || continue
    echo "::group::Failure: threads, $f"
    # Java frames only; native frames add little here.
    grep -vE "^  native: #" "$f" | head -600
    echo "::endgroup::"
  done
fi
# Always show how many print taps were needed, so hidden retries are visible.
grep -E "PrintToShareE2E: (print dialog (closed|confirmed)|APPROVAL|SLOW|RETRY|FALLBACK|PDF arrived|expanding)" "$out/logcat.txt" || true
exit $status
