# IzzyOnDroid AppRequest (draft)

Peter files this as a new issue at https://codeberg.org/IzzyOnDroid/repodata/issues (check the current template there first). Not submitted yet.

## Readiness check (Dec 9, 2026, v1.0.0)

- Release APK `print-to-app-1.0.0.apk` is 113 KB, far under the ~30 MB limit.
- Its v2 signing certificate has SHA-256 `2fc75ae7ba10f933e39482a9f0ea32205f4a2d6329ae8438765dc728e8b7dea0`, the release key (see project notes). CI also runs `scripts/check-apk-permissions.sh` (only POST_NOTIFICATIONS).
- Fastlane metadata is in `fastlane/metadata/android/en-US/`: title, short and full description, icon, four phone screenshots, `changelogs/1000000.txt`.
- Source is public under GPL-3.0, with no tracking, ads or non-free dependencies (only `androidx.core`).
- Open question: the F-Droid maintainers asked for 3 months of public history. IzzyOnDroid has no such rule, but ask in the request whether they want the same.

## Draft text

**Title:** Request: Print to App (com.spaceklippe.printtoapp)

**App:** Print to App
**Package:** com.spaceklippe.printtoapp
**Source:** https://github.com/spaceklippe/print-to-app
**Licence:** GPL-3.0-only
**Website:** https://printtoapp.spaceklippe.com
**Release:** https://github.com/spaceklippe/print-to-app/releases/tag/v1.0.0 (signed APK attached)
**Contact:** hello@spaceklippe.com

**Description:** Some apps let you Print your documents but give you no Share or Export button. Print to App catches the print job and hands you the PDF, so you can send your own statements, receipts, tickets and records to any app.

**Anti-features / privacy:** None known. It has no INTERNET permission, so it cannot phone home. The only permission is POST_NOTIFICATIONS. No analytics, crash reporting or ads. Fastlane metadata is in the repo. The APK is signed with the release key and is also built reproducibly (`reproducible.yml`).

**Notes:** An F-Droid request was closed for lack of public history (MR 61266); resubmission is planned for about March 2027. New releases are tagged `vX.Y.Z` with the APK attached to the GitHub release.
