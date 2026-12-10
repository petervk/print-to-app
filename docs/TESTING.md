# Testing

## Automated tests

The spec's Testing section defines four tiers. Tiers 1–3 run in GitHub Actions (`.github/workflows/ci.yml`) on every pull request and every push to `main`. Tier 4 (`.github/workflows/e2e.yml`) runs nightly on `main` and when started by hand; see "Tier 4 status" below.

| Tier | What | Where |
| --- | --- | --- |
| 1 | Debug and release (R8) builds, lint (errors fail), release APK permissions (`scripts/check-apk-permissions.sh`), release classpath allowlist (`app/release-classpath-allowlist.txt`), no plan files left in `.planning/` (`scripts/check-no-plan-files.sh`, ready PRs only) | CI, every PR |
| 2 | Plain JUnit tests of pure logic: `FileNames`, `Retention`, `PrinterConfig`, `PinnedPrinter` and its stored text form | `app/src/test`, CI |
| 3 | Robolectric tests: cleanup job, cache, notifications, dismiss, hand-off intents, setup screen, discovery session, `PrinterStore`, target picker | `app/src/test`, CI |
| 4 | Emulator end-to-end: print through the system print dialog with UI Automator (`PrintToShareEndToEndTest`), and the device checklist steps an emulator can run (`DeviceChecklistTest`, marked **(automated)** below) | `app/src/androidTest`, nightly |

Run them locally from the repo root (PowerShell):

```powershell
# Tiers 2 and 3 (no phone needed)
.\gradlew.bat testDebugUnitTest

# Tier 1 checks
.\gradlew.bat lintDebug checkReleaseClasspath
.\gradlew.bat assembleRelease -PdebugSignRelease
# Needs Git Bash or WSL for the script; or read the output of: aapt2 dump permissions <apk>
bash scripts/check-apk-permissions.sh app/build/outputs/apk/release/app-release.apk

# Tier 4: EMULATOR ONLY, never a phone, since it changes system settings.
# Have no other device connected. Prints test pages through the system dialog (about 4 minutes).
.\gradlew.bat connectedDebugAndroidTest
# One class or one test:
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.spaceklippe.printtoapp.DeviceChecklistTest"
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.spaceklippe.printtoapp.DeviceChecklistTest#openHandsThePdfToAViewer"
```

Test reports land in `app/build/reports/tests/testDebugUnitTest/index.html`. In Android Studio, right-click `app/src/test` → **Run 'Tests in…'**.

Notes:

- Run `connectedDebugAndroidTest` on an emulator only. `testOptions.animationsDisabled` turns the device's animation scales off, and on a real phone it can leave them off. The test fails at once on a non-emulator. If a phone's animations look wrong, reset them (use `-s <serial>` if more than one device is connected):

  ```powershell
  adb shell settings put global window_animation_scale 1.0
  adb shell settings put global transition_animation_scale 1.0
  adb shell settings put global animator_duration_scale 1.0
  ```

  The tests save the disabled print services list before enabling every service and put it back afterwards (#66). They grant the notification permission and leave it granted, since revoking it would stop the test; Gradle uninstalls the app after the run. `scripts/run-e2e.sh` exits before touching the device unless exactly one device is connected and it is an emulator. To check the restore, set the list to a print service that is installed (for example `adb shell settings put secure disabled_print_services com.android.bips/com.android.bips.BuiltInPrintService`), run the tests, and read it back: Android drops services that aren't installed from the list whenever an app is installed, so a made-up name is gone before the test starts.
- Notes on the tier 4 tests (`DeviceChecklistTest`, #85):
  - They run in the app's process, so they read `files/prints` directly and age files with `setLastModified`; no `run-as`.
  - Open is checked with an `ActivityMonitor` that catches the PDF viewer launch without opening a viewer, since CI's `google_apis` images have no PDF app.
  - Notifications off is tested by switching off the **Print jobs** channel in the system's channel settings (step 5's path). Revoking `POST_NOTIFICATIONS` (step 3) stops the app's process, which is the test's process too, so step 3 stays manual. `appops set … POST_NOTIFICATION` is refused on API 37. Gradle uninstalls the app after the run, which also resets the channel.
  - A collapsed notification is expanded with its `android:id/expand_button`; a swipe on the row counts as a tap on its body.
  - Android groups several notifications from one app under a summary tagged `ranker_group`; the tests count only tags ending in `.pdf`.
  - The failed job's message is read from `dumpsys print` (`status=`). The spooler's "Printer error" notification stays in the shade afterwards.
- Robolectric downloads an Android runtime jar the first time it runs, so the first local run is slow.
- A failing classpath check means a library outside the allowlist would ship in the APK. Test libraries belong in `testImplementation` or `androidTestImplementation` only. If an `androidx.core` update pulls in a new dependency, check what it is before adding it to the allowlist.
- `FileProvider` caches its roots in a static field, so Robolectric tests that build URIs call `TestPrints.resetFileProviderCache()` first.
- On Windows, 5 tests that build `content://` URIs are reported as skipped. `FileProvider` only understands `/` in file paths, so it can't build URIs from Windows paths under Robolectric. Phones are unaffected, and CI runs those tests on Linux.
- `mergeDebugUnitTestManifest` warns that the `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` removal has "no other declaration present". That's expected: the unit-test manifest merge doesn't include androidx.core's manifest. The app and release merges do, and the CI permission check confirms the release APK.

### Test seams

Where tests attach (see `AGENTS.md`, "Test-driven development").

| Seam | Catches | Misses |
| --- | --- | --- |
| Pure objects (`FileNames`, `JobTitles`, `PrintServiceStatus`, `PrinterConfig`, `Retention`, `PinnedPrinterCodec`) | Naming, rules, stored formats | Android behaviour |
| `PrinterStore`, `PrintFiles` | Persistence, expiry, cache | Real device storage behaviour |
| Activities, receiver and job service under Robolectric; observe intents, notifications, files, jobs | App wiring | OEM and background limits |
| `AddPrinterActivity.loader`: tests swap in an executor they step by hand (approved Dec 7, 2026, #63) | The loading state, the list filling in, a result after the screen closes | Real thread timing, how slow the query is on a phone |
| `ShareSpoolerService.printers()`, `pinnedFor()`, `printerIcon()`, session `publish`/`unpublish` | Printers offered, and their icons | The real spooler and job handling |
| Instrumented tests on an emulator (`app/src/androidTest`): print through the real dialog with `PrintDriver`, then check notifications (by tag), the shade's actions, the share sheet, the setup screen and `files/prints` (approved Dec 6, 2026, #85) | The real spooler, job failures, notification actions, hand-off, expiry at hand-off, orphan cleanup | Real source apps (Chrome, Gmail), the share target receiving the file, OEM behaviour, reboots |

### Tier 4 status (Dec 6, 2026): passing on CI emulators

Cause (#43, found Dec 6, 2026 on a local `google_apis` x86_64 API 36 emulator with the `pixel_6` profile, which failed 3 of 3 runs like CI): after Print is tapped, the spooler shows Android's print service warning, *"Use Print to App? Your document may pass through one or more servers…"*, and holds the job in `CREATED` until **OK** is tapped. The test didn't tap it, and since the dialog hides the Print button, the test wrongly logged the job as confirmed. The approval is lost when the app is reinstalled, so every CI run sees the warning. The local Play Store API 37 image doesn't show it. The test now taps **OK** when the warning appears (logged as `APPROVAL`) and only counts the job as confirmed once the warning is gone; with that, the API 36 run passed in 33 s, and the first CI run with the fix passed on API 35 and 36 (Dec 6, 2026). A second, rarer failure remains: in 1 of 3 local API 36 runs the job reached `QUEUED` but Android never bound the print service, and the idle spooler was frozen until the timeout (not yet understood). The test now logs `dumpsys print` as `SLOW` when no PDF has arrived 8 s after confirm, so the nightly runs show where such a job stops. The findings below are from before the cause was known.

`PrintToShareEndToEndTest` drives the real print dialog. On GitHub's emulators (google_apis x86_64, API 34, 35 and 36) it gets as far as tapping print, and the dialog confirms the job, but no PDF reaches `files/prints/`. Until the fix, the emulator workflow was manual-only. Each run uses about 13 runner-minutes (two API levels, about 6.5 minutes each; 40 minutes is the per-job timeout), which are free on a public repo.

What the CI runs established:

- The UI automation works. A control test printing to Android's own **Save as PDF** printer, on the same emulator and through the same dialog steps, reached the file picker in about 3 seconds after the tap. So the stall is on the path from the spooler to our `PrintService`, not in the dialog.
- After confirming, the spooler leaves the job in state 1 (`CREATED`) in `dumpsys print` and never moves it to queued, so `onPrintJobQueued` is never called. The test app's `PrintDocumentAdapter` sees one `onLayout` and one `onWrite` (the preview) and nothing after.
- Nothing crashes. Thread dumps of the spooler, its PDF renderer (`PdfManipulationService`) and the app show all three idle, waiting.
- API 34's dialog took more than 90 seconds to open, so the CI matrix is API 35 and 36.

Local result (Dec 1, 2026): the test **passes** on an Android Studio emulator (`Medium_Phone_API_37.0`, Android 17) with `.\gradlew.bat connectedDebugAndroidTest`, in about 40 seconds. That shows the flow works on that one emulator; the stall was seen on GitHub's CI emulators (API 34 to 36, google_apis x86_64), and its cause was found on Dec 6 (above). Run it on an emulator only, never on a personal phone: its setup clears the system's list of disabled print services and grants permissions, and it failed on the Pixel 6 Pro (not diagnosed, and not worth chasing). Run with one device connected: with two, Gradle runs the tests on both at once.

The nightly schedule in `e2e.yml` is back on (Dec 6, 2026; 2:23 Toronto time, `main` only). A failed nightly run shows in the Actions tab and in GitHub's failed-workflow email; start a run by hand from Actions → **End-to-end (emulator)** → **Run workflow**.

# Device testing

The print flow can only be tested on a real phone: a PrintService needs a real source app (Chrome, Gmail) to print from. Run this checklist before marking a milestone done. Commands are for PowerShell on Windows with the phone connected over `adb`.

## Useful commands

`run-as` works only on debug builds. Checklist steps that need it (to list or age the cached files) are marked **(debug only)**; on a release build, skip them and list them in the Publish issue.

```powershell
# List the cached PDFs
adb shell run-as com.spaceklippe.printtoapp ls -l files/prints

# Make every cached PDF look old, so it counts as expired
adb shell "run-as com.spaceklippe.printtoapp sh -c 'touch -t 202001010000 files/prints/*'"

# Is the cleanup job scheduled? "Could not find job 1" means no.
adb shell cmd jobscheduler get-job-state com.spaceklippe.printtoapp 1

# The job's check interval (only while it is scheduled)
adb shell "dumpsys jobscheduler | grep -m 1 -A 4 'JOB #.*printtoapp'"

# Run the cleanup job now instead of waiting for its interval
adb shell cmd jobscheduler run -f com.spaceklippe.printtoapp 1
```

Notes:

- Don't run `dumpsys jobscheduler` unfiltered: it prints hundreds of lines and ignores a package argument. A "Broken pipe" message after `grep -m` is harmless.
- `adb shell` treats `<` and `>` as redirects, so never paste a `<placeholder>` literally.
- After a forced run, Android places the next periodic window two to three hours out. That's expected.
- Print real web pages from Chrome. A `data:` URL typed into the address bar becomes a search, so it can't be used as a quick test page.
- Sideloaded builds may trigger a Google Play Protect "send app for a security check?" prompt. Tap **Don't send**; the install continues.

## API level and failure-case matrix

Run the checklist below on the levels in the first table, and the cases in the second. "Emulator" means it can run on an emulator without touching a phone; nightly CI covers API 35 and 36 only (`e2e.yml`), so every other level is a by-hand emulator run (Android Studio, one device connected). The minimum and target levels are in the spec; this table is why each level is on the list.

| API | Why it matters | Check | Where |
|---|---|---|---|
| 26 (minSdk, Android 8.0) | Oldest supported. Notification channels exist but there is no notification permission; `JobScheduler` periodic jobs and the print service must work | Print, notification **Share** and **Open**, cleanup job scheduled (`get-job-state`), Delete all | Emulator (`google_apis` x86, 26) |
| 30+ (Android 11) | Package visibility: without the `<queries>` entry for PDF share targets the picker and pinned printers find no apps | Add printer lists apps that take a PDF; a pinned printer hands off to its target | Emulator (30 or 31) |
| 33+ (Android 13) | `POST_NOTIFICATIONS` is a runtime permission | Fresh install: the app asks; deny, then print: the job fails with the notifications-off message; Allow notifications flow works (see "Recovery and notifications off") | Emulator (33 or 34) |
| 35, 36 (36 = targetSdk) | Nightly CI levels. The spooler's "Use Print to App?" approval dialog appears here | Nightly `DeviceChecklistTest` green; the full checklist by hand on a release build | CI emulator, then the phone's own level by hand |
| 37 | Newest; the local emulator is `Medium_Phone_API_37.0` | Full tier 4 run, plus "Print service on/off status" | Emulator |

| Failure case | Expected | Where |
|---|---|---|
| Notifications denied or channel off | Job fails with the notifications-off message; no file is left; turning it on again works | Channel: automated. Permission revoke: manual (it stops the test's own process). Run on API 33+ |
| Low storage | "Your phone is out of space..." and no `.part` file; printing works again after freeing space | Emulator only; see "Recovery and notifications off", storage full |
| Rapid jobs | Print five times in quick succession: five distinct files (no overwrites), five notifications, setup screen counts 5, one cleanup job | Emulator or phone; by hand (the checklist's print-twice steps cover two) |
| Reboot | No cleanup job after restart, files still there; the next print or app open runs cleanup and reschedules | Emulator (`adb reboot`); see the "Reboot gap" step |
| No PDF viewer | **Open** shows a message instead of crashing and keeps the notification | Automated up to the viewer launch (CI images have no PDF app); on an image with no viewer, check the message by hand |
| Target uninstalled | Printer shows unavailable; Print to App still works; reinstalling restores it | Emulator; see "Pinned printers", steps 8 and 9 |
| Target updated so it drops PDFs | "... no longer takes PDFs"; hand-off uses the share sheet | Robolectric only (#57); can't be staged on an emulator without a custom APK |

## Checklist

Steps marked **(automated)** are covered by `DeviceChecklistTest` on the nightly emulator run; check its latest result in Actions → **End-to-end (emulator)** instead of repeating them, and still run them by hand on a release build. The share target receiving the file, printing from Chrome and Gmail, the notification permission revoke and the deny-then-settings flow stay manual.

Install with `.\gradlew.bat installDebug`. Enable the service under Settings → Connected devices → Printing, and allow notifications. Android may show its "Your document may pass through one or more servers" warning when you enable the service or first pick the printer: tap **OK**. Check that the README's wording still matches what the device shows.

**Printing and hand-off (M1)**

1. Print a page from Chrome to **Print to App**. A "<title> ready" notification appears. **(automated, from the app instead of Chrome)**
2. Tap **Share**: the share sheet opens with the PDF. Send it to an app and check that it arrives.
3. Print again, tap **Open**: the PDF opens in the default viewer. **(automated up to the viewer launch)**
4. **(debug only)** Print again and swipe the notification away: `ls` no longer shows that file. **(automated)**
5. Also print from Gmail and from a web app such as Plan to Eat.
6. With a PIN or pattern lock set, go to Settings → Notifications → Notifications on lock screen (wording varies by OEM) and choose to hide sensitive content. Print, then lock the phone: the lock screen shows "PDF ready" with no job title, printer name or file name. Unlock: the notification shows the full title. Switch back to showing all content and lock again: the full title shows on the lock screen. (#50)

**Cleanup and settings (M2)**

1. Open the setup screen's app bar menu (⋮) and tap **Settings**. **Keep PDFs for** shows **24 hours** on a fresh install, in light and dark mode. Tap it: the drop-down lists 1 hour, 24 hours and 7 days, and is easy to read in both modes. Back returns to the setup screen.
2. Print a page. `get-job-state` shows the job; the interval is 1 h.
3. **(debug only)** Age the file and force a run: the file and its notification are gone. With no files left, `get-job-state` says "Could not find job 1".
4. **(debug only)** Print, open the app, tap **Settings**, pick **1 hour**: the interval changes to 15 min. Close and reopen Settings: it still shows 1 hour. Age the file, then go Home and reopen the app: the file is deleted on open and the screen says "No PDFs saved."
5. **(debug only)** Set 24 hours again. Print twice. The setup screen says "2 PDFs, …". Tap **Delete all**: a dialog asks "Delete 2 PDFs?" with their size. Tap **Cancel**: nothing changes. Tap **Delete all** again and **Delete**: both notifications go, `ls` is empty, no job, and **Share all** and **Delete all** are hidden. **(automated, with one PDF)**
6. Print twice, tap **Share all**, and send to an app that takes several files (Gmail, Drive): both PDFs arrive. With one PDF saved, **Share all** works with an app that takes only one file. The notifications stay.
7. **(debug only)** Print once and dismiss the notification: `ls` is empty, no job.
8. **(debug only)** Reboot gap: print, reboot. No job is scheduled, but the file is still there. Age it and open the app: it is deleted.
9. **(debug only)** Late job: print, age the file but don't force a run, then tap **Share** on the notification. It says "That PDF was deleted. Print it again.", no share sheet opens, and `ls` no longer shows the file. Repeat with **Open**. **(automated)**

**Safe saving (M6)**

1. **(debug only)** Print a long page from Chrome, then run the `ls` command above: there is one `.pdf` and no `.part` file. **(automated, 30 pages from the app)**
2. **(debug only)** Leave a fake orphan, then open the app: `ls` no longer shows it. **(automated)**

   ```powershell
   adb shell run-as com.spaceklippe.printtoapp touch files/prints/orphan.pdf.part
   ```

**Pinned printers (M4)**

Needs an app that accepts PDFs through share installed (Claude, Gmail, Drive).

1. Open the app. **Quick printers** says "No quick printers yet." Tap **Add quick printer**: the screen opens at once, may show "Looking for apps…" briefly, then lists installed apps that accept a PDF, with icons (#63). Tap Claude, keep the suggested name, **Save**. You return to the setup screen and it lists the printer, "Sends to Claude".
2. Print from Chrome. The print dialog's printer list now has **Claude**, with Claude's icon, as well as **Print to App** with the app's own icon (#90). The setup screen's row shows Claude's icon too. Choose Claude and print: the notification says "Tap to send the PDF to Claude" with **Send to Claude** and **Open** actions.
3. Tap **Send to Claude**: Claude opens with the PDF attached and no share sheet appears. On a debug build, check the file name (`ls` above): `...-print-to-app-claude.pdf`.
4. Print to **Print to App** again: the share sheet still appears, and the name has no app suffix.
5. **Rename** the printer to "Work Claude". Reopen the print dialog: the new name shows, and Android still pre-selects it if it was the last printer used.
6. Add a second printer for an app with several share targets, if you have one: each target is listed separately.
7. Android print settings → Print to App → **Add printer** (the three-dot menu in some versions) opens the same picker.
8. Uninstall the target app. The setup screen says it isn't installed and shows the Print to App icon on that row; the print dialog shows the printer as unavailable and **Print to App** still works. Reinstall it: the printer works again. A target that is installed but no longer takes PDFs ("Claude no longer takes PDFs. Delete this printer.") needs an app update that drops its share filter, which can't be staged on a phone; the Robolectric tests cover it (#57).
9. Print to a pinned printer, then uninstall its app before tapping the notification. Tapping falls back to the share sheet.
10. **Delete** the printer and confirm. It disappears from the setup screen and the print dialog.
    Delete it, then print from Chrome again and open the printer list: it is no longer offered as a working printer (#64; the print service drops ids it no longer knows when the dialog starts discovery or tracks a printer, not only when it validates). A dialog left open while you delete is not refreshed live, which is accepted. On API 37 the system print dialog may still list a deleted printer greyed out, from its own history of printers used; tapping it does nothing, so no job can be sent. The service already asks the system to remove it, and an app can't clear that history, so this is accepted (#136).
11. Dialogs in both modes (#100). Switch dark mode on, then off, and in each mode open the **Printer name** dialog (pick an app on **Add a quick printer**), **Rename**, and **Delete**. Each dialog's background matches the mode, and the title, name, message and buttons are easy to read.

    ```powershell
    adb shell cmd uimode night yes   # dark mode; "night no" for light
    ```

**Recovery and notifications off (M6)**

1. Print, tap the notification's **Share**, then back out of the share sheet. Open the app: **Saved PDFs** says "1 PDF, …". **Share all** opens the share sheet with the PDF; **Delete all** asks "Delete 1 PDF?" with "Its notification goes away too", then deletes it. **(automated)**
2. Print, reboot, open the app: the PDF is still counted under **Saved PDFs**.
3. Turn notifications off:

   ```powershell
   adb shell pm revoke com.spaceklippe.printtoapp android.permission.POST_NOTIFICATIONS
   ```

   Print from Chrome: the job fails with "Turn on notifications for Print to App, then print again." (check where Android shows it) and no new file is saved.
4. Open the app: it says notifications are off, and so does **Settings**. Tap **Allow notifications** and deny: the system notification settings open. Turn them on and return: the screen says they are on, and printing works.
5. **(debug only)** Block only the channel (**automated** up to the failed job and no file; the app screen and turning it back on are manual): in Settings → Apps → Print to App → Notifications, leave notifications on but turn off **Print jobs**. Open the app: it says notifications are off. Print from Chrome: the job fails with the same message and no new file is saved:

   ```powershell
   adb shell run-as com.spaceklippe.printtoapp ls files/prints
   ```

   Tap **Allow notifications**: the **Print jobs** channel settings open. Turn it on and return: the screen says notifications are on, and printing works.
6. **(debug only)** Storage full (emulator only, never on your phone): fill the storage, leaving less than the PDF needs:

   ```powershell
   adb shell df -h /data
   adb shell fallocate -l 5G /sdcard/Download/fill.bin   # set the size to just under the free space shown
   ```

   Print from Chrome: the job fails with "Your phone is out of space. Delete some files, then print again." and `adb shell run-as com.spaceklippe.printtoapp ls files/prints` shows no new file and no `.part` file. Then `adb shell rm /sdcard/Download/fill.bin` and print again: it works.
   Also check the saved PDF survives: after a successful print with storage low, `adb shell run-as com.spaceklippe.printtoapp ls files/prints` still lists it a minute later (#137).

**About screen (M5)**

1. Open the app and tap the app bar menu (⋮), then **About**. The version, version code and build id show; a local build shows version `dev` (1), and the build id matches `git rev-parse --short=7 HEAD`. A build of tag `v1.2.3` shows `1.2.3` (1002003).
2. Under **Source code**, **See the code** and **Report a problem** open the GitHub pages in the browser.
3. **Read the GPL-3.0** and **Read the Apache 2.0 licence** open in the browser. Check the page in light and dark mode and at the largest font size; it scrolls and nothing is cut off.
4. **Support this app** shows a **Donate** button that opens the donation page in the browser. In a build made with `-PplayBuild` (`.\gradlew.bat installDebug -PplayBuild`) the whole section is gone (automated in `AboutActivityTest` for whichever build runs; check the Play build by hand).
5. Back returns to the setup screen. In `adb shell dumpsys package com.spaceklippe.printtoapp | grep -i permission`, only POST_NOTIFICATIONS appears.

**Accessibility pass (M7, #56)**

1. Turn on TalkBack. On the setup screen, swipe through every control. Each quick printer's overflow button is announced with the printer name ("More options for Work"); its menu offers Rename and Delete.
2. Walk setup, the Add quick printer picker, the name and delete dialogs, Saved PDFs and Settings with TalkBack and with a keyboard (`adb shell input keyevent KEYCODE_TAB`). Focus reaches every control in a sensible order and nothing is skipped, and the focused button shows a clear dark outline in light and dark mode (#133).
3. Set font size to the largest (Settings → Display) and repeat on each screen and dialog: text wraps or scrolls and no button is cut off. Check that a quick printer row (name, status, overflow button) still fits.
4. Repeat in dark mode. Secondary text and button labels stay readable.
5. Enable Accessibility Scanner or Android Studio's accessibility check where available: no touch target under 48dp (including the name field in the Printer name and Rename dialogs, #132) and no contrast warnings.

**Release build**

Run `.\gradlew.bat installRelease -PdebugSignRelease` and repeat the M1 checks plus **Delete all** through the app. `run-as` doesn't work here, but `cmd jobscheduler run -f com.spaceklippe.printtoapp 1` should still print "Running job [FORCED]". A crash or `ClassNotFoundException` in `adb logcat` means R8 removed something it shouldn't have.

**Print service on/off status (#83)**

1. Fresh install, never printed: the setup screen shows the big **Open print settings** button, not "Print to App is on."
2. Turn on Print to App in print settings, print once from Chrome (tap OK on the warning), open Print to App: it shows **Print to App is on.** and a small **Print settings** link.
3. Turn Print to App off in print settings and return to the app: the big button is back. Turn it on again: "is on" returns.
4. Run steps 1 to 3 on API 37 too. If "is on" still shows after step 3, the setting is blocked there: `adb shell settings get secure disabled_print_services` should list `com.spaceklippe.printtoapp/...ShareSpoolerService` while it is off. Tell Claude, and the check will be changed.

**App icon (#19)**

1. Install the build. The launcher icon is a teal box with an arrow on white, not the old blue printer circle. Long-press it and drag: the icon keeps its shape under round, squircle and square masks (Settings → Wallpaper & style → Icon shape, where the phone has it) and nothing is cropped.
2. Android 13 or newer: turn on **Themed icons** (Settings → Wallpaper & style). The icon becomes a single-colour version of the same mark.
3. Print from Chrome. The "ready" notification's small icon is a white box with an arrow, not a solid square or blob.
4. In Chrome's print dialog, **Print to App** shows the mark in white on a teal circle. The same circle shows on setup screen rows for a quick printer whose app is uninstalled.

## Website (#36)

After the site is first published, or after a change to `site/`: open `https://printtoapp.spaceklippe.com` and `/privacy/` on a phone. Both load over HTTPS, the three screenshots show, and the privacy text still matches About and the spec (no internet permission, notifications only, deletion on dismiss or after the retention time).
