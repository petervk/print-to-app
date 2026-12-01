# Print to Share

Print to Share is an Android print service that turns any app's Print button into a Share button.

It adds a virtual printer called **Share…**. Print from any app, pick that printer, tap the notification, and the PDF opens in the Android share sheet. From there you can send it to Claude, email, Drive, or any app that accepts PDFs.

## Fewer taps than Save as PDF

If you print to PDF, save the file, then dig it out of Files just to share it with another app, Print to Share halves the taps. The print job goes straight to a notification, and one tap opens the share sheet.

```mermaid
flowchart TB
    subgraph before["Save as PDF: 8 taps"]
        direction LR
        a1["Print"] --> a2["Download<br/>button"] --> a3["Save"] --> a4["Files<br/>app"] --> a5["Downloads"] --> a6["Long-press<br/>the PDF"] --> a7["Share"] --> a8["Pick<br/>the app"]
    end
    subgraph after["Print to Share: 4 taps"]
        direction LR
        b1["Print"] --> b2["Print<br/>button"] --> b3["Notification"] --> b4["Pick<br/>the app"]
    end
    before ~~~ after
```

Each box is one tap, counted once Android remembers your printer, which it does for both routes. The first time, both add two taps to pick the printer. "Print" stands for however the app reaches its Print option, which is the same either way.

No file is left behind in your Downloads folder either: the PDF lives in the app's private cache and is deleted automatically.

## When to use it

Print to Share is for content you can see on your phone but can't share as a file. On Android that usually means one of three things.

**Web pages in a mobile browser.** Sharing from Chrome, Firefox or any other browser sends the link, not the page. Whoever opens that link, whether a person or an AI app, loads the page again from scratch. They get nothing if the page is behind a sign-in, a different version if it has changed, and an error if it has been taken down. Printing to **Share…** captures what's on your screen as a PDF, so the content itself is what gets sent.

**Email.** Mail apps such as Gmail let you forward a message or print it, but not share it to another app. Print to Share turns the message into a PDF that you can send to Claude, a notes app or Drive, without forwarding the email to anyone.

**Web apps behind an account.** Progressive web apps and similar services, such as [Plan to Eat](https://www.plantoeat.com), often have a Print button, but their Share produces a URL that only opens for someone signed in to the same account. Printing gives you the recipe, list or record itself.

### When you don't need it

If the content is already a PDF, or the app can export one, share or export that file directly. Bank statements, Google Docs and files in Drive are examples. Printing them again only adds steps.

## Privacy

- No internet permission. The only permission is notifications.
- PDFs are kept in the app's private cache and deleted when you swipe the notification away, or automatically after the time you choose: 1 hour, 24 hours (default) or 7 days. **Clear all** in the app deletes them at once.
- The app doesn't ask to start when the phone boots. If you restart your phone, any PDFs still in the cache are deleted the next time you print or open the app, rather than on schedule. Uninstalling the app deletes them too.
- No analytics, ads or tracking.

## Status

Milestone M1 is complete: the Share… printer, PDF to cache, notification, and share sheet, tested on Android 17. M2 is complete too: scheduled cleanup so files don't outlive the retention period, a retention setting, and Clear all. M3 has started: GitHub Actions now builds the app, runs lint and unit tests, and checks that the release APK asks for no permission other than notifications and ships no library outside an allowlist. Next: pinned direct-send printers. See the specification for the full plan, and `docs/TESTING.md` for running the tests.

## Build and run (Windows)

Install the tools:

```powershell
winget install --id Google.AndroidStudio -e
winget install --id Git.Git -e
```

1. Open Android Studio once and finish the setup wizard. It installs the Android SDK.
2. Clone the repo and open the folder in Android Studio (**File → Open**). Let Gradle sync.
3. On your phone, enable **Developer options**, then **USB debugging** or **Wireless debugging**, and connect it.
4. Click **Run**, or from a terminal in the repo:

   ```powershell
   .\gradlew.bat installDebug
   ```

   The command line needs `ANDROID_HOME` set to the SDK path (usually `%LOCALAPPDATA%\Android\Sdk`) or a `local.properties` file with `sdk.dir=...`. Android Studio creates `local.properties` on first sync. Gradle downloads the JDK 21 it builds with on first run, so `JAVA_HOME` can point at any JDK 17 or newer, including the one bundled with Android Studio.

   To test a shrunk release build on your phone, run `.\gradlew.bat installRelease -PdebugSignRelease`. That signs it with your local debug key, so use it only for testing.

5. Open the app, tap **Open print settings**, and turn on **Print to Share**. Allow notifications.
6. In Chrome, print a page, choose **Share…** as the printer, tap the download/print button, then tap the notification.

## Licence

GPL-3.0. See [LICENSE](LICENSE).
