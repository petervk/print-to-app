# Print to App

Some apps let you Print your documents but give you no Share or Export button. Print to App catches the print job and hands you the PDF. Statements, receipts, tickets, records: your own documents, as a file you can send anywhere.

**GPL-3.0, Android 8.0+, no internet permission (it can't phone home). The only permission is notifications.** Your PDFs never leave your phone unless you share them, and old ones are deleted automatically.

<p align="center">
<img src="docs/demo.gif" alt="Printing a web page from Chrome: pick Print to App, tap Print, then Share in the notification to open the share sheet" width="30%">
</p>

<p>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="The Android print screen with Print to App picked as the printer" width="23%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="The print dialog printer list with Print to App at the top" width="23%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="A notification saying the PDF is ready, with Share and Open buttons" width="23%">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="The Print to App setup screen with quick printers and Saved PDFs" width="23%">
</p>

## How it works

Print from any app, pick the **Print to App** printer, tap the notification, and the PDF opens in the Android share sheet. Send it to Claude, email, Drive, or any app that accepts PDFs.

That's 4 taps instead of the 8 it takes to print to PDF, save it, find it in Files and share it from there. Nothing is left in your Downloads folder either.

## When to use it

Print to App is for content you can see on your phone but can't share as a file. On Android that usually means one of three things.

**Web pages in a mobile browser.** Sharing from Chrome, Firefox or any other browser sends the link, not the page. Whoever opens that link, whether a person or an AI app, loads the page again from scratch. They get nothing if the page is behind a sign-in, a different version if it has changed, and an error if it has been taken down. Printing to **Print to App** captures what's on your screen as a PDF, so the content itself is what gets sent.

**Email.** Mail apps such as Gmail let you forward a message or print it, but not share it to another app. Print to App turns the message into a PDF that you can send to Claude, a notes app or Drive, without forwarding the email to anyone.

**Web apps behind an account.** Progressive web apps and similar services, such as [Plan to Eat](https://www.plantoeat.com), often have a Print button, but their Share produces a URL that only opens for someone signed in to the same account. Printing gives you the recipe, list or record itself.

### When you don't need it

If the content is already a PDF, or the app can export one, share or export that file directly. Bank statements, Google Docs and files in Drive are examples. Printing them again only adds steps.

## Install

Print to App is not on Google Play or F-Droid yet; Google Play is planned for v1.0.0 and F-Droid for around March 2027, once the app has three months of public history (see the [milestones](https://github.com/spaceklippe/print-to-app/milestones)). Until then there are two ways to install it.

**GitHub Releases.** Download the signed APK from [GitHub Releases](https://github.com/spaceklippe/print-to-app/releases) and open it. Android will ask you to allow installs from your browser or file manager the first time.

**Obtainium (updates for free).** [Obtainium](https://obtainium.imranr.dev/) installs apps straight from GitHub Releases and tells you when a new version is out. In Obtainium tap **Add App**, paste `https://github.com/spaceklippe/print-to-app`, and tap **Add**. Obtainium needs internet access; Print to App itself never does.

After either, enable the service under **Settings → Connected devices → Printing → Print to App**.

**About Android's "servers" warning.** When you turn on Print to App, or pick it the first time you print, Android may ask: *"Use Print to App? Your document may pass through one or more servers on its way to the printer."* Android shows this for every print app. Print to App can't change it or hide it. It doesn't apply here: Print to App can't use the internet, so your document stays on your phone. Tap **OK**.

**Play Protect note.** Because the APK doesn't come from the Play Store, Google Play Protect may say it doesn't recognise the developer or ask to scan the app. That's the standard prompt for any sideloaded app, not a finding about this one. Choose **More details → Install anyway** (wording varies by Android version), or let Play Protect scan it first. The source is public, so you can read it or build the APK yourself ([docs/BUILDING.md](docs/BUILDING.md)). Check the permissions at any time under **Settings → Apps → Print to App**; you'll see only notifications.

## Privacy

Website and full privacy policy: [printtoapp.spaceklippe.com](https://printtoapp.spaceklippe.com) ([policy](https://printtoapp.spaceklippe.com/privacy/)).

- No internet permission. The only permission is notifications. No analytics, crash reporting or ads.
- PDFs live in the app's private storage and are deleted when you swipe the notification away, or after the time you choose in Settings: 1 hour, 24 hours (default) or 7 days. Android can delay that cleanup, especially on an idle phone, but **Share** and **Open** won't hand over a PDF that is past its time. **Delete all** in the app deletes them at once, after asking.
- The app doesn't ask to start when the phone boots. After a restart, leftover PDFs are deleted the next time you print or open the app. Uninstalling deletes them too.
- The print job's title (which can include account names or email addresses) is shown only in the local notification and is never used in the file name.

## Status

Progress is tracked in the [milestones](https://github.com/spaceklippe/print-to-app/milestones). Design and decisions are in the [spec](docs/SPEC.md).

## Build it

See [docs/BUILDING.md](docs/BUILDING.md).

## Licence

GPL-3.0. See [LICENSE](LICENSE).
