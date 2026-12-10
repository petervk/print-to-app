# Print to App — Android App Specification

Dec 1, 2026 · Peter Vander Klippe

> This file is the source of truth for the project. Update it in the same commit as any change to a decision it records.

## Overview

Print to App is an Android print service that turns any app's Print button into a Share button. It registers virtual printers; each print job arrives as a PDF and is handed to another app instead of paper.

**Problem.** On Android, a lot of content can be printed but not shared as a file:

- **Web pages in a mobile browser.** Share sends the link, not the page, so the receiver reloads it: nothing if it's behind a sign-in, a different version if it changed, an error if it's gone.
- **Email.** Mail apps such as Gmail offer forward or print, not share to another app.
- **Web apps behind an account.** PWAs and similar services such as Plan to Eat offer Print, but Share gives a URL that only opens for someone signed in to the same account.

Content that is already a PDF or can be exported as one (bank statements, Google Docs, Drive files) is out of scope: the app holding it can share the file directly. Today the workaround takes 8 taps once Android remembers the printer: Print → download button → Save → Files → Downloads → long-press the PDF → Share → target app.

**Goal.** Cut that to 4 taps: Print → print button → notification → target app, with the PDF landing in the chosen app. (The first time, both routes add two taps to pick the printer.)

**Principles**

- Generic: works with any app that accepts `application/pdf`, not tied to one AI client.
- Two modes: a default **Print to App** printer that asks where to send, plus user-added **pinned printers** that send straight to one app.
- Private by construction: no network permission, short-lived local files only.
- Minimal: one job, done well; no PDF editing or viewing beyond a hand-off.

## User flows

All three flows share one hand-off: the print job becomes a PDF, then a notification sends it on.

**First-run setup**

1. Install the app (free). From v1.0.0 that is Google Play or F-Droid; until then, the signed APK from GitHub Releases.
2. App opens a one-screen intro with a button to Android's Print services settings.
3. User enables **Print to App**. The setup screen then says **Print to App is on.** with a small **Print settings** link, but only when both hold: the system has connected to `ShareSpoolerService` at least once (recorded in `onConnected`), and the hidden `disabled_print_services` secure setting is readable and does not list it. Otherwise it keeps the big **Open print settings** button, so it never claims "on" when unsure. Android has no public API for this. The setting was readable on the API 36 CI emulator (Dec 7, 2026); API 35 produced no result and API 37 needs the device step in `docs/TESTING.md` (#83). The **Print to App** printer is available immediately. Android may first show its standard warning for third-party print services (*"Your document may pass through one or more servers on its way to the printer"*), either here or the first time the printer is picked. The app can't change or hide it, and it doesn't apply because the app has no network access; the README explains this so it doesn't put users off.
4. Optional: add pinned printers (below).

**Default: Print to App printer**

1. In any app, tap Print and pick **Print to App** (Android remembers the last printer, so usually pre-selected).
2. Tap Print. The job completes in under a second; a notification appears: *"<job title> ready"*.
3. Tap **Share** on the notification. The Android share sheet opens with the PDF.
4. Pick the target app (and, if that app asks, the conversation or folder).

**Pinned printer (direct send)**

1. In any app, tap Print and pick a pinned printer such as **Claude**.
2. Tap Print, then tap the notification. The PDF opens directly in Claude; no share sheet.

**Adding a pinned printer**

1. Open the app → **Add printer**.
2. Pick from a list of installed apps that accept `application/pdf` via `ACTION_SEND` (icon + label). Where an app exposes several share activities, list each one.
3. Optionally rename the printer (defaults to the app label). Save. It appears in the print dialog's printer list straight away.

## Functional requirements

**Printers**

- FR-1: Always expose one **Print to App** printer; it cannot be deleted.
- FR-2: Users can add, rename and delete pinned printers, each mapped to one target component (package + activity). Each pinned printer shows its target activity's icon in the print dialog and on the setup screen; Print to App keeps the app's own icon, and so does a pinned printer whose target is uninstalled. The print dialog gets it as a custom printer icon (`setHasCustomPrinterIcon`, answered in `onRequestCustomPrinterIcon` with a 48 dp bitmap of the activity icon), because `setIconResourceId` can only name our own resources (#90, Dec 7, 2026).
- FR-3: If a pinned target app is uninstalled, mark the printer unavailable in the print dialog and flag it in the app. The same goes for a target that is still installed but no longer takes a shared PDF, because an update stopped exporting the activity or dropped its PDF share filter; then the wording says the app no longer takes PDFs instead of claiming it is gone, and the hand-off uses the share sheet (#57, Dec 7, 2026).

**Capabilities (all printers)**

- FR-4: Media sizes Letter (default) and A4; default chosen by device locale.
- FR-5: Colour and monochrome, colour default; one resolution (300 dpi).
- FR-6: Minimum margins = zero, so apps that honour it print edge to edge.

**Job handling**

- FR-7: On job queued, copy the PDF to private app storage (`files/prints/`), mark the job complete, and post a notification. Never hold the job open waiting on the user.
- FR-8: File name = local timestamp + `-print-to-app`, e.g. `2026-11-30-161814-print-to-app.pdf`; pinned printers add the target app, e.g. `2026-11-30-161814-print-to-app-claude.pdf`. De-duplicate with `-2`, `-3`. The print job title is never used in the file name, because it often contains account names or email addresses; it appears only in the local notification.
- FR-9: Multiple jobs in a row each get their own notification. Notifications are tagged with the file name, and each action's intent carries it in its data, so no two files can share either. The title is the job title with line breaks and other whitespace collapsed to one space, control characters removed, and anything past 80 characters cut with an ellipsis; the file name stands in when nothing is left (#51). The job title can hold account names, so the notification is private and a secure lock screen shows a generic "PDF ready" with no title, printer name or file name; a user who allows sensitive lock-screen content still sees the full notification (#50, decided Dec 7, 2026).

**Hand-off**

- FR-10: Notification actions: **Share** (or **Send to <App>** for pinned), **Open** (view in the default PDF viewer), and swipe to dismiss.
- FR-11: Print to App uses `Intent.createChooser`; pinned printers use an explicit intent to the stored component.
- FR-12: Dismissing the notification deletes its file.

**Settings and cleanup**

- FR-13: Retention period for cached PDFs (default 24 h; options 1 h, 24 h, 7 days), chosen from an exposed drop-down menu on the **Settings** screen (decided Dec 7, 2026, #82, #84).
- FR-15: **Delete all** under Saved PDFs, beside the count and total size. It asks first, showing the number of PDFs and their size, because there is no undo; **Cancel** changes nothing (decided Dec 7, 2026, #40).
- FR-16: A scheduled job deletes files that have passed the retention period, even if no further print arrives and the app is never opened. Deletion can be late, and after a reboot it waits for the next print or app open (see Cleanup), so the app never promises deletion at an exact time. Cleanup also runs on each new job and when the app opens. Share and Open treat a file past its time as deleted: they delete it and say so (decided Dec 5, 2026).

**Recovery and notifications (decided Dec 5, 2026)**

- FR-17: The setup screen's **Saved PDFs** shows how many PDFs are saved and their total size, with **Share all** and **Delete all**. This is the way back after a cancelled share, a dismissed hand-off or a reboot. **Share all** sends every saved PDF, in print order, to one app picked from the share sheet (`ACTION_SEND_MULTIPLE`, or `ACTION_SEND` for a single PDF, which more apps accept); it keeps the files and their notifications. The per-file list with **Share**, **Open** and **Delete** was replaced on Dec 7, 2026 (#81) because it grew long; opening the PDFs in a file browser was rejected, since exposing the private cache would undercut the privacy model. Open stays on each notification. A notification is removed only once its hand-off has started something; a launch that fails keeps it and shows a message. Reposting notifications was rejected: it doesn't help while notifications are off.
- FR-18: While notifications are off, a print job fails with a message to turn them on and nothing is saved. The setup screen says so. A blocked **Print jobs** channel counts as off; then **Allow notifications** opens that channel's settings, since the permission is already granted.
- FR-19: If saving a print fails, the job fails with a plain message, never the error's own text. When the phone is out of space, the message says so. There is no size or free-space limit (decided Dec 6, 2026): the PDF is streamed to disk, a failed save leaves no partial file, and the size isn't known in advance, so a limit couldn't be exact and would refuse prints that fit.

## Distribution and licensing

The app is free, with no paid tier, ads or in-app purchases, and is open source under GPL-3.0. Every feature in this spec is available to everyone.

- **Licence:** GPL-3.0, so redistributed or modified versions must publish their source too. This discourages closed, ad-laden repackaging.
- **Source:** public GitHub repository. Issues and pull requests welcome.
- **Channels:** Google Play (personal developer account) and F-Droid (built from the public source). GitHub Releases carries signed APKs as well.
- **Play listing:** shows the developer's legal name, country and a dedicated developer email. No physical address is shown because the app does not monetize.
- **Donations:** links on the GitHub repo (a `.github/FUNDING.yml` Sponsor button, GitHub Sponsors), the website and the F-Droid build only. The Play build contains no donation links or prompts, since Play's payments policy bars them for non-charities. In the app, a **Support this app** section on the About screen opens the donation page in the browser; it shows unless the build is made with `-PplayBuild` (`BuildConfig.DONATIONS_ENABLED`). The GitHub and F-Droid APK is built without the flag; the Play bundle must be built with it.
- **Website and privacy policy (decided Dec 8, 2026, #36):** static pages in `site/`, published by `.github/workflows/pages.yml` to GitHub Pages at the custom domain `printtoapp.spaceklippe.com` (`site/CNAME`). The privacy policy is at `https://printtoapp.spaceklippe.com/privacy/`; that URL goes in the Play listing and must stay stable. It must match the About screen and the Privacy section below: change the text in the same commit as any change to permissions, storage, retention or what the app remembers. The site has no cookies or analytics. It carries the donation link, which is allowed because it is not the Play build.

**Versioning and signing (M5).**

- A release is a `vMAJOR.MINOR.PATCH` tag. `versionName` is the tag without the `v`; `versionCode` is major × 1,000,000 + minor × 1,000 + patch (minor and patch 0–999). Pre-release suffixes such as `-rc1` aren't allowed, since they would share a code with the final release.
- The build reads the tag from `RELEASE_TAG`, or else from a version tag on the checked-out commit, so a build from a tag gets the same version without CI. Any other build is version `dev`, code 1.
- The release key comes only from `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. With none set the release APK is unsigned; with only some set the build fails.

## Technical design

Kotlin, min SDK 26, target SDK 36 (move to the newest SDK before Play release), compile SDK = latest stable. compileSdk only controls which APIs and lint checks are visible at build time; targetSdk controls runtime behaviour, so only targetSdk changes need device testing. Dependencies are `androidx.core` (for `FileProvider`) and Material Components for Android 1.14.0 (Views, not Compose), added Dec 9, 2026 (#165) for the Material 3 theme: `Theme.Material3.DayNight.NoActionBar`, dynamic colour on Android 12+ (`PrintToAppApplication`), and a fallback scheme seeded from the brand teal #0F6E78 in `values/colors.xml` and `values-night/colors.xml`. Layouts take their colours from theme attributes (`colorSurface`, `colorOnSurface`, `colorPrimary`), so the old fixed palette is gone. Material pulls in AppCompat and other AndroidX libraries, all in the release classpath allowlist; the permission and exported-component checks are unchanged. Everything else uses platform APIs, which minSdk 26 fully covers (notification channels, `JobScheduler`, `SharedPreferences`). No DataStore, WorkManager or `-ktx`/compat libraries. Release APKs leave out the signed dependency list for reproducible F-Droid builds; Play bundles keep it. Built with AGP 9 (built-in Kotlin) and Gradle 9; the Gradle daemon is pinned to JDK 21. The Gradle distribution is pinned by SHA-256 (`distributionSha256Sum`), and CI checks the pin against gradle.org (`scripts/check-wrapper-checksum.sh`); `gradle/actions/setup-gradle` validates the wrapper JAR. Dependency verification metadata (`gradle/verification-metadata.xml`) is not used for now (decided Dec 7, 2026, #67): every upgrade, including each Dependabot PR, would need it regenerated by a build with the Android SDK, which cloud sessions can't run, while the release classpath allowlist already limits what ships and every repository is HTTPS. The daemon's JetBrains JDK 21 is downloaded through foojay over HTTPS where none is installed, without a pinned checksum; accepted for now. Build reproducibility was checked next (#68, Dec 7, 2026): two clean builds of one commit gave byte-identical unsigned release APKs (see `docs/BUILDING.md`, "Reproducible builds"), so neither was changed; F-Droid's own rebuild (#29) is the real test. F-Droid store text and icon are in `fastlane/metadata/android/en-US/` and a draft build recipe in `docs/fdroid/` (#29, Dec 8, 2026). Because the JDK 21 download from foojay may be blocked on F-Droid's build server, the recipe installs OpenJDK 21 and removes `gradle-daemon-jvm.properties`; the reproducible-build workflow checks that setup too (#30). Tag-derived versionCode means no automatic F-Droid update check; add a recipe entry per release. Dependabot opens monthly grouped update PRs for Gradle and GitHub Actions (Actions stay pinned to commit SHAs); each still needs Peter's approval before merge (#71, Dec 7, 2026).

| Component | Responsibility |
| --- | --- |
| `ShareSpoolerService` (`PrintService`) | Creates the discovery session; receives jobs in `onPrintJobQueued`; copies the job's PDF to cache, completes the job, posts the notification |
| `SharePrinterSession` (`PrinterDiscoverySession`, created by the service with a printer-list function so tests can drive it) | Publishes the Print to App printer (M4: plus one printer per pinned target), with capabilities |
| `PrintFiles` | Cache folder, `FileProvider` URIs, expiry cleanup, cache size |
| `FileNames` | Pure file naming: timestamp names, de-duplication, slugs, safe-name checks |
| `PrinterConfig` | Printer ID and the Letter/A4 default by country |
| `CleanupJobService` | Platform `JobService` scheduled with `JobScheduler`; deletes expired files periodically (FR-16); `sync()` schedules it while files exist and cancels it when the cache is empty |
| `Settings` | Retention period (`Retention` enum: hours and job check interval) in `SharedPreferences` |
| `Notifications` | Notification channel; "ready" notification with Share/Open actions, a delete intent and a generic lock-screen version |
| `JobTitles` | Pure: cleans the job title shown in the notification (whitespace, control characters, length) |
| `HandoffActivity` | Transparent, no UI; launched from the notification; fires chooser, explicit intent or viewer, then finishes |
| `DismissReceiver` | Deletes the file when its notification is dismissed |
| `MainActivity` | First-run screen: links to Print services settings and notification permission, quick printers, and Saved PDFs (count, **Share all**, **Delete all** with confirmation); top app bar with a menu for Settings and About |
| `SettingsActivity` | Opened from the setup screen's app bar menu, like About (#84). Retention drop-down (FR-13) and the notifications status with **Allow notifications** (FR-18) |
| `AddPrinterActivity` | The quick printer picker. Lists share targets from `Targets.query`, which loads every target's label and icon, on a background executor; shows "Looking for apps…" meanwhile and drops a result that arrives after the screen closes (#63, Dec 7, 2026) |
| `NotificationSetup` | The notifications status and **Allow notifications** flow, shared by the setup and Settings screens |
| `AboutActivity` (M5) | Opened from the setup screen's **About** button. Shows version name and code and the git short SHA build id (`BuildConfig`), copyright, GPL-3.0 notice, Apache-2.0 notices for the bundled AndroidX and Kotlin libraries, and the privacy statement. Links open in the user's browser. The repo and issue-tracker links show only when `BuildConfig.REPO_PUBLIC` is true, which it has been since the repo went public (Dec 2, 2026) |
| `PrinterStore` (M4) | Pinned printer list and preferences in `SharedPreferences` |

**Manifest**

- Service with `android.permission.BIND_PRINT_SERVICE`, intent filter `android.printservice.PrintService`, and `android.printservice` meta-data XML (settings activity; M4: add-printers activity).
- `FileProvider` (`${applicationId}.files`) scoped to `files/prints/` (`files-path`), not exported, with per-URI grants.
- Exported components, in the merged manifest: `MainActivity` (launcher), `AddPrinterActivity` (opened by Android's print settings), `ShareSpoolerService` (behind `BIND_PRINT_SERVICE`) and androidx.profileinstaller's `ProfileInstallReceiver` (behind `DUMP`, so only adb or the system can reach it). `ManifestPolicyTest` fails if this set or the FileProvider's scope changes (#55, Dec 7, 2026).
- Permissions: `POST_NOTIFICATIONS` only. No `INTERNET`.
- `androidx.core` adds a signature permission, `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, used only by `ContextCompat.registerReceiver` on Android 12 and older. The app never registers receivers at runtime, so the manifest removes it (`tools:node="remove"`, decided Dec 1, 2026). CI's permission check (Testing, tier 1) fails if it, or any other permission, reappears.
- `JobService` declared with `android.permission.BIND_JOB_SERVICE`.
- **No `RECEIVE_BOOT_COMPLETED` (decided Dec 1, 2026).** Keeping the cleanup job scheduled across reboots (`JobInfo.Builder.setPersisted(true)`) would need it, which breaks the "notifications is the only permission" rule. The job is not persisted, so a reboot drops it, and files still in storage wait for the next print or app open. Accepted because nothing new accumulates while the app is unused: the leftover files stay where they are (they no longer vanish when Android clears the cache, see "Storage location"), any new print runs cleanup and reschedules the job, uninstalling the app deletes its files, and so does Clear storage in system settings. Clear cache does not (see "Storage location").
- M4: `<queries>` element for `ACTION_SEND` with `application/pdf`, needed to list targets on Android 11+.

**Printer IDs.** Print to App = `generatePrinterId("share")`; pinned = `generatePrinterId("pin:<uuid>")`. Stable UUIDs keep Android's "last used printer" working after renames.

**Capabilities**

```kotlin
PrinterCapabilitiesInfo.Builder(id)
    .addMediaSize(MediaSize.NA_LETTER, isNA)
    .addMediaSize(MediaSize.ISO_A4, !isNA)
    .addResolution(Resolution("r300", "300 dpi", 300, 300), true)
    .setColorModes(COLOR_MODE_COLOR or COLOR_MODE_MONOCHROME, COLOR_MODE_COLOR)
    .setMinMargins(Margins.NO_MARGINS)
    .build()
```

**Job flow.** `job.start()` → on a background thread, stream `job.document.data` to `files/prints/<name>.pdf.part` and rename it to `<name>.pdf` once complete → `job.complete()` (or `job.fail(reason)` on I/O error or an empty document, leaving no file) → notification with a `PendingIntent` to `HandoffActivity` carrying the file name (M4: and printer ID).

**Hand-off.** `HandoffActivity` builds a `content://` URI via `FileProvider`, sets `FLAG_GRANT_READ_URI_PERMISSION` and `ClipData`, then starts either `Intent.createChooser(send, title)` or (M4) `send.setComponent(target)`. Pinned targets fall back to the chooser if the component no longer resolves. A file past the retention period is deleted instead of handed off, with the same message as a missing file (FR-16).

**Temporary files (decided Dec 5, 2026).** A `.part` file is not a stored PDF: it isn't counted under Saved PDFs, handed off or removed by **Delete all**, so a save in progress finishes and notifies. One left by a process that died is removed at the next cleanup (each print, app open or cleanup job run). An empty (0-byte) document fails the job instead of being reported as ready.

**Storage location** (decided Dec 8, 2026, #137). Saved PDFs live in `filesDir/prints/`, not `cacheDir`. Android clears an app's cache when storage runs low (`installd` purged `cache/prints` two seconds after a save on an API 37 emulator, so the PDF was lost and the "out of space" message never showed). Private files storage is exempt from that purge, still private to the app, and still deleted on uninstall; the `FileProvider` uses `files-path` with the same per-URI grants. Costs: the system's Clear cache no longer removes saved PDFs (Clear storage, **Delete all** and expiry do), and a reboot that drops the cleanup job leaves files until the next print or app open. Files written by v0.3.0 and earlier under `cache/prints` are moved over on first use, keeping their modified time and so their expiry. Rejected: checking free space before reporting success (still racy) and accepting the loss.

**Cleanup.** A platform `JobScheduler` periodic job (no WorkManager) applies the retention setting (FR-16), scheduled whenever a file is written or the app opens, and **Delete all** deletes immediately once confirmed. The job's check interval follows the retention setting: 15 minutes for 1 h (Android's minimum), 1 hour for 24 h, 6 hours for 7 days. A periodic job can run anywhere within its interval, so a file is deleted within about one to two intervals of expiry (for 1 h, roughly 15–30 minutes late). Rescheduling is skipped when a job with the right interval is already pending, so a run of prints doesn't keep pushing it back. Changing the retention setting deletes newly expired files at once and reschedules the job. The job cancels itself when the cache is empty, as do dismiss and Clear all. Doze and app standby buckets can delay it further on an idle phone or for an app rarely opened; that's accepted. **Clocks and time zones** (decided Dec 7, 2026, #65). Expiry compares UTC epoch milliseconds (`System.currentTimeMillis()` against `File.lastModified()`), so travelling across time zones or daylight saving never changes when a file expires. Changing the device clock by hand does: setting it forward deletes files early, and setting it back keeps them longer. This is rare, so the app doesn't guard against it. The job is not persisted across reboots (see Manifest): after a restart, files wait for the next print or app open.

## Testing

Automate everything that can be automated; keep the manual device checklist (`docs/TESTING.md`) for what can't, mainly printing from a real source app. GitHub Actions runs tiers 1–3 on every pull request, documentation-only ones included, and again on a tagged commit before a release is built. The `main` ruleset requires all three CI jobs (build and policy checks, lint, unit and Robolectric tests) to pass before a merge; the owner may bypass. Features and fixes are written test-first where they can be automated (see `AGENTS.md`).

1. **Build and policy checks (no new libraries).** Build debug and release (R8) APKs. Run Android lint with errors failing the build. Fail if the release APK's permissions (`aapt2 dump permissions`) are anything other than `POST_NOTIFICATIONS`, so the no-network rule is enforced rather than remembered. Fail if the release runtime classpath contains anything outside an allowlist (`androidx.core` and its transitive dependencies), so a test library can never ship in the APK. The classpath check fails closed: a local file dependency, an unresolved dependency or an empty classpath fails too. `scripts/test-policy-checks.sh` proves both checks reject bad input (a disallowed module, a local JAR, an unresolved dependency, an extra permission from a fake `aapt2`) and runs in the same CI job (#62, Dec 7, 2026). The same job fails a ready (non-draft) PR or a push to `main` that still has working plan files in `.planning/` (#117, Dec 7, 2026).
2. **JVM unit tests (JUnit 4).** Pure logic, moved out of `Context`-dependent code where needed: file naming and de-duplication, slugs, retention options and check intervals, which files count as expired, printer IDs, and `PrinterStore` serialisation.
3. **Robolectric tests.** Android-dependent behaviour without a phone: `CleanupJobService.sync` scheduling and cancelling, Clear all removing files, notifications and the job, dismiss deleting its file, `HandoffActivity` building the chooser, viewer and explicit intents (including the pinned-printer fallback when the target is uninstalled or no longer takes PDFs), retention persisting from the Settings screen, Share all and the Delete all confirmation on the setup screen, and the discovery session publishing the right printers and capabilities.
4. **End-to-end on an emulator (nightly).** An instrumented test app calls `PrintManager.print()`, UI Automator picks the **Print to App** printer in the system print dialog and taps print, then the test checks that the PDF reached `files/prints/`, that the notification appears, and that tapping **Share** opens the chooser. Emulators on GitHub runners are slow and can be flaky, so this never blocks PRs. It failed on CI emulators because the test didn't tap OK on Android's print service warning, which a fresh install shows on the first print (found Dec 6, 2026); with the fix it passes there, and the workflow runs nightly on `main` and by hand (decided Dec 6, 2026). Findings are in `docs/TESTING.md`, "Tier 4 status". The same seam also runs the device checklist steps an emulator can do (`DeviceChecklistTest`: one notification per PDF, Open, dismiss, expiry at hand-off, orphan `.part` cleanup, Saved PDFs, and the job failing with the Print jobs channel off), so they no longer need a manual run each release (#85, approved Dec 6, 2026).

Test-only libraries (JUnit 4, Robolectric, AndroidX Test, UI Automator) never ship in the APK, and the classpath check in tier 1 proves it. They still need the owner's approval before they're added, per AGENTS.md.

## Privacy and constraints

**Privacy.** Users will print bank statements and medical portals through this, so the app requests no network permission (the public source lets anyone verify this), keeps files only in its private storage, and deletes them on dismiss or expiry. No analytics, no crash reporting SDKs. State this on the store listing. Expiry is not exact, and copy must say so: Doze and app standby can delay the cleanup job, and since the app does not ask for the boot permission, after a restart files still in storage are deleted at the next print or app open.

**Constraints**

- Since Android 10, a service can't start an activity from the background, so the notification tap is required.
- Output quality depends on the source app: some apps rasterise pages into large image-only PDFs, and some ignore zero margins.
- Target apps decide what happens after hand-off (for example, whether Claude asks which chat).
- Users must enable the service once in system settings; some OEM skins bury the Print services screen.
- Android warns that documents "may pass through one or more servers" when a third-party print service is turned on or first used. It's system text, so the README explains it instead.

## Non-goals (v1)

- Long or custom page sizes.
- Choosing print vs screen CSS.
- Text extraction or OCR.
- Uploading to any server or API.
- Viewing or editing PDFs inside the app.

## Future ideas

- Text sidecar: extract the PDF text layer and share `.md` alongside the PDF.
- Quick Settings tile to reopen the last print.
- Web Share Target support in PWAs such as LibreChat, so they appear as pinned-printer targets.
- Per-printer default action (open vs share) and per-printer retention.
- Pinned-printer reordering (dropped from FR-2: the print dialog sorts printers by recent use).

## App icon (decided Dec 7, 2026, #19)

- One flat mark in a single colour on white, in the style of Home Assistant's Material icons: a box with an arrow leaving its top right corner. It is deliberately abstract (not a literal printer) and stays readable at notification size.
- Geometry: a 60 x 60 square on the 108 x 108 adaptive-icon canvas, scaled 0.75 about the centre (45 x 45, farthest stroke edge about 31 from the centre) so circle masks keep the whole mark inside the 33 radius safe zone (#131). Box and arrow share the top and right edges, both strokes are 7, both gaps are 6 between the visible ends, and the arrow is symmetrical about the bottom-left to upper-right diagonal. The source is `docs/branding/icon.svg`; `docs/branding/play-icon-512.png` is its 512 px Play Store render.
- Colour: teal `#0F6E78` (`@color/brand`, 6:1 on white) on a white background. Not tied to spaceklippe.com yet; change `brand` and re-render the Play icon if that changes.
- Where it appears: adaptive launcher icon (`mipmap-anydpi/ic_launcher.xml`, with a monochrome layer for themed icons on Android 13+); the white notification silhouette (`ic_notification`); and `drawable/ic_launcher`, the same mark in white on a teal circle, which is Print to App's own icon in the print dialog and on setup screen rows.

## Naming (decided Dec 1, 2026)

- App name: **Print to App**. It avoids the "shared network printer" reading of "share" and the PrinterShare cluster of Play results.
- applicationId: `com.spaceklippe.printtoapp` (permanent from the first signed APK). The Kotlin `namespace` and source folders use the same name.
- The default virtual printer is also called **Print to App**, so the name is the same in the app, in Android's print settings and in the print dialog. PDF file names end in `-print-to-app`.
- Plain-language copy (grade 5 target, decided Dec 1, 2026): see `docs/UI-TEXT.md`. In the app, pinned printers are called **quick printers**; the spec and code keep the term "pinned".
- Repo: `spaceklippe/print-to-app`. Moved from the `petervk` account to the `spaceklippe` GitHub organization on Dec 8, 2026 (#147); GitHub redirects the old URLs. GitHub Sponsors stays on `petervk` (`.github/FUNDING.yml`, `AboutActivity.DONATE_URL`). Website: `printtoapp.spaceklippe.com`.

## Milestones

The plan and status live in [GitHub milestones](https://github.com/spaceklippe/print-to-app/milestones); this spec keeps the requirements and decisions behind it. Before marking a milestone done, run the device checklist in `docs/TESTING.md` and add checks for the new features. A milestone that ships a release has a "Publish vX.Y.Z" issue (`.github/ISSUE_TEMPLATE/publish-release.md`) that stays open until the release is published.

Plan (M1 to M5 are done and closed; M6 onward is next):

- **M4 — Pinned printers.** With tests for each piece as it's written: target picker, `PrinterStore`, add/rename/delete, explicit intents with chooser fallback, uninstall handling. Saves the share-sheet step only: the notification tap stays, and a pinned printer can't target a specific conversation (Direct Share shortcuts appear only in the share sheet). **Status (Dec 1, 2026):** implemented in PR #7; phone checks are in `docs/TESTING.md`. Decisions: the printer list is stored as URL-encoded text in `SharedPreferences` (no JSON library needed); a pinned printer's file name uses the target app's label, not the printer's own name; an uninstalled target stays in the list, published as unavailable and flagged in the app, until the user deletes it; and a deleted printer is removed from the print dialog when it validates the printer, starts discovery (priority list) or starts tracking it (#64, Dec 7, 2026). A dialog that is already open is not pushed changes live; it picks them up the next time it asks. On API 37 the system dialog can still show a deleted printer greyed out and inert, from its own history of recent printers, which an app can't clear (#136, Dec 8, 2026; accepted).
- **M5 — Signed APK releases.** Pulled forward so installable builds exist before the public launch, Play and F-Droid. Final app and package name (permanent from the first signed APK, because changing the applicationId or signing key later breaks upgrades), release signing key (backed up outside the repo; losing it blocks updates), and a tag-triggered (`v*`) GitHub Actions workflow that builds a signed `assembleRelease` APK and attaches it to a GitHub Release. Restore the keystore from backup once before the first signed release. The keystore is a base64 GitHub secret with its passwords; the Gradle signing config reads environment variables. The repo went public on Dec 2, 2026, during M5, so releases are downloadable by anyone; the launch work is in M8. The signing secrets live in a `release` environment limited to `v*` tags. The workflow creates a draft release, which is published by hand only after the signed APK passes the device checklist (`docs/RELEASING.md`).
- **M6 — Print and hand-off reliability (v0.2.0).** No PDF is stranded, partial or silently lost.
- **M7 — Ready for strangers (v0.3.0).** CI and device testing can be trusted (emulator-test safety, API level and failure-case matrix, manifest and classpath checks, Gradle verification, an early reproducible-build check, automated dependency update PRs), plus polish, privacy and accessibility, and the final icon. v0.3.0 is the build for the Play closed test.
- **M8 — Store launch (v1.0.0).** Live on Google Play from this tag; F-Droid moved out on Dec 9, 2026 (see below). Website and privacy policy, launch docs and bug report template; Play Console verification, 14-day closed test with at least 12 testers, listing, Data safety and production review; donation links in the non-Play build only.

M6 to M8 were first added on Dec 2, 2026, after two external code reviews, which pushed the launch milestones to M9 to M11. On Dec 7, 2026, the open milestones were cut from six to three so that each release carries enough change to justify a device sign-off: the old M7 (test and build checks) and M8 (polish) became M7, and the old M9 (open source launch), M10 (Google Play) and M11 (F-Droid) became M8. The planned v0.4.0 and v1.1.0 releases were dropped. Getting the end-to-end test to pass on CI (#43) is in M7; the manual device sign-off (#53) covers releases meanwhile.

**F-Droid deferred (Dec 9, 2026).** The first merge request (fdroiddata !61266) passed CI, including the reproducible build, but a maintainer closed it: the MR template wasn't followed, and F-Droid's inclusion policy (Quality point 6) wants an app developed in public for at least 3 months unless it has proven users or the author already maintains F-Droid apps. The repo dates from Nov 30, 2026, so resubmission is planned for early March 2027 (M10). The recipe and steps are in `docs/fdroid/`.
