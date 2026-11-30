# Print to Share

Print to Share is an Android print service that turns any app's Print button into a Share button.

It adds a virtual printer called **Share…**. Print from any app, pick that printer, tap the notification, and the PDF opens in the Android share sheet. From there you can send it to Claude, email, Drive, or any app that accepts PDFs. It's useful for apps that can print but can't share, and for web pages behind a login where sharing a link is useless.

## Privacy

- No internet permission. The only permission is notifications.
- PDFs are kept in the app's private cache and deleted when you swipe the notification away, or after 24 hours.
- No analytics, ads or tracking.

## Status

MVP (milestone M1): the Share… printer, PDF to cache, notification, and share sheet. Pinned direct-send printers are next. See the specification for the full plan.

## Build and run (Windows)

Install the tools:

```powershell
winget install --id Google.AndroidStudio -e
winget install --id Git.Git -e
```

1. Open Android Studio once and finish the setup wizard. It installs the Android SDK.
2. Clone the repo and open the folder in Android Studio (**File → Open**). Let Gradle sync. If it offers to upgrade the Android Gradle Plugin, accept.
3. On your phone, enable **Developer options**, then **USB debugging** or **Wireless debugging**, and connect it.
4. Click **Run**, or from a terminal in the repo:

   ```powershell
   .\gradlew.bat installDebug
   ```

   The command line needs `ANDROID_HOME` set to the SDK path (usually `%LOCALAPPDATA%\Android\Sdk`) or a `local.properties` file with `sdk.dir=...`. Android Studio creates `local.properties` on first sync. It also needs `JAVA_HOME` pointing at a Java 21 JDK, not the Java 25 bundled with Android Studio, which Gradle 8.14 can't run on. The Java 21 that Android Studio downloads works: `setx JAVA_HOME "%USERPROFILE%\.jdks\jbr-21.0.11"` (adjust the folder name), then open a new terminal.

5. Open the app, tap **Open print settings**, and turn on **Print to Share**. Allow notifications.
6. In Chrome, print a page, choose **Share…** as the printer, tap the download/print button, then tap the notification.

## Licence

GPL-3.0. See [LICENSE](LICENSE).
