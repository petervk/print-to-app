# Notes for coding agents

Read `docs/SPEC.md` first. It is the source of truth for what this app does and why. If a change alters a decision recorded there, update the spec in the same commit.

## Hard rules

- **No network access.** The only permission is `POST_NOTIFICATIONS`. Never add `INTERNET` or any analytics, crash-reporting or ad SDK. Users print bank and medical documents through this app.
- **SDK levels:** minSdk 26, targetSdk 36, compileSdk = latest stable. Don't lower minSdk. Raise targetSdk only deliberately, after testing the print flow on a real device, since it changes runtime behaviour; compileSdk can follow the newest stable SDK freely.
- **Dependencies:** `androidx.core` only, for `FileProvider`. Prefer platform APIs (minSdk 26 covers notification channels, `JobScheduler`, `SharedPreferences`). Ask before adding any library, AndroidX included. Dependabot (`.github/dependabot.yml`) opens one grouped PR a month each for Gradle and GitHub Actions; treat them as upgrade requests that need Peter's approval before merge, like any other upgrade.
- **Files:** print output lives only in `cacheDir/prints/`, is shared via the `FileProvider` (`${applicationId}.files`), and is deleted on dismiss or expiry. `ManifestPolicyTest` pins the exported components and the FileProvider scope; exporting anything new needs a spec change.
- **No boot permission.** Don't add `RECEIVE_BOOT_COMPLETED` or `setPersisted(true)` on the cleanup job. A reboot drops the job by design; files wait for the next print or app open (see the spec's Manifest section).
- **Licence:** GPL-3.0. Don't add code under an incompatible licence.
- **Play build:** no donation links or prompts (Play policy). Donation links belong only in GitHub/F-Droid builds.

## Build

- Gradle wrapper 9.9.3, AGP 9.5.3 with built-in Kotlin (no `org.jetbrains.kotlin.android` plugin; set Kotlin options in the top-level `kotlin { compilerOptions { } }` block), Java 17 target. The Gradle daemon runs on JDK 21, set in `gradle/gradle-daemon-jvm.properties` and downloaded automatically by the foojay toolchain resolver. `gradle-wrapper.properties` pins `distributionSha256Sum`; when upgrading Gradle by hand, update it from gradle.org/release-checksums (CI checks it with `scripts/check-wrapper-checksum.sh`).
- Don't add AGP opt-out flags (`android.builtInKotlin=false`, `android.newDsl=false` and similar) to `gradle.properties`; AGP 10 removes them. Migrate instead.
- `./gradlew assembleDebug` (Windows: `.\gradlew.bat installDebug` with a phone connected).
- Release-build smoke test: `.\gradlew.bat installRelease -PdebugSignRelease` (debug-signed, local only). Use it to check that R8 shrinking hasn't broken the print flow. Real release signing and versions come from environment variables and the `v*` tag (spec, Versioning and signing); never commit a keystore or password.
- Tests: `./gradlew testDebugUnitTest` runs the JUnit and Robolectric tests (`app/src/test`). CI (`.github/workflows/ci.yml`) also runs lint, `checkReleaseClasspath` (release dependencies must be in `app/release-classpath-allowlist.txt`) and `scripts/check-apk-permissions.sh` on every PR, plus `scripts/check-no-plan-files.sh` on ready PRs and `scripts/test-policy-checks.sh`, which proves those checks reject bad input, docs-only ones included; keep them green. The `main` ruleset requires the three CI job names ("Build and policy checks", "Lint", "Unit and Robolectric tests"), so renaming a job means updating the ruleset too. The emulator tests (`app/src/androidTest`: `PrintToShareEndToEndTest` and `DeviceChecklistTest`, both driven through `PrintDriver`; `.github/workflows/e2e.yml`) run nightly on `main` and by hand, not on PRs; see `docs/TESTING.md`, "Tier 4 status". Each run takes about 13 runner-minutes (two API levels, about 6.5 minutes each); 40 minutes is the per-job timeout. `.github/workflows/reproducible.yml` builds one commit twice and compares the unsigned release APKs; it runs by hand and on PRs that change it. Run it after a toolchain upgrade (Gradle, AGP, Kotlin, JDK) and before an F-Droid release.
- Approved test-only libraries: JUnit 4.13.2, Robolectric 4.18.1, AndroidX Test runner 1.7.0, UI Automator 2.4.1 (`testImplementation`/`androidTestImplementation` only). Adding or upgrading test libraries still needs approval.
- Pure logic lives in Context-free objects (`FileNames`, `JobTitles`, `PrinterConfig`, `Retention.isExpired`) so it can be unit-tested; keep new logic that way.
- When a device checklist step can run on an emulator, add it to `DeviceChecklistTest` and mark it **(automated)** in `docs/TESTING.md`.
- PrintService behaviour must be tested on a real device: enable the service under Settings → Connected devices → Printing, then print from Chrome. `docs/TESTING.md` has the device checklist and `adb` commands; extend it when adding features.

## Cloud sessions (Claude Code on the web)

- The cloud sandbox can't compile: it has no Google Maven or Android SDK. CI is the only build check. After pushing, poll `gh api repos/petervk/print-to-app/commits/BRANCH/check-runs` and fix failures before handing over. Say what hasn't been run on a device.
- `gh pr create` fails (GraphQL is blocked). Open PRs with `gh api repos/petervk/print-to-app/pulls -f title=... -f head=BRANCH -f base=main -f body=...`. Merge with `gh api -X PUT repos/petervk/print-to-app/pulls/N/merge`.
- Tags can't be pushed (403). Ask Peter to push a release tag from his desktop (`docs/RELEASING.md`), or push it through Remote Control.
- GitHub won't request a review from the PR author, and the PRs are opened as Peter. Assign the PR to `petervk` instead (`gh api -X POST repos/petervk/print-to-app/issues/N/assignees -f 'assignees[]=petervk'`).
- Repository settings can't be read or written (403). Give Peter the click path instead of trying.
- The repo may need attaching each session (`add_repo` with push access). Don't pre-check with curl or `gh repo view`.
- Branch from `main`. Fetch and merge `main` before opening or updating a PR. Merged branches delete automatically (`delete_branch_on_merge` is on).
- Several sessions may push to one branch: pull before starting work.
- Update the spec, README, AGENTS.md and `docs/TESTING.md` in the same commit as any decision change. When a part is done, add phone test steps (with `adb` commands) to `docs/TESTING.md`.

## Testing safety

- Run the tier 4 emulator test (`connectedDebugAndroidTest`) on an emulator only, never on a personal phone. It clears the system's disabled print services list (and puts it back in tearDown), and `testOptions.animationsDisabled` turns the device's animation scales off. The test refuses to run on a non-emulator. Peter has one phone, so test there only by hand.
- Any new instrumented test must restore every system setting it changes.
- Peter's shell is PowerShell on Windows: use `.\gradlew.bat`. `adb` is on his PATH. The applicationId, Kotlin namespace and source folders are all `com.spaceklippe.printtoapp`.

## Code map

- `ShareSpoolerService` — PrintService, discovery session (`SharePrinterSession`), job handling.
- `PinnedPrinter` — pinned printer model, printer ID and name rules, and `PinnedPrinterCodec` (stored text form).
- `PrinterStore` — pinned printer list in SharedPreferences: add, rename, delete, target status (missing, or no longer takes PDFs).
- `Targets` / `AddPrinterActivity` / `NameDialog` — find apps that accept a PDF and check a target still does (`TargetStatus`), the picker screen, the name prompt.
- `PrintFiles` — cache folder, URIs, expiry, cache size, Clear all.
- `FileNames` — pure file naming, de-duplication, slugs and safe-name checks.
- `PrinterConfig` — printer ID and the Letter/A4 default by country.
- `CleanupJobService` — periodic JobScheduler job that deletes expired files; `sync()` schedules or cancels it.
- `Settings` — retention period (`Retention` enum) in SharedPreferences.
- `Notifications` — channel and "ready" notification, with a generic lock-screen version.
- `JobTitles` — pure cleanup of the job title shown in the notification.
- `HandoffActivity` — invisible activity that opens the share sheet or viewer.
- `DismissReceiver` — deletes the file on notification dismiss.
- `MainActivity` — setup screen, quick printers, Saved PDFs count with Share all and Delete all.
- `SettingsActivity` — retention drop-down and notifications status.
- `NotificationSetup` — notifications status and Allow notifications flow, shared by both screens.

## Working practices

- Every issue gets one type label (`bug`, `enhancement`, `documentation`, `testing` for tests and CI, `question`, `accessibility`) plus one or more area labels (`print service`, `notifications`, `UI`, `settings`, `files`, `build`, `release`). Put it in a milestone.
- Milestones get due dates a week apart, so GitHub lists them in order. Give a new milestone the next free week.
- One issue per PR, unless issues must change together (for example #44 and #42).
- At the end of each milestone, review the code with a fresh model that didn't write it, and file the findings as issues.
- Every milestone that ships a release has a "Publish vX.Y.Z" issue, made from `.github/ISSUE_TEMPLATE/publish-release.md` and labelled `testing` and `release`. It stays open until the release is published, so the milestone can't close before then. Milestones that change only docs, CI or setup don't need one; their changes go out with the next release.

## Planning multi-session work

Cloud containers end and contexts get summarized, so a branch needs to say where its work stopped. Adapted from [planning-with-files](https://github.com/othmanadi/planning-with-files); its plugin, hooks and scripts are not used.

- When an issue will take more than one session, copy `docs/templates/plan.md` to `.planning/<issue>-<slug>.md` on the feature branch and commit it with the first push. Skip it for work that fits in one session.
- The plan holds the goal (linking the issue), TDD slices, the next step, errors tried and notes for this branch. It is not a backlog: GitHub issues and milestones stay the source of truth, and a scope change goes to the issue first.
- On resuming, pull, then read the plan before anything else. Update "Next step" and the slices with each push, so another session can pick up.
- Before marking the PR ready, move anything that lasts into its real home (decisions to `docs/SPEC.md`, device steps to `docs/TESTING.md`, follow-ups to new issues) and delete `.planning/` in the last commit. CI's "Build and policy checks" fails a ready PR, or a push to `main`, that still has it (#117).
- Three-strike rule: after 3 different failed attempts at the same problem, stop and ask Peter, saying what was tried and the error. Never repeat an attempt that already failed. Record each attempt under "Errors tried".

## Test-driven development

Use for every feature and bug fix that can be tested automatically.

- Test only at the seams in `docs/TESTING.md`, "Test seams". Ask Peter before adding one, saying what it catches and misses.
- One slice at a time: one failing test, then just enough code to pass it. Don't write all the tests first.
- Red must be an assertion failure for the expected reason, not a compile error. In cloud sessions, push the test (with stubs if needed) to a draft PR, confirm CI fails, then push the fix.
- Test behaviour, not implementation. Expected values are literals or come from the spec, never recomputed the way the code does it.
- Fake only Android or system boundaries, not our own classes.
- Refactor after green, in a review pass before the PR is marked ready: run the `code-simplifier` agent (or `/simplify`) once on the PR's diff, by hand, never after each slice. It must not change behaviour; CI has to be green again on the refactored commit.
- If it can't be automated, add a device checklist step in `docs/TESTING.md`.

## Kotlin style

Followed by every session and by the `code-simplifier` agent in the refactor pass.

- Clarity over brevity. Prefer `when` to `if`/`else if` chains and nested `if` expressions.
- Don't nest scope functions (`let`, `also`, `run`, `apply`); one level is fine, beyond that use a local `val`.
- No `!!` in `app/src/main`. Handle null explicitly, or use `checkNotNull` with a message where null is a bug.
- Keep pure logic in Context-free objects (see "Build"); Android classes stay thin.
- Comments explain why, not what. Delete ones that restate the code.
- Platform APIs over new helpers or libraries (see "Hard rules").

## Debugging

Adapted from the systematic-debugging skill in [Superpowers](https://github.com/obra/superpowers); the plugin itself is not used.

- Find the root cause before changing code. Read the whole error or log, reproduce the failure (a failing test, a CI run, or `adb` steps), and check what changed recently.
- Test one hypothesis at a time with the smallest change that proves or disproves it. Don't stack fixes.
- When a fix works, add a test at a seam that fails without it, where one can (see "Test-driven development").
- A failure that crosses components (test, print spooler, our service, share sheet) gets evidence at each boundary first: logs, `adb` output, or a screenshot. The #43 approval dialog was found that way.
- Each failed fix counts toward the three-strike rule. After three, question the approach, not just the code, when asking Peter.

## Verifying before saying it's done

Adapted from Superpowers' verification-before-completion skill.

- Don't say something passes, works or is fixed without fresh evidence from after the last change. A run from before the last push doesn't count, nor does "it should work".
- A hand-off names its evidence: the CI check runs and the commit they ran on, the test that went red then green, or the device step that was run.
- Say plainly what wasn't verified, especially anything only a real device or the nightly emulator run can show.
- Check a subagent's or another session's "done" against the diff and CI before passing it on.

## Handling review findings

Adapted from Superpowers' receiving-code-review skill. Covers the end-of-milestone reviews and PR review comments.

- Check each finding against the code and the spec before changing anything. A reviewer, human or model, can be wrong about this codebase.
- If a finding is wrong or conflicts with `docs/SPEC.md` or these rules, push back with the reason instead of applying it.
- If any finding in a batch is unclear, ask about it before implementing the others; they may be related.
- Fix one finding at a time and test each. Larger or separate findings become issues, per "Working practices".

## Commits

Plain-English commit messages: a short summary line, then what changed and why.
