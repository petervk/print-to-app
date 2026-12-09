---
name: release-print-to-app
description: Cut and ship a Print to App release (vX.Y.Z tag, signed APK, device sign-off, draft release, Play bundle, F-Droid recipe entry). Use when asked to release, tag, publish a version, or run the Publish vX.Y.Z issue.
---

# Releasing Print to App

`docs/RELEASING.md` is the source of truth for commands; `docs/TESTING.md` for the checklist. If this skill and those differ, the docs win (and fix this file).

## Before tagging

1. Find the milestone's **Publish vX.Y.Z** issue (template `publish-release.md`; create it if the milestone has none) and work through it.
2. Confirm `main` is green and everything in the milestone is merged.
3. Check the nightly e2e (Actions → End-to-end (emulator)) is green on `main`. If not, dispatch `e2e.yml`. See the `device-check` skill.
4. Tag must be `vMAJOR.MINOR.PATCH`, no `-rcN`. versionCode = major×1,000,000 + minor×1,000 + patch (v0.1.0 = 1000, v0.3.0 = 3000, v1.0.0 = 1000000). Never move or reuse a tag; a failed release means the next patch.

## Tag (needs Peter's explicit OK each time)

Cloud sessions can't push tags (403). Either ask Peter to run it, or, only after he says yes in this thread, do it over Remote Control on his desktop (`C:\Users\peter\Code\print-to-app`, PowerShell):

```powershell
git switch main; git pull; git tag vX.Y.Z; git push origin vX.Y.Z
```

The Release workflow then runs checks, builds and signs the APK, and makes a **draft** release with `print-to-app-X.Y.Z.apk`. Poll the run with `gh api repos/spaceklippe/print-to-app/actions/runs`.

## Smoke test and sign-off

1. Download the APK from the draft. Uninstall any debug build first (`adb uninstall com.spaceklippe.printtoapp`).
2. `adb install print-to-app-X.Y.Z.apk` on the emulator (`Medium_Phone_API_37.0`, emulator-5554). Never a personal phone for tier 4.
3. Run the TESTING.md checklist on that APK. `run-as` steps don't work on release builds; skip and list them in the Publish issue. Steps marked automated can rest on a green nightly, but still run the release-build smoke test: print, Share, Open, Delete all, About shows version X.Y.Z and the right versionCode.
4. **Peter publishes the draft himself.** Give him the first line to paste over the draft's placeholder: `Signed off <date> on an Android 17 (API 37) emulator.` (use the real date and device if different). Don't publish it for him.

## Play (only for store releases)

Build the bundle with `./gradlew bundleRelease -PplayBuild` and signing variables set. Never upload the GitHub APK. Open About on a build from it: there must be no **Support this app**. CI does not enforce this. Privacy policy URL: `https://printtoapp.spaceklippe.com/privacy/`.

## After publishing

- F-Droid: versionCode comes from the tag so there is no auto-update; add a recipe entry by hand per release (`docs/fdroid/`, and `docs/fdroid/RESUBMIT.md` until the app is accepted; resubmission is planned for about March 2027).
- Close the Publish issue and milestone; update docs if a decision changed (spec, README, AGENTS.md, TESTING.md in the same commit).
