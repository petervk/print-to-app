#!/usr/bin/env bash
# Negative tests for the release policy checks (#62): each case must fail, and fail for its own
# reason, so a check that silently stops checking is caught. Runs in CI's "Build and policy checks".
#
# - checkReleaseClasspath rejects a module outside the allowlist, a local JAR and an unresolved
#   dependency (added through scripts/policy-fixtures/extra-dependency.init.gradle).
# - check-apk-permissions.sh rejects an extra permission (with a fake aapt2) and accepts the
#   expected one.
# - check-no-plan-files.sh rejects a leftover plan in .planning/ and accepts a tree without one
#   (#117).
#
# Usage: scripts/test-policy-checks.sh   (from the repository root, with the Android SDK set up)
set -uo pipefail
cd "$(dirname "$0")/.."

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
failed=0

# expect_fail NAME PATTERN COMMAND...: COMMAND must fail and its output must contain PATTERN.
expect_fail() {
  local name="$1" pattern="$2" out
  shift 2
  if out="$("$@" 2>&1)"; then
    echo "FAIL: $name: the check passed"
    failed=1
  elif grep -qF -- "$pattern" <<<"$out"; then
    echo "ok: $name"
  else
    echo "FAIL: $name: it failed, but without \"$pattern\":"
    tail -n 40 <<<"$out"
    failed=1
  fi
}

# expect_pass NAME COMMAND...
expect_pass() {
  local name="$1" out
  shift
  if out="$("$@" 2>&1)"; then
    echo "ok: $name"
  else
    echo "FAIL: $name: the check failed:"
    tail -n 40 <<<"$out"
    failed=1
  fi
}

classpath_with() {
  POLICY_FIXTURE_DEPENDENCY="$1" ./gradlew --quiet --stacktrace \
    --init-script scripts/policy-fixtures/extra-dependency.init.gradle :app:checkReleaseClasspath
}

# An empty but valid JAR.
python3 -c 'import sys, zipfile; zipfile.ZipFile(sys.argv[1], "w").close()' "$tmp/policy-fixture.jar"

expect_fail "classpath: module outside the allowlist" "junit:junit" classpath_with "junit:junit:4.13.2"
expect_fail "classpath: local JAR" "policy-fixture.jar" classpath_with "$tmp/policy-fixture.jar"
expect_fail "classpath: unresolved dependency" "com.example.policy:missing" classpath_with "com.example.policy:missing:1.0"

# A fake aapt2 that reports POLICY_FIXTURE_PERMISSIONS as uses-permission lines.
cat >"$tmp/aapt2" <<'FAKE'
#!/usr/bin/env bash
echo "package: com.spaceklippe.printtoapp"
for p in $POLICY_FIXTURE_PERMISSIONS; do echo "uses-permission: name='$p'"; done
FAKE
chmod +x "$tmp/aapt2"
: >"$tmp/app.apk"

expect_pass "permissions: POST_NOTIFICATIONS only" \
  env AAPT2="$tmp/aapt2" POLICY_FIXTURE_PERMISSIONS="android.permission.POST_NOTIFICATIONS" \
  scripts/check-apk-permissions.sh "$tmp/app.apk"
expect_fail "permissions: extra INTERNET" "android.permission.INTERNET" \
  env AAPT2="$tmp/aapt2" POLICY_FIXTURE_PERMISSIONS="android.permission.POST_NOTIFICATIONS android.permission.INTERNET" \
  scripts/check-apk-permissions.sh "$tmp/app.apk"

mkdir -p "$tmp/tree-clean" "$tmp/tree-plan/.planning"
echo "# Plan" >"$tmp/tree-plan/.planning/117-plan-files.md"

expect_pass "plan files: none left" scripts/check-no-plan-files.sh "$tmp/tree-clean"
expect_fail "plan files: one left in .planning/" ".planning/117-plan-files.md" \
  scripts/check-no-plan-files.sh "$tmp/tree-plan"

if [[ $failed -ne 0 ]]; then
  echo
  echo "A policy check accepted bad input or failed for the wrong reason." >&2
  exit 1
fi
echo
echo "OK: every policy check rejected its bad input."
