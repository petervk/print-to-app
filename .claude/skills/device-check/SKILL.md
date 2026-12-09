---
name: device-check
description: Verify Print to App behaviour on a device or emulator (nightly e2e, e2e.yml dispatch, DeviceChecklistTest, manual checklist). Use when asked to test on a device, check an API level, or sign off a build.
---

# Device checks for Print to App

Peter watches token use. Cheapest first; stop at the first level that answers the question. Details: `docs/TESTING.md` (checklist, API matrix, "Tier 4 status").

## Order of preference

1. **Latest nightly e2e** (`e2e.yml`, API 35 and 36, `main` only): `gh api repos/spaceklippe/print-to-app/actions/workflows/e2e.yml/runs`. Covers every step marked **(automated)** in TESTING.md.
2. **Dispatch `e2e.yml`** for a branch or API 35/36 question: Actions → End-to-end (emulator) → Run workflow. About 13 runner-minutes, 40 min timeout. Use `gh api -X POST repos/spaceklippe/print-to-app/actions/workflows/e2e.yml/dispatches -f ref=BRANCH` and poll.
3. **Local emulator** `Medium_Phone_API_37.0` (emulator-5554), exactly one device connected: `.\gradlew.bat connectedDebugAndroidTest`, optionally `"-Pandroid.testInstrumentationRunnerArguments.class=com.spaceklippe.printtoapp.DeviceChecklistTest"` (add `#testName` for one test). Other API levels (26, 30+, 33+) are by-hand Android Studio emulators.
4. **Remote Control, step by step**: last resort, only for what isn't scriptable (Chrome/Gmail printing, share target receiving the file, notification permission revoke, TalkBack, OEM behaviour). Say which steps you did.

## Safety

- `connectedDebugAndroidTest` on an emulator only. It clears the disabled print services list (restored in tearDown) and turns animations off. `scripts/run-e2e.sh` refuses non-emulators or more than one device.
- Peter has one phone: by-hand testing only there. Any new instrumented test must restore every system setting it changes.
- A device step that can run on an emulator goes in `DeviceChecklistTest` and is marked **(automated)** in TESTING.md.
- Cloud sandbox can't build; CI is the build check. State what wasn't run on a device.

## Known quirks

- **API 36**: the spooler shows "Use Print to App? Your document may pass through one or more servers…" and holds the job in `CREATED` until **OK**. The test handles it with `approveServiceIfAsked()` (logged `APPROVAL`). On a phone, tap OK by hand. API 37 Play Store image doesn't show it.
- **Rare API 36 flake** (about 1 in 3 local runs seen): job reaches `QUEUED` but the service never binds; spooler idle until timeout. The test logs `dumpsys print` as `SLOW` after 8 s. Re-run once; if it recurs, report it under #43 rather than chasing.
- **Chrome**: a `data:` URL typed in the address bar becomes a search. Print real web pages.
- Release builds: no `run-as`; steps marked **(debug only)** are skipped.
- Low storage test is emulator only (`fallocate` on `/sdcard/Download`, remove after).
- Play Protect may prompt on sideload: tap **Don't send**.
- `adb shell` treats `<` and `>` as redirects. Don't run `dumpsys jobscheduler` unfiltered.
- `adb install` over a different signing key fails; uninstall first.

## Report

Say: which level you used, run link or test names, pass/fail, and what remains manual.
