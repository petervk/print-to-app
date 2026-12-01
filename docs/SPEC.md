# Print to Share — Android App Specification

Nov 30, 2026 · Peter Vander Klippe

> This file is the source of truth for the project. Update it in the same commit as any change to a decision it records.

## Overview

Print to Share is an Android print service that turns any app's Print button into a Share button. It registers virtual printers; each print job arrives as a PDF and is handed to another app instead of paper.

**Problem.** On Android, a lot of content can be printed but not shared as a file:

- **Web pages in a mobile browser.** Share sends the link, not the page, so the receiver reloads it: nothing if it's behind a sign-in, a different version if it changed, an error if it's gone.
- **Email.** Mail apps such as Gmail offer forward or print, not share to another app.
- **Web apps behind an account.** PWAs and similar services such as Plan to Eat offer Print, but Share gives a URL that only opens for someone signed in to the same account.

Content that is already a PDF or can be exported as one (bank statements, Google Docs, Drive files) is out of scope: the app holding it can share the file directly. Today the workaround takes 8 taps once Android remembers the printer: Print → download button → Save → Files → Downloads → long-press the PDF → Share → target app.

**Goal.** Cut that to 4 taps: Print → print button → notification → target app, with the PDF landing in the chosen app. (The first time, both routes add two taps to pick the printer.)

**Principles**

- Generic: works with any app that accepts `application/pdf`, not tied to one AI client.
- Two modes: a default **Share…** printer that asks where to send, plus user-added **pinned printers** that send straight to one app.
- Private by construction: no network permission, short-lived local files only.
- Minimal: one job, done well; no PDF editing or viewing beyond a hand-off.

## User flows

All three flows share one hand-off: the print job becomes a PDF, then a notification sends it on.

**First-run setup**

1. Install the app from Google Play or F-Droid (free).
2. App opens a one-screen intro with a button to Android's Print services settings.
3. User enables **Print to Share**. The **Share…** printer is available immediately.
4. Optional: add pinned printers (below).

**Default: Share… printer**

1. In any app, tap Print and pick **Share…** (Android remembers the last printer, so usually pre-selected).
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

- FR-1: Always expose one **Share…** printer; it cannot be deleted.
- FR-2: Users can add, rename and delete pinned printers, each mapped to one target component (package + activity).
- FR-3: If a pinned target app is uninstalled, mark the printer unavailable in the print dialog and flag it in the app.

**Capabilities (all printers)**

- FR-4: Media sizes Letter (default) and A4; default chosen by device locale.
- FR-5: Colour and monochrome, colour default; one resolution (300 dpi).
- FR-6: Minimum margins = zero, so apps that honour it print edge to edge.

**Job handling**

- FR-7: On job queued, copy the PDF to app cache, mark the job complete, and post a notification. Never hold the job open waiting on the user.
- FR-8: File name = local timestamp + `-print-to-share`, e.g. `2026-11-30-161814-print-to-share.pdf`; pinned printers add the target app, e.g. `2026-11-30-161814-print-to-share-claude.pdf`. De-duplicate with `-2`, `-3`. The print job title is never used in the file name, because it often contains account names or email addresses; it appears only in the local notification.
- FR-9: Multiple jobs in a row each get their own notification.

**Hand-off**

- FR-10: Notification actions: **Share** (or **Send to <App>** for pinned), **Open** (view in the default PDF viewer), and swipe to dismiss.
- FR-11: Share… uses `Intent.createChooser`; pinned printers use an explicit intent to the stored component.
- FR-12: Dismissing the notification deletes its file.

**Settings and cleanup**

- FR-13: Retention period for cached PDFs (default 24 h; options 1 h, 24 h, 7 days).
- FR-14: *(Dropped Dec 1, 2026.)* Auto-open the hand-off. Android has blocked background activity starts since Android 10 with no sign of an exemption, so the notification tap stays.
- FR-15: **Clear all** button showing current cache size.
- FR-16: Files are deleted once they pass the retention period even if no further print arrives and the app is never opened, so the "deleted after 24 hours" privacy promise holds. Cleanup also runs on each new job and when the app opens.

## Distribution and licensing

The app is free, with no paid tier, ads or in-app purchases, and is open source under GPL-3.0. Every feature in this spec is available to everyone.

- **Licence:** GPL-3.0, so redistributed or modified versions must publish their source too. This discourages closed, ad-laden repackaging.
- **Source:** public GitHub repository. Issues and pull requests welcome.
- **Channels:** Google Play (personal developer account) and F-Droid (built from the public source). GitHub Releases carries signed APKs as well.
- **Play listing:** shows the developer's legal name, country and a dedicated developer email. No physical address is shown because the app does not monetize.
- **Donations:** links on the GitHub repo, the website and the F-Droid build only. The Play build contains no donation links or prompts, since Play's payments policy bars them for non-charities.
- **Website and privacy policy:** GitHub Pages from the public repo; a custom domain is optional.

## Technical design

Kotlin, min SDK 26, target SDK 36 (move to the newest SDK before Play release), compile SDK = latest stable (currently 37). compileSdk only controls which APIs and lint checks are visible at build time; targetSdk controls runtime behaviour, so only targetSdk changes need device testing. The only dependency is `androidx.core`, for `FileProvider`; everything else uses platform APIs, which minSdk 26 fully covers (notification channels, `JobScheduler`, `SharedPreferences`). No DataStore, WorkManager or `-ktx`/compat libraries. Release APKs leave out the signed dependency list for reproducible F-Droid builds; Play bundles keep it. Built with AGP 9 (built-in Kotlin) and Gradle 9; the Gradle daemon is pinned to JDK 21.

| Component | Responsibility |
| --- | --- |
| `ShareSpoolerService` (`PrintService`) | Creates the discovery session; receives jobs in `onPrintJobQueued`; copies the job's PDF to cache, completes the job, posts the notification |
| `SharePrinterSession` (`PrinterDiscoverySession`, created by the service with a printer-list function so tests can drive it) | Publishes the Share… printer (M3: plus one printer per pinned target), with capabilities |
| `PrintFiles` | Cache folder, timestamp file naming and de-duplication, `FileProvider` URIs, expiry cleanup, cache size |
| `CleanupJobService` (M2) | Platform `JobService` scheduled with `JobScheduler`; deletes expired files periodically (FR-16); `sync()` schedules it while files exist and cancels it when the cache is empty |
| `Settings` (M2) | Retention period (`Retention` enum: hours and job check interval) in `SharedPreferences` |
| `Notifications` | Notification channel; "ready" notification with Share/Open actions and a delete intent |
| `HandoffActivity` | Transparent, no UI; launched from the notification; fires chooser, explicit intent or viewer, then finishes |
| `DismissReceiver` | Deletes the file when its notification is dismissed |
| `MainActivity` | First-run screen: links to Print services settings and notification permission (M2: retention setting and Clear all) |
| `PrinterStore` (M3) | Pinned printer list and preferences in `SharedPreferences` |

> Implementation note: the original design named a separate `VirtualPrinterSession` and `JobHandler`. The MVP folds these into `SharePrinterSession` (inside `ShareSpoolerService`) and `PrintFiles` + `Notifications`.

**Manifest**

- Service with `android.permission.BIND_PRINT_SERVICE`, intent filter `android.printservice.PrintService`, and `android.printservice` meta-data XML (settings activity; M3: add-printers activity).
- `FileProvider` (`${applicationId}.files`) scoped to `cache/prints/`.
- Permissions: `POST_NOTIFICATIONS` only. No `INTERNET`.
- `androidx.core` adds a signature permission, `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, used only by `ContextCompat.registerReceiver` on Android 12 and older. The app never registers receivers at runtime, so the manifest removes it (`tools:node="remove"`, decided Dec 1, 2026). CI's permission check (Testing, tier 1) fails if it, or any other permission, reappears.
- `JobService` declared with `android.permission.BIND_JOB_SERVICE` (M2).
- **No `RECEIVE_BOOT_COMPLETED` (decided Dec 1, 2026).** Keeping the cleanup job scheduled across reboots (`JobInfo.Builder.setPersisted(true)`) would need it, which breaks the "notifications is the only permission" rule. The job is not persisted, so a reboot drops it, and files still in the cache wait for the next print or app open. Accepted because nothing accumulates while the app is unused: the leftover files stay where they are, any new print runs cleanup and reschedules the job, Android can clear app caches when storage runs low, and uninstalling the app deletes its cache.
- M3: `<queries>` element for `ACTION_SEND` with `application/pdf`, needed to list targets on Android 11+.

**Printer IDs.** Share… = `generatePrinterId("share")`; pinned = `generatePrinterId("pin:<uuid>")`. Stable UUIDs keep Android's "last used printer" working after renames.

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

**Job flow.** `job.start()` → stream `job.document.data` to `cache/prints/<name>.pdf` on a background thread → `job.complete()` (or `job.fail(reason)` on I/O error) → notification with a `PendingIntent` to `HandoffActivity` carrying the file name (M3: and printer ID).

**Hand-off.** `HandoffActivity` builds a `content://` URI via `FileProvider`, sets `FLAG_GRANT_READ_URI_PERMISSION` and `ClipData`, then starts either `Intent.createChooser(send, title)` or (M3) `send.setComponent(target)`. Pinned targets fall back to the chooser if the component no longer resolves.

**Cleanup.** M1: files older than 24 h are deleted when the next job arrives or the app opens; dismiss deletes immediately. Gap: with no further print or app open, files outlive the 24 h promise. M2: a platform `JobScheduler` periodic job (no WorkManager) applies the retention setting (FR-16), scheduled whenever a file is written or the app opens, and **Clear all** deletes immediately. The job's check interval follows the retention setting: 15 minutes for 1 h (Android's minimum), 1 hour for 24 h, 6 hours for 7 days. A periodic job can run anywhere within its interval, so a file is deleted within about one to two intervals of expiry (for 1 h, roughly 15–30 minutes late). Rescheduling is skipped when a job with the right interval is already pending, so a run of prints doesn't keep pushing it back. Changing the retention setting deletes newly expired files at once and reschedules the job. The job cancels itself when the cache is empty, as do dismiss and Clear all. Doze and app standby buckets can delay it further on an idle phone or for an app rarely opened; that's accepted. The job is not persisted across reboots (see Manifest): after a restart, files wait for the next print or app open.

## Testing

Automate everything that can be automated; keep the manual device checklist (`docs/TESTING.md`) for what can't, mainly printing from a real source app. GitHub Actions runs tiers 1–3 on every pull request, and a PR can't merge unless they pass.

1. **Build and policy checks (no new libraries).** Build debug and release (R8) APKs. Run Android lint with errors failing the build. Fail if the release APK's permissions (`aapt2 dump permissions`) are anything other than `POST_NOTIFICATIONS`, so the no-network rule is enforced rather than remembered. Fail if the release runtime classpath contains anything outside an allowlist (`androidx.core` and its transitive dependencies), so a test library can never ship in the APK.
2. **JVM unit tests (JUnit 4).** Pure logic, moved out of `Context`-dependent code where needed: file naming and de-duplication, slugs, retention options and check intervals, which files count as expired, printer IDs, and `PrinterStore` serialisation.
3. **Robolectric tests.** Android-dependent behaviour without a phone: `CleanupJobService.sync` scheduling and cancelling, Clear all removing files, notifications and the job, dismiss deleting its file, `HandoffActivity` building the chooser, viewer and explicit intents (including the pinned-printer fallback when the target is uninstalled), retention persisting from the setup screen, and the discovery session publishing the right printers and capabilities.
4. **End-to-end on an emulator (nightly, and on demand).** An instrumented test app calls `PrintManager.print()`, UI Automator picks the **Share…** printer in the system print dialog and taps print, then the test checks that the PDF reached `cache/prints/`, that the notification appears, and that tapping **Share** opens the chooser. Emulators on GitHub runners are slow and can be flaky, so this never blocks PRs. It is written but doesn't yet pass on CI emulators (the spooler confirms the job but never queues it to the service), so the workflow is manual-only until it does; findings and next steps are in `docs/TESTING.md`, "Tier 4 status" (decided Dec 1, 2026).

Test-only libraries (JUnit 4, Robolectric, AndroidX Test, UI Automator) never ship in the APK, and the classpath check in tier 1 proves it. They still need the owner's approval before they're added, per AGENTS.md.

## Privacy and constraints

**Privacy.** Users will print bank statements and medical portals through this, so the app requests no network permission (the public source lets anyone verify this), keeps files only in its private cache, and deletes them on dismiss or expiry. No analytics, no crash reporting SDKs. State this on the store listing. One documented exception to on-time expiry: the app does not ask for the boot permission, so if the phone restarts, files still in the cache are deleted at the next print or app open rather than on schedule.

**Constraints**

- Since Android 10, a service can't start an activity from the background, so the notification tap is required (FR-14 dropped).
- Output quality depends on the source app: some apps rasterise pages into large image-only PDFs, and some ignore zero margins.
- Target apps decide what happens after hand-off (for example, whether Claude asks which chat).
- Users must enable the service once in system settings; some OEM skins bury the Print services screen.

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

## Getting started (MVP)

The MVP is milestone M1 alone: the Share… printer, job to cache, notification and share sheet. That already replaces the 7-step Save as PDF flow; pinned printers and polish follow.

**Development setup (Windows)**

- **Android Studio** (free): bundles the Android SDK, Gradle, emulator and device tools. Allow 10–15 GB of disk; 16 GB RAM is comfortable. The build pins its Gradle JVM to JDK 21 and downloads it automatically.
- **Git** plus the **GitHub repo** (`petervk/print-to-share`), private while the code is rough, switched to public under GPL-3.0 at M4. Free either way. Keep the clone outside OneDrive.
- **A real phone for testing:** enable Developer options, then USB or Wireless debugging, and install builds straight from Android Studio. Print services behave best on real hardware with real source apps.

**Build variants.** Features are identical in every build. The GitHub and F-Droid builds add donation links; the Play build has none.

**Steps to a working MVP**

1. ~~Install Android Studio and Git; create the GitHub repo (private).~~ Done.
2. ~~Project scaffold and M1 code~~ Done on the `mvp-share-printer` branch (package `com.petervk.printtoshare`, not yet final).
3. ~~Build and install on the phone; enable it under Settings → Connected devices → Printing; allow notifications.~~ Done.
4. ~~Print a web page from Chrome, tap the notification, and share the PDF to Claude.~~ Done.

**Open question:** final app name and package name. Decide before M4: the package name is permanent from the first public APK (GitHub Releases, F-Droid or Play), not just from Play.

## Milestones

Before marking a milestone done, run the device checklist in `docs/TESTING.md` and add checks for the new features.

1. **M1 — Share… printer:** PrintService, capabilities, job to cache, notification, chooser. Test with Chrome, Gmail, a WebView-based app, and a signed-in website in Chrome (most banking apps block printing and already offer statements as PDFs). **Done (Dec 1, 2026):** tested on a Pixel 6 Pro (Android 17) with Chrome, Gmail, Plan to Eat and a signed-in utility account, in debug and release (R8) builds; Share, Open and dismiss-to-delete confirmed.
2. **M2 — Reliability and settings:** scheduled cleanup so files never outlive the retention period (FR-16), retention setting (FR-13), **Clear all** with cache size (FR-15). Small, and it makes the privacy promise true. **Done (Dec 1, 2026):** tested on the Pixel 6 Pro (Android 17) in debug and release (R8) builds: scheduled cleanup, the job cancelling itself when the cache empties, retention changes, deletion on app open, Clear all, dismiss, and the documented reboot gap. Device test steps are in `docs/TESTING.md`.
3. **M3 — Automated tests, then pinned printers:** first, the test foundation from Testing: CI with tiers 1–3 on every PR, covering M1 and M2 behaviour, and tier 4 nightly. Then pinned printers, with tests for each piece as it's written: target picker, `PrinterStore`, add/rename/delete, explicit intents with chooser fallback, uninstall handling. Saves the share-sheet step only: the notification tap stays, and a pinned printer can't target a specific conversation (Direct Share shortcuts appear only in the share sheet). **Part 1 (tests and CI) done (Dec 1, 2026):** tiers 1–3 run on every PR; tier 4 is written but manual-only until it passes on CI emulators.
4. **M4 — Ready to publish and open source:** final app and package name; release signing key (backed up outside the repo; losing it blocks updates); adaptive launcher icon and 512 px store icon; CI extended for release: signed release builds from the real key (kept in GitHub secrets), and the `main` ruleset requiring the CI checks; public GitHub repo under GPL-3.0 with a `main` ruleset (block force push and deletion; require PRs, owner may bypass); README with privacy statement and a note that sideloaded APKs (GitHub Releases, F-Droid) may trigger Google Play Protect's "unknown app" prompt, plus the before/after flowchart as an image for the website and store listing; GitHub Pages site and privacy policy; signed APKs on GitHub Releases.
5. **M5 — Google Play:** Play Console account and verification, 14-day closed test with at least 12 testers (start recruiting during M3–M4), store listing, Data safety form, production review.
6. **M6 — F-Droid:** submit metadata for a reproducible build from the public source (check that the pinned JDK 21 daemon toolchain works on F-Droid's offline build server, or provide JDK 21 there); add donation links there.
