#!/usr/bin/env bash
# Fails unless the APK's only permission is POST_NOTIFICATIONS: no permission declared by the app
# or a library, and no other uses-permission. Enforces AGENTS.md's no-network rule.
#
# Usage: scripts/check-apk-permissions.sh path/to/app.apk
# Needs aapt2: $AAPT2, or the newest build-tools under $ANDROID_HOME (or $ANDROID_SDK_ROOT).
set -euo pipefail

apk="${1:?usage: $0 path/to/app.apk}"
[[ -f "$apk" ]] || { echo "No APK at $apk" >&2; exit 2; }

aapt2="${AAPT2:-}"
if [[ -z "$aapt2" ]]; then
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  [[ -n "$sdk" ]] || { echo "Set ANDROID_HOME or AAPT2" >&2; exit 2; }
  aapt2="$(ls -d "$sdk"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1)"
  [[ -n "$aapt2" ]] || { echo "No aapt2 under $sdk/build-tools" >&2; exit 2; }
fi

dump="$("$aapt2" dump permissions "$apk")"
echo "$dump"

# Every line except the package line is a declared permission or a uses-permission(-sdk-23).
found="$(echo "$dump" | grep -v '^package:' | sed -E "s/^([a-z0-9-]+): (name=)?'?([^' ]+)'?.*/\1 \3/" | sort -u)"
expected="uses-permission android.permission.POST_NOTIFICATIONS"

if [[ "$found" != "$expected" ]]; then
  echo
  echo "FAIL: the release APK may only use android.permission.POST_NOTIFICATIONS. Found:" >&2
  echo "$found" >&2
  exit 1
fi
echo
echo "OK: the only permission is POST_NOTIFICATIONS."
