# Agent guide (reference)

Detail moved out of `AGENTS.md` so it isn't loaded in every thread. Read the section you need.

## CI and build detail

- Gradle wrapper 9.9.3, AGP 9.5.3 with built-in Kotlin (no `org.jetbrains.kotlin.android` plugin; set Kotlin options in the top-level `kotlin { compilerOptions { } }` block), Java 17 target. The Gradle daemon runs on JDK 21, set in `gradle/gradle-daemon-jvm.properties` and downloaded by the foojay toolchain resolver. `gradle-wrapper.properties` pins `distributionSha256Sum`; when upgrading Gradle by hand, update it from gradle.org/release-checksums (CI checks it with `scripts/check-wrapper-checksum.sh`).
- Don't add AGP opt-out flags (`android.builtInKotlin=false`, `android.newDsl=false` and similar) to `gradle.properties`; AGP 10 removes them. Migrate instead.
- Release-build smoke test: `.\gradlew.bat installRelease -PdebugSignRelease` (debug-signed, local only). Checks that R8 shrinking hasn't broken the print flow. Real signing and versions come from environment variables and the `v*` tag (spec, Versioning and signing); never commit a keystore or password.
- Every PR runs (`.github/workflows/ci.yml`): unit and Robolectric tests, lint, `checkReleaseClasspath` (release dependencies must be in `app/release-classpath-allowlist.txt`), `scripts/check-apk-permissions.sh`, `scripts/test-policy-checks.sh` (proves the checks reject bad input, docs-only ones included). Ready PRs also run `scripts/check-no-plan-files.sh`.
- The `main` ruleset requires the three job names "Build and policy checks", "Lint", "Unit and Robolectric tests"; renaming a job means updating the ruleset.
- Emulator tests (`app/src/androidTest`: `PrintToShareEndToEndTest`, `DeviceChecklistTest`, both via `PrintDriver`; `.github/workflows/e2e.yml`) run nightly on `main` and by hand, not on PRs; see `docs/TESTING.md`, "Tier 4 status". About 13 runner-minutes per run (two API levels); 40-minute job timeout.
- `.github/workflows/reproducible.yml` builds one commit three times (the third without the daemon JDK pin, like F-Droid) and compares the unsigned release APKs; runs by hand and on PRs that change it. Run it after a toolchain upgrade (Gradle, AGP, Kotlin, JDK) and before an F-Droid release.
- Test-only libraries approved: JUnit 4.13.2, Robolectric 4.18.1, AndroidX Test runner 1.7.0, UI Automator 2.4.1. Adding or upgrading test libraries needs approval.

## Working practices

- Every issue gets one type label (`bug`, `enhancement`, `documentation`, `testing` for tests and CI, `question`, `accessibility`) plus one or more area labels (`print service`, `notifications`, `UI`, `settings`, `files`, `build`, `release`), and a milestone.
- Milestones get due dates a week apart, so GitHub lists them in order. A new milestone gets the next free week.
- One issue per PR, unless issues must change together (for example #44 and #42).
- At the end of each milestone, review the code with a fresh model that didn't write it, and file the findings as issues.
- A milestone that ships a release has a "Publish vX.Y.Z" issue from `.github/ISSUE_TEMPLATE/publish-release.md`, labelled `testing` and `release`. It stays open until the release is published. Docs, CI or setup-only milestones don't need one.

## Planning multi-session work

Adapted from [planning-with-files](https://github.com/othmanadi/planning-with-files); its plugin, hooks and scripts are not used.

- Issue spans more than one session: copy `docs/templates/plan.md` to `.planning/<issue>-<slug>.md` on the feature branch and commit it with the first push. Skip it for one-session work.
- The plan holds the goal (linking the issue), TDD slices, next step, errors tried and notes. It is not a backlog; a scope change goes to the issue first.
- On resuming, pull, then read the plan first. Update "Next step" and the slices with each push.
- Before marking the PR ready, move anything lasting to its home (decisions to `docs/SPEC.md`, device steps to `docs/TESTING.md`, follow-ups to new issues) and delete `.planning/` in the last commit. CI fails a ready PR, or a push to `main`, that still has it (#117).
- Three-strike rule: after 3 different failed attempts at the same problem, stop and ask Peter, saying what was tried and the error. Never repeat a failed attempt. Record each under "Errors tried".

## Debugging

- Find the root cause before changing code. Read the whole error or log, reproduce the failure (failing test, CI run, or `adb` steps), check what changed recently.
- Test one hypothesis at a time with the smallest change. Don't stack fixes.
- When a fix works, add a test at a seam that fails without it, where one can.
- A failure crossing components (test, print spooler, our service, share sheet) gets evidence at each boundary first: logs, `adb` output or a screenshot. The #43 approval dialog was found that way.
- Each failed fix counts toward the three-strike rule; after three, question the approach, not just the code.

## Handling review findings

Applies to end-of-milestone reviews and PR review comments.

- Check each finding against the code and spec before changing anything; a reviewer, human or model, can be wrong.
- If a finding is wrong or conflicts with `docs/SPEC.md` or AGENTS.md, push back with the reason.
- If any finding in a batch is unclear, ask before implementing the others; they may be related.
- Fix one finding at a time and test each. Larger or separate findings become issues.

## Refactor pass

Before the PR is marked ready, run the `code-simplifier` agent (or `/simplify`) once on the PR's diff, by hand, never after each slice. It must not change behaviour; CI must be green again on the refactored commit.

## Verifying before saying it's done

- No claim that something passes, works or is fixed without fresh evidence from after the last change.
- A hand-off names its evidence: CI check runs and the commit they ran on, the test that went red then green, or the device step run.
- Say plainly what wasn't verified, especially anything only a real device or the nightly emulator run can show.
- Check a subagent's or another session's "done" against the diff and CI.
