# Notes for coding agents

Read `docs/SPEC.md` first. It is the source of truth for what this app does and why. If a change alters a decision recorded there, update the spec in the same commit.

## Hard rules

- **No network access.** The only permission is `POST_NOTIFICATIONS`. Never add `INTERNET` or any analytics, crash-reporting or ad SDK. Users print bank and medical documents through this app.
- **SDK levels:** minSdk 26, compileSdk/targetSdk 36. Don't lower minSdk.
- **Dependencies:** AndroidX only. Ask before adding anything else.
- **Files:** print output lives only in `cacheDir/prints/`, is shared via the `FileProvider` (`${applicationId}.files`), and is deleted on dismiss or expiry.
- **Licence:** GPL-3.0. Don't add code under an incompatible licence.
- **Play build:** no donation links or prompts (Play policy). Donation links belong only in GitHub/F-Droid builds.

## Build

- Gradle wrapper 8.14.8, AGP 8.13.2, Kotlin 2.0.21, Java 17 target, Gradle JVM 21 (Gradle 8.14 cannot run on Java 25, which Android Studio bundles; set JAVA_HOME to a JDK 21 for command-line builds).
- `./gradlew assembleDebug` (Windows: `.\gradlew.bat installDebug` with a phone connected).
- PrintService behaviour must be tested on a real device: enable the service under Settings → Connected devices → Printing, then print from Chrome.

## Code map

- `ShareSpoolerService` — PrintService, discovery session (`SharePrinterSession`), job handling.
- `PrintFiles` — cache folder, naming, URIs, expiry.
- `Notifications` — channel and "ready" notification.
- `HandoffActivity` — invisible activity that opens the share sheet or viewer.
- `DismissReceiver` — deletes the file on notification dismiss.
- `MainActivity` — first-run setup screen.

## Commits

Plain-English commit messages: a short summary line, then what changed and why.
