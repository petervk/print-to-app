# App text review (historical)

**This file is a record of the Dec 2026 text review, not the current text.** The "Now" column shows the strings from before the review, and the "Decisions needed" list was settled when it was applied. The current strings are in `app/src/main/res/values/strings.xml`, which is the source of truth. Some code names intentionally differ from the UI words: the code says *pinned* printers and `clearAll`, the UI says *quick printers* and **Delete all**.

Status: applied in `strings.xml` on Dec 1, 2026. The "Now" column shows the old text. `intro_body` and `about_privacy_body` were revised on Dec 5, 2026 to say deletion can be late (#46). The Settings screen, Share all and the Delete all dialog were added on Dec 7, 2026 (#84, #81, #40); `intro_body` now says "in Settings" instead of "below".

Every piece of text a person sees in the app, from `app/src/main/res/values/strings.xml` (the layouts and code have no text of their own). Target: grade 5 reading level or lower. Grades are rough Flesch-Kincaid estimates for strings of 10 words or more. `%1$s` and `%2$d` are filled in by the app.

## Decisions needed

- **Printer name:** change from "Share…" to "Print to App". The spec, `docs/TESTING.md`, the emulator test and `DiscoverySessionTest` all use "Share…" and need the same change.
- **"Pinned" printers:** rename to "quick printers" in the app. The spec and code can keep "pinned" internally, or change too.
- **Pinned printer default name:** consider "Print to <app>" (for example "Print to Claude") so the name matches the main printer.
- **Licence vs license:** the app uses the Canadian noun "licence". The Apache name is "Apache License" (proper name). Keep as is.

## All text

| Key | Now | Proposed | Why |
|---|---|---|---|
| `app_name` | Print to App | (no change) | Already clear. |
| `printer_share` | Share… | Print to App | Same name as the app, so people see one name everywhere. |
| `printer_share_description` | Send the printed PDF to any app | Send the PDF to any app | Shorter. |
| `printer_pinned_description` | Send straight to %1$s | (no change) | Already clear. |
| `printer_unavailable_description` | %1$s is not installed | %1$s is not on this phone | "Installed" is a tech word. |
| `printer_refuses_pdf_description` | (new, #57) | %1$s no longer takes PDFs | The app is still there, so don't say it's missing. |
| `channel_prints` | Printed documents | Print jobs | Shown in Android's notification settings. |
| `channel_prints_description` | Shown when a print job is ready to share | Tells you when a PDF is ready to share | Plain verb, says what it does. |
| `notification_ready` | %1$s ready | %1$s is ready | Full sentence. %1$s is the page or document title. |
| `notification_tap_to_share` | Tap to share the PDF | (no change) | Already clear. |
| `notification_tap_to_send` | Tap to send the PDF to %1$s | (no change) | Already clear. |
| `action_share` | Share | (no change) | Already clear. |
| `action_send_to` | Send to %1$s | (no change) | Already clear. |
| `action_open` | Open | (no change) | Already clear. |
| `share_chooser_title` | Share %1$s | (no change) | Already clear. |
| `error_file_missing` | That PDF has expired. Print it again. | That PDF was deleted. Print it again. | "Expired" sounds like a date. "Deleted" is what happened. |
| `error_no_viewer` | No app installed can open PDFs. | You have no app that can open PDFs. | Says who has the problem, in plain words. |
| `error_print_failed` | Could not save the print job | The PDF could not be saved. Try again. | Adds what to do next. |
| `intro_title` | Turn Print into Share | Print to any app | Names the benefit. "Turn Print into Share" used a name we no longer use. |
| `intro_body` | Print to App adds a virtual printer called “Share…”. Print from any app, pick it, and tap the notification to send the PDF to Claude, email, Drive or anything else that accepts PDFs.\n\nNothing leaves your phone except through the app you choose. The app has no internet permission, and PDFs are deleted automatically after the time you choose below. | Print to App adds a new printer to your phone. When you print from any app, pick Print to App. Then tap the notification to send the PDF to Claude, email, Drive or another app.\n\nYour PDF goes only where you send it. This app cannot use the internet. It deletes old PDFs after the time you pick below, but this can be late. | Shorter sentences, same facts. Printer name matches the app. (6.4→2.9) |
| `step_enable` | 1. Turn on the print service | 1. Turn on Print to App in your print settings | Says what to turn on, not "the print service". |
| `button_print_settings` | Open print settings | (no change) | Already clear. |
| `print_service_on` | (new) | Print to App is on. | Shows only when sure it is on (#83). |
| `button_print_settings_small` | (new) | Print settings | Smaller link shown with "is on". |
| `step_notifications` | 2. Allow notifications | (no change) | Already clear. |
| `button_notifications` | Allow notifications | (no change) | Already clear. |
| `notifications_on` | Notifications are on. | (no change) | Already clear. |
| `step_try` | 3. Try it: print a web page from Chrome and choose “Share…” as the printer. | 3. Try it. Open a web page in Chrome. Tap the menu (three dots), then Share, then Print. Pick Print to App. | Gives the real steps. Old text used a quote mark and a colon. (-0.2→-1.0) |
| `section_pinned` | Pinned printers | Quick printers | "Pinned" is jargon. Needs a decision: spec and code still say pinned. |
| `pinned_body` | A pinned printer sends the PDF straight to one app, so you skip the share sheet. You still tap the notification after printing. | A quick printer sends the PDF to one app. You skip the app list. You still tap the notification after you print. | Short sentences. (4.8→2.3) |
| `pinned_none` | No pinned printers yet. | No quick printers yet. | Follows the new section name. |
| `pinned_app_missing` | %1$s is not installed. Install it again or delete this printer. | %1$s is not on this phone. Install it again, or delete this printer. | "Installed" is a tech word. (4.8→2.4) |
| `pinned_app_refuses_pdf` | (new, #57) | %1$s no longer takes PDFs. Delete this printer. | The app is still there, so don't say it's missing. |
| `pinned_sends_to` | Sends to %1$s | Sends to %1$s | (no change) |
| `button_add_printer` | Add printer | Add quick printer | Follows the new section name. |
| `button_rename` | Rename | (no change) | Already clear. |
| `button_delete` | Delete | (no change) | Already clear. |
| `button_save` | Save | (no change) | Already clear. |
| `title_add_printer` | Add a printer | Add a quick printer | Follows the new section name. |
| `title_name_printer` | Printer name | (no change) | Already clear. |
| `title_rename_printer` | Rename printer | Rename quick printer | Follows the new section name. |
| `title_delete_printer` | Delete %1$s? | Delete %1$s? | (no change) |
| `loading_targets` | (new, #63) | Looking for apps… | Shown while the list loads. |
| `no_targets` | No installed app accepts PDFs from Share. | No app on this phone can take PDFs. | "Targets" and "accepts" are jargon. |
| `printer_added` | Added %1$s | (no change) | Already clear. |
| `section_retention` | Keep PDFs for | (no change) | Already clear. |
| `retention_1h` | 1 hour | (no change) | Already clear. |
| `retention_24h` | 24 hours | (no change) | Already clear. |
| `retention_7d` | 7 days | (no change) | Already clear. |
| `section_storage` | Stored PDFs | Saved PDFs | "Saved" is more familiar than "stored". |
| `cache_empty` | No PDFs stored. | No PDFs saved. | Matches the heading. |
| `cache_summary[one]` | %1$d PDF, %2$s | (no change) | Already clear. |
| `cache_summary[other]` | %1$d PDFs, %2$s | (no change) | Already clear. |
| `button_clear_all` | Clear all | Delete all | "Clear" is vague. Delete says what happens. |
| `button_about` | About | (no change) | Already clear. |
| `title_about` | About Print to App | (no change) | Already clear. |
| `about_version` | Version %1$s (%2$d) | (no change) | Already clear. |
| `about_build` | Build %1$s | (no change) | Already clear. |
| `section_source` | Source code | (no change) | Already clear. |
| `about_source_body` | Print to App is open source. Report problems or suggest changes on the issue tracker. | Print to App is open source. Anyone can read the code. Report a problem or share an idea on GitHub. | Keeps the term "open source" and explains it in plain words. (3.9→2.4) |
| `button_repo` | Source repository | See the code | Plain verb. |
| `button_issues` | Issue tracker | Report a problem | Says what the button is for. |
| `section_licence` | Licence | (no change) | Already clear. |
| `about_copyright` | © 2026 Peter Vander Klippe | (no change) | Already clear. |
| `about_licence_body` | Print to App is free software, released under the GNU General Public License, version 3 only. You may use, study, share and change it under that licence. It comes with no warranty. | Print to App is free software. It uses the GNU General Public License, version 3 only. You can use it, study it, share it and change it. It comes with no warranty. | Shorter. Legal terms kept exact. (6.3→3.8) |
| `button_gpl` | Read the GPL-3.0 | Read the GPL-3.0 licence | (no change in meaning) |
| `section_notices` | Open-source notices | (no change) | Already clear. |
| `about_notices_body` | This app includes code from the AndroidX Core library and its supporting AndroidX libraries (© The Android Open Source Project), and from the Kotlin standard library and kotlinx.coroutines (© JetBrains s.r.o. and contributors). All are licensed under the Apache License, version 2.0. | Print to App uses free code from other people: the AndroidX libraries (© The Android Open Source Project) and the Kotlin libraries (© JetBrains s.r.o. and contributors). They use the Apache License, version 2.0. | Legal notice: credits stay exact. Grade is higher because of names. (10.4→7.3) |
| `button_apache` | Read the Apache 2.0 licence | (no change) | Already clear. |
| `section_privacy` | Privacy | (no change) | Already clear. |
| `about_privacy_body` | This app has no internet permission, so it cannot send anything anywhere itself. It has no analytics, ads or crash reporting. Printed PDFs stay in the app’s private storage and are deleted when you dismiss the notification or the retention time passes. Notifications are the only permission it asks for. | This app cannot use the internet. It cannot send anything by itself. It has no ads, no tracking and no crash reports. PDFs stay in the app's private storage. They are deleted when you swipe away the notification. They are also deleted after the time you chose, but this can be late. If your phone restarts, they stay until you print or open this app. The only permission it asks for is notifications. | Shorter sentences. "Dismiss" became "swipe away". (9.3→5.2) |
| `error_no_browser` | No app installed can open this link. | You have no app that can open this link. | Matches the PDF message. |
| `error_open_failed` | (new) | That did not work. The PDF is still saved. | Says nothing was lost. |
| `error_notifications_off` | (new) | Turn on notifications for Print to App, then print again. | Says what to do. |
| `notifications_off` | (new) | Notifications are off. You cannot print until you turn them on. | Warns before a print fails. |
| `intro_body` (Dec 7) | …after the time you pick below… | …after the time you pick in Settings… | Retention moved to the Settings screen (#84). |
| `retention_choices` | (new) | 1 hour / 24 hours / 7 days | The drop-down's choices reuse `retention_1h`, `retention_24h`, `retention_7d` (#82). |
| `retention_body` | (new) | After this time, the app deletes the PDF. This can be late. | Says what the setting does, and that deletion isn't exact. (grade 2) |
| `button_share_all` | (new) | Share all | Also the share sheet's title. |
| `title_delete_all[one]` | (new) | Delete %1$d PDF? | Same form as "Delete %1$s?" for printers. |
| `title_delete_all[other]` | (new) | Delete %1$d PDFs? | |
| `delete_all_body[one]` | (Dec 9) | That is %1$s. Its notification goes away too. You cannot undo this. | Now a plural so one PDF reads right (#150). %1$s is the total size, e.g. "1.2 MB". (grade 2) |
| `delete_all_body[other]` | (new) | That is %1$s. Their notifications go away too. You cannot undo this. | |
| `button_settings` | (new) | Settings | Opens the Settings screen. |
| `title_settings` | (new) | Settings | |
| `section_notifications` | (new) | Notifications | Heading on the Settings screen. |
