# Notes for coding agents

Read `docs/SPEC.md` first. It is the source of truth for what this app does and why. If a change alters a decision recorded there, update the spec in the same commit. Longer reference (CI detail, planning, debugging, review, verification) is in `docs/AGENT-GUIDE.md`; read the section you need.

## Hard rules

- **No network access.** The only permission is `POST_NOTIFICATIONS`. Never add `INTERNET` or any analytics, crash-reporting or ad SDK. Users print bank and medical documents through this app.
- **SDK levels:** minSdk 26, targetSdk 36, compileSdk = latest stable. Don't lower minSdk. Raise targetSdk only deliberately, after testing the print flow on a real device; compileSdk can follow the newest stable SDK.
- **Dependencies:** `androidx.core` (for `FileProvider`) and Material Components for Android (`com.google.android.material`, Views, for the Material 3 theme and dynamic colour; approved Dec 9, 2026, #165), plus what they pull in (`app/release-classpath-allowlist.txt`). No Jetpack Compose. Prefer platform APIs. Ask before adding any library, AndroidX included. Dependabot opens one grouped PR a month each for Gradle and GitHub Actions; treat them as upgrade requests needing Peter's approval before merge.
- **Files:** print output lives only in `filesDir/prints/` (not the cache: Android clears it when storage is low, #137), is shared via the `FileProvider` (`${applicationId}.files`), and is deleted on dismiss or expiry. `ManifestPolicyTest` pins the exported components and FileProvider scope; exporting anything new needs a spec change.
- **No boot permission.** Don't add `RECEIVE_BOOT_COMPLETED` or `setPersisted(true)` on the cleanup job. A reboot drops the job by design (spec, Manifest section).
- **Licence:** GPL-3.0. No code under an incompatible licence.
- **Play build:** no donation links or prompts (Play policy). Donation links only in GitHub/F-Droid builds. The Play bundle must be built with `-PplayBuild` (sets `BuildConfig.DONATIONS_ENABLED=false`, hides About's "Support this app"); the default build shows it. Nothing in CI enforces this, so any Play upload step must pass the flag (`docs/RELEASING.md`, "Play build").

## Build and test

- Gradle wrapper 9.9.3, AGP 9.5.3 with built-in Kotlin, Java 17 target. No AGP opt-out flags in `gradle.properties`. More in the guide.
- `./gradlew assembleDebug` (Windows: `.\gradlew.bat installDebug` with a phone connected). Release smoke test: `.\gradlew.bat installRelease -PdebugSignRelease`. Never commit a keystore or password.
- Tests: `./gradlew testDebugUnitTest` (JUnit and Robolectric, `app/src/test`). CI runs three required jobs ("Build and policy checks", "Lint", "Unit and Robolectric tests") plus policy scripts; keep them green. Rename a job only with the `main` ruleset.
- Emulator tests (`app/src/androidTest`) run nightly and by hand via `e2e.yml`, not on PRs (`docs/TESTING.md`). `reproducible.yml` runs by hand; run it after a toolchain upgrade and before an F-Droid release.
- Test-only libraries approved: JUnit 4.13.2, Robolectric 4.18.1, AndroidX Test runner 1.7.0, UI Automator 2.4.1. Others need approval.
- Pure logic lives in Context-free objects (`FileNames`, `JobTitles`, `PrinterConfig`, `Retention.isExpired`) so it can be unit-tested; keep new logic that way.
- A device checklist step that can run on an emulator goes in `DeviceChecklistTest` and is marked **(automated)** in `docs/TESTING.md`.
- PrintService behaviour must be tested on a real device: enable the service under Settings → Connected devices → Printing, then print from Chrome. Extend the checklist in `docs/TESTING.md` when adding features.

## Cloud sessions (Claude Code on the web)

- The sandbox can't compile (no Google Maven or Android SDK). CI is the only build check. After pushing, poll `gh api repos/spaceklippe/print-to-app/commits/BRANCH/check-runs` and fix failures before handing over. Say what hasn't been run on a device.
- `gh pr create` fails (GraphQL blocked). Open PRs with `gh api repos/spaceklippe/print-to-app/pulls -f title=... -f head=BRANCH -f base=main -f body=...`. Merge with `gh api -X PUT repos/spaceklippe/print-to-app/pulls/N/merge`.
- Tags can't be pushed (403). Ask Peter to push a release tag from his desktop (`docs/RELEASING.md`), or use Remote Control.
- Assign PRs to `petervk` (`gh api -X POST repos/spaceklippe/print-to-app/issues/N/assignees -f 'assignees[]=petervk'`); GitHub won't request review from the author.
- Repository settings can't be read or written (403). Give Peter the click path.
- The repo may need attaching each session (`add_repo` with push access). Don't pre-check with curl or `gh repo view`.
- Branch from `main`; fetch and merge `main` before opening or updating a PR. Merged branches delete automatically. Several sessions may push to one branch: pull before starting.
- Update the spec, README, AGENTS.md and `docs/TESTING.md` in the same commit as any decision change. When a part is done, add phone test steps (with `adb` commands) to `docs/TESTING.md`.
- Multi-session issue: keep a `.planning/` plan on the branch (guide, "Planning"); delete it before the PR is ready. Three failed attempts at the same problem: stop and ask Peter.

## Testing safety

- Run `connectedDebugAndroidTest` on an emulator only, never a personal phone. It clears the system's disabled print services list (restored in tearDown) and `testOptions.animationsDisabled` turns animation scales off. The test refuses to run on a non-emulator. Peter has one phone; test there by hand only.
- Any new instrumented test must restore every system setting it changes.
- Peter's shell is PowerShell on Windows: use `.\gradlew.bat`; `adb` is on his PATH. applicationId, Kotlin namespace and source folders are all `com.spaceklippe.printtoapp`.

## Code map

- `ShareSpoolerService` — PrintService, discovery session (`SharePrinterSession`), job handling.
- `PinnedPrinter` — pinned printer model, ID and name rules, `PinnedPrinterCodec` (stored text form).
- `PrinterStore` — pinned printer list in SharedPreferences: add, rename, delete, target status.
- `Targets` / `AddPrinterActivity` / `NameDialog` — find apps that accept a PDF, check a target still does (`TargetStatus`), picker screen, name prompt.
- `PrintFiles` — saved-PDF folder, URIs, expiry, cache size, Clear all.
- `FileNames` — pure naming, de-duplication, slugs, safe-name checks.
- `PrinterConfig` — printer ID and Letter/A4 default by country.
- `CleanupJobService` — periodic JobScheduler job deleting expired files; `sync()` schedules or cancels it.
- `PrintToAppApplication` — turns on dynamic colour (Android 12+).
- `Settings` — retention period (`Retention` enum) in SharedPreferences.
- `Notifications` — channel and "ready" notification, generic lock-screen version.
- `JobTitles` — pure cleanup of the job title in the notification.
- `HandoffActivity` — invisible activity opening the share sheet or viewer.
- `DismissReceiver` — deletes the file on notification dismiss.
- `MainActivity` — setup screen, quick printers, Saved PDFs count with Share all and Delete all.
- `SettingsActivity` — retention drop-down and notifications status.
- `NotificationSetup` — notifications status and Allow notifications flow, shared by both screens.

## Working practices

Issue labels, milestones and release issues: see the guide, "Working practices". Every issue gets a type label, an area label and a milestone; one issue per PR.

## Test-driven development

For every feature and bug fix that can be tested automatically.

- Test only at the seams in `docs/TESTING.md`, "Test seams". Ask Peter before adding one, saying what it catches and misses.
- One slice at a time: one failing test, then just enough code to pass. Don't write all the tests first.
- Red must be an assertion failure for the expected reason, not a compile error. In cloud sessions, push the test (with stubs if needed) to a draft PR, confirm CI fails, then push the fix.
- Test behaviour, not implementation. Expected values are literals or from the spec, never recomputed the way the code does it.
- Fake only Android or system boundaries, not our own classes.
- Refactor once per PR before marking ready (guide, "Refactor pass").
- If it can't be automated, add a device checklist step in `docs/TESTING.md`.

## Kotlin style

- Clarity over brevity. Prefer `when` to `if`/`else if` chains and nested `if`.
- Don't nest scope functions (`let`, `also`, `run`, `apply`); one level is fine, beyond that use a local `val`.
- No `!!` in `app/src/main`. Handle null explicitly, or `checkNotNull` with a message where null is a bug.
- Keep pure logic in Context-free objects; Android classes stay thin.
- Comments explain why, not what.
- Platform APIs over new helpers or libraries.

## Debugging, review and verification

Short form; detail in the guide.

- Find the root cause first; one hypothesis at a time; add a seam test for each fix.
- Check review findings against the code and spec; push back when wrong.
- Don't claim done without fresh evidence after the last change (CI runs with commit, or device step). Say what wasn't verified.

## Commits

Plain-English messages: a short summary line, then what changed and why.
