# Device testing

The print flow can only be tested on a real phone: a PrintService needs a real source app (Chrome, Gmail) to print from. Run this checklist before marking a milestone done. Commands are for PowerShell on Windows with the phone connected over `adb`.

## Useful commands

`run-as` works only on debug builds.

```powershell
# List the cached PDFs
adb shell run-as com.petervk.printtoshare ls -l cache/prints

# Make every cached PDF look old, so it counts as expired
adb shell "run-as com.petervk.printtoshare sh -c 'touch -t 202001010000 cache/prints/*'"

# Is the cleanup job scheduled? "Could not find job 1" means no.
adb shell cmd jobscheduler get-job-state com.petervk.printtoshare 1

# The job's check interval (only while it is scheduled)
adb shell "dumpsys jobscheduler | grep -m 1 -A 4 'JOB #.*printtoshare'"

# Run the cleanup job now instead of waiting for its interval
adb shell cmd jobscheduler run -f com.petervk.printtoshare 1
```

Notes:

- Don't run `dumpsys jobscheduler` unfiltered: it prints hundreds of lines and ignores a package argument. A "Broken pipe" message after `grep -m` is harmless.
- `adb shell` treats `<` and `>` as redirects, so never paste a `<placeholder>` literally.
- After a forced run, Android places the next periodic window two to three hours out. That's expected.
- Sideloaded builds may trigger a Google Play Protect "send app for a security check?" prompt. Tap **Don't send**; the install continues.

## Checklist

Install with `.\gradlew.bat installDebug`. Enable the service under Settings → Connected devices → Printing, and allow notifications.

**Printing and hand-off (M1)**

1. Print a page from Chrome to **Share…**. A "<title> ready" notification appears.
2. Tap **Share**: the share sheet opens with the PDF. Send it to an app and check that it arrives.
3. Print again, tap **Open**: the PDF opens in the default viewer.
4. Print again and swipe the notification away: `ls` no longer shows that file.
5. Also print from Gmail and from a web app such as Plan to Eat.

**Cleanup and settings (M2)**

1. Retention shows **24 hours** on a fresh install, in light and dark mode.
2. Print a page. `get-job-state` shows the job; the interval is 1 h.
3. Age the file and force a run: the file and its notification are gone. With no files left, `get-job-state` says "Could not find job 1".
4. Print, open the app, pick **1 hour**: the interval changes to 15 min. Age the file, then go Home and reopen the app: the file is deleted on open and the screen says "No PDFs stored."
5. Set 24 hours again. Print twice, tap **Clear all**: both notifications go, `ls` is empty, no job.
6. Print once and dismiss the notification: `ls` is empty, no job.
7. Reboot gap: print, reboot. No job is scheduled, but the file is still there. Age it and open the app: it is deleted.

**Release build**

Run `.\gradlew.bat installRelease -PdebugSignRelease` and repeat the M1 checks plus Clear all through the app. `run-as` doesn't work here, but `cmd jobscheduler run -f com.petervk.printtoshare 1` should still print "Running job [FORCED]". A crash or `ClassNotFoundException` in `adb logcat` means R8 removed something it shouldn't have.
