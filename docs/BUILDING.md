# Building and running (Windows)

Install the tools:

```powershell
winget install --id Google.AndroidStudio -e
winget install --id Git.Git -e
```

1. Open Android Studio once and finish the setup wizard. It installs the Android SDK.
2. Clone the repo and open the folder in Android Studio (**File → Open**). Let Gradle sync.
3. On your phone, enable **Developer options**, then **USB debugging** or **Wireless debugging**, and connect it. An emulator works too.
4. Click **Run**, or from a terminal in the repo:

   ```powershell
   .\gradlew.bat installDebug
   ```

   The command line needs `ANDROID_HOME` set to the SDK path (usually `%LOCALAPPDATA%\Android\Sdk`) or a `local.properties` file with `sdk.dir=...`. Android Studio creates `local.properties` on first sync. Gradle downloads the JDK 21 it builds with on first run, so `JAVA_HOME` can point at any JDK 17 or newer, including the one bundled with Android Studio. A plain PowerShell window usually has no `JAVA_HOME`, and `gradlew.bat` then fails with "JAVA_HOME is not set". Point it at the bundled JDK, for this window only or for good:

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"   # this window only
   [Environment]::SetEnvironmentVariable("JAVA_HOME", "C:\Program Files\Android\Android Studio\jbr", "User")   # new windows from now on
   ```

   To test a shrunk release build, run `.\gradlew.bat installRelease -PdebugSignRelease`. That signs it with your local debug key, so use it only for testing.

   Local builds are version `dev` unless the checked-out commit has a `vMAJOR.MINOR.PATCH` tag. Release signing is described in [RELEASING.md](RELEASING.md).

5. Open the app, tap **Open print settings**, and turn on **Print to App**. Allow notifications.
6. In Chrome, print a page, choose **Print to App** as the printer, tap the download/print button, then tap the notification.

## Reproducible builds

F-Droid rebuilds the app from source and expects the same APK as the published one (#29), so builds must not depend on where, when or by whom they run.

- The **Reproducible build** workflow (Actions → Reproducible build → Run workflow) builds one commit twice from separate checkouts: the second in another directory, time zone (`Asia/Tokyo`), locale (`de_DE.UTF-8`) and umask, with an empty Gradle home. It compares the unsigned release APKs byte for byte and, if they differ, lists the APK entries that changed. It also runs on PRs that change the workflow.
- The build id on the About screen is the first 7 characters of the commit id, in CI (`GITHUB_SHA`) and locally (`git rev-parse HEAD`). Before #68, local builds used `git rev-parse --short=7`, which can return more than 7 characters.
- The release APK leaves out the signed dependency list (`dependenciesInfo.includeInApk = false`), which isn't reproducible.

First run, Dec 7, 2026 (PR #122, commit 3074b45): the two APKs were byte-identical (SHA-256 `e5092b85ff46bf2d6c3f8f63d0865dc6c1fed3427d9ff86375b2da8e279f52f8`). Tools: Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21, Gradle daemon on JetBrains JDK 21 (from `gradle-daemon-jvm.properties`), launcher JVM Temurin 21.0.13.1, GitHub runner image ubuntu26 20261129.15.1, build-tools 34.0.0 to 37.0.0 installed. Both builds ran on one runner, so the OS image and Android SDK were the same; a different machine or SDK isn't covered yet.

## Play build flag

Add `-PplayBuild` to hide the donation section for Google Play (`./gradlew bundleRelease -PplayBuild`; locally `.\gradlew.bat installDebug -PplayBuild`). Without it, the build shows the **Support this app** section: this is the default for the GitHub and F-Droid APK. Details: [RELEASING.md](RELEASING.md), "Play build and donation links".

## F-Droid

F-Droid builds each release from the public source and, because the build is reproducible, publishes our signed APK after checking its own build matches (#29). Three pieces:

- **Store text and icon** live in this repo, in `fastlane/metadata/android/en-US/` (`title.txt`, `short_description.txt` up to 80 characters, `full_description.txt` up to 4000, `images/icon.png`). F-Droid reads them from the tagged commit. Add `changelogs/<versionCode>.txt` (up to 500 bytes) for a release if you want release notes; versionCode is `major * 1,000,000 + minor * 1,000 + patch`, so v1.0.0 is `1000000.txt`. Phone screenshots are in `phoneScreenshots/` (1 print dialog, 2 notification, 3 setup screen); the website uses copies in `site/img/`.
- **The build recipe** is `docs/fdroid/com.spaceklippe.printtoapp.yml`. It takes effect only as `metadata/com.spaceklippe.printtoapp.yml` in a merge request to [fdroiddata](https://gitlab.com/fdroid/fdroiddata), which only Peter can open. It accepts only our release key (`AllowedAPKSigningKeys`), fetches the signed APK from GitHub Releases (`Binaries`) and has no automatic update check, because versionCode comes from the git tag and F-Droid can't read it from Gradle. Add a `Builds` entry per release.
- **Merge request text** is drafted in `docs/fdroid/MERGE-REQUEST.md`. The recipe passes `fdroid lint` and `fdroid rewritemeta` (checked Dec 8, fdroidserver 2.4.6; lint needs fdroiddata's `config/categories.yml`).
- **JDK 21 daemon (#30).** The Gradle daemon is pinned to JetBrains JDK 21 and downloaded from foojay. F-Droid's build server may not allow that download, so the recipe installs OpenJDK 21 and deletes `gradle/gradle-daemon-jvm.properties` and the foojay plugin line in `settings.gradle.kts` before building (F-Droid's scanner rejects foojay as a "usual suspect", MR 61266). The recipe file in `docs/fdroid/` has no comments because `fdroid rewritemeta` strips them; the notes live here and in `MERGE-REQUEST.md`. Save it with LF line endings. The **Reproducible build** workflow's third build does the same on the runner's Temurin 21 and must match the other two byte for byte. Whether the real F-Droid server accepts the recipe, and builds the same APK on Debian's OpenJDK, is only known after their review and first build.

## Setting up the emulator (Windows)

1. Turn on **Windows Hypervisor Platform** (Windows Features, or from an admin PowerShell: `Enable-WindowsOptionalFeature -Online -FeatureName HypervisorPlatform`). Leave **Virtual Machine Platform** on. You don't need Hyper-V. Enabling takes a few minutes, and the restart can take up to about 15.
2. In Android Studio's SDK Tools, leave **Android Emulator hypervisor driver (installer)** unticked. It's only for machines without the Windows hypervisor, and installing both can conflict.
3. Check acceleration:

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -accel-check
   ```

   It should report that WHPX is usable.

4. In Device Manager, create the emulator from a **Google APIs** system image (not **Google Play**) to match CI (`google_apis`, x86_64). Play images behave differently: for example, they don't show the "Use Print to App?" print service warning that CI sees.
5. After a cold boot, a "System UI isn't responding" dialog is normal while the emulator settles. Tap **Wait**, not **Close app**.

Run the emulator test (`.\gradlew.bat connectedDebugAndroidTest`) on an emulator only, with one device connected. See [TESTING.md](TESTING.md).

## Windows and Android Studio notes

- A sync stuck on "Building model…" usually means Android Studio is downloading `gradle-*-src.zip`, or stale IDE state. Turn off the Gradle source download, or use File → Invalidate Caches.
- `MISSING_AGENT_RESPONSES` on Run comes from Apply Changes. Stop, then Run, or uninstall the app.
- Windows Defender slows Gradle a lot. Add exclusions for `~\.gradle`, `~\.android`, the code folder, `java.exe` and `studio64.exe`.
- The ~155 "failed requests" to Google Maven during sync are normal: Gradle falls back to Maven Central.
- Android drops plain double quotes from string resources, so use typographic quotes.
- Keep the clone outside OneDrive: it locks files during builds.
- Git Credential Manager is enough for GitHub pull and push.
- Inspect the print cache on a debug build: `adb shell run-as com.spaceklippe.printtoapp ls -l files/prints`. On a release build `run-as` fails with "package not debuggable", which tells you which build is installed.
- After merging on GitHub: in Studio, check out `origin/main` if there's no local `main`, then delete the old local branch.

See [TESTING.md](TESTING.md) for the device checklist and [SPEC.md](SPEC.md) for what the app does and why.
