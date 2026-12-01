# Notes for coding agents

Read `docs/SPEC.md` first. It is the source of truth for what this app does and why. If a change alters a decision recorded there, update the spec in the same commit.

## Hard rules

- **No network access.** The only permission is `POST_NOTIFICATIONS`. Never add `INTERNET` or any analytics, crash-reporting or ad SDK. Users print bank and medical documents through this app.
- **SDK levels:** minSdk 26, targetSdk 36, compileSdk = latest stable (currently 37). Don't lower minSdk. Raise targetSdk only deliberately, after testing the print flow on a real device, since it changes runtime behaviour; compileSdk can follow the newest stable SDK freely.
- **Dependencies:** `androidx.core` only, for `FileProvider`. Prefer platform APIs (minSdk 26 covers notification channels, `JobScheduler`, `SharedPreferences`). Ask before adding any library, AndroidX included.
- **Files:** print output lives only in `cacheDir/prints/`, is shared via the `FileProvider` (`${applicationId}.files`), and is deleted on dismiss or expiry.
- **No boot permission.** Don't add `RECEIVE_BOOT_COMPLETED` or `setPersisted(true)` on the cleanup job. A reboot drops the job by design; files wait for the next print or app open (see the spec's Manifest section).
- **Licence:** GPL-3.0. Don't add code under an incompatible licence.
- **Play build:** no donation links or prompts (Play policy). Donation links belong only in GitHub/F-Droid builds.

## Build

- Gradle wrapper 9.9.2, AGP 9.5.3 with built-in Kotlin (no `org.jetbrains.kotlin.android` plugin; set Kotlin options in the top-level `kotlin { compilerOptions { } }` block), Java 17 target. The Gradle daemon runs on JDK 21, set in `gradle/gradle-daemon-jvm.properties` and downloaded automatically by the foojay toolchain resolver.
- Don't add AGP opt-out flags (`android.builtInKotlin=false`, `android.newDsl=false` and similar) to `gradle.properties`; AGP 10 removes them. Migrate instead.
- `./gradlew assembleDebug` (Windows: `.\gradlew.bat installDebug` with a phone connected).
- Release-build smoke test: `.\gradlew.bat installRelease -PdebugSignRelease` (debug-signed, local only). Use it to check that R8 shrinking hasn't broken the print flow. There is no real release signing config yet.
- PrintService behaviour must be tested on a real device: enable the service under Settings → Connected devices → Printing, then print from Chrome. `docs/TESTING.md` has the device checklist and `adb` commands; extend it when adding features.

## Code map

- `ShareSpoolerService` — PrintService, discovery session (`SharePrinterSession`), job handling.
- `PrintFiles` — cache folder, naming, URIs, expiry, cache size, Clear all.
- `CleanupJobService` — periodic JobScheduler job that deletes expired files; `sync()` schedules or cancels it.
- `Settings` — retention period (`Retention` enum) in SharedPreferences.
- `Notifications` — channel and "ready" notification.
- `HandoffActivity` — invisible activity that opens the share sheet or viewer.
- `DismissReceiver` — deletes the file on notification dismiss.
- `MainActivity` — setup screen, retention setting, Clear all.

## Commits

Plain-English commit messages: a short summary line, then what changed and why.
