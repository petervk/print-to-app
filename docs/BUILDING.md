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

   The command line needs `ANDROID_HOME` set to the SDK path (usually `%LOCALAPPDATA%\Android\Sdk`) or a `local.properties` file with `sdk.dir=...`. Android Studio creates `local.properties` on first sync. Gradle downloads the JDK 21 it builds with on first run, so `JAVA_HOME` can point at any JDK 17 or newer, including the one bundled with Android Studio.

   To test a shrunk release build, run `.\gradlew.bat installRelease -PdebugSignRelease`. That signs it with your local debug key, so use it only for testing.

5. Open the app, tap **Open print settings**, and turn on **Print to Share**. Allow notifications.
6. In Chrome, print a page, choose **Share…** as the printer, tap the download/print button, then tap the notification.

See [TESTING.md](TESTING.md) for the device checklist and [SPEC.md](SPEC.md) for what the app does and why.
