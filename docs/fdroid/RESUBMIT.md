# Resubmitting to F-Droid (M10)

## What happened

fdroiddata MR !61266 (Dec 8, 2026) passed every CI job, including the reproducible build, but linsui closed it on Dec 9 for two reasons:

1. The MR template (`.gitlab/merge_request_templates/Default.md` in fdroiddata) was not followed.
2. Inclusion policy, Quality point 6: the app should have been actively developed in public for at least 3 months, unless it has proven users, the author already maintains apps on F-Droid, or it is event-only. https://f-droid.org/docs/Inclusion_Policy

The repo was created Nov 30, 2026, so the earliest sensible date is early March 2027. Check when it went public before counting.

## Before resubmitting

- Confirm the app is still actively developed (commits, releases, issues answered) and mention that in the MR.
- Update `com.spaceklippe.printtoapp.yml` for the then-current release. The reviewers' checklist also expects: an `AuthorName`, `commit` as the full hash (not the tag), and auto update enabled unless there is a stated reason. Our tag-derived versionCode blocks `UpdateCheckMode: Tags`; give that reason in the MR, or see whether a `versionCode` in Gradle that F-Droid can read is worth a change.
- Keep what the first CI run taught us: LF line endings and a trailing newline, and a prebuild that removes `gradle/gradle-daemon-jvm.properties` and the foojay line in `settings.gradle.kts`. The recipe file here has no comments because `fdroid rewritemeta` strips them.
- Use the template's headings in the MR description: an abstract (what the app does, why it exists, how it differs from other F-Droid apps, screenshots) and the checklist, ticked honestly.
- Title: `New app: Print to App`. One app per MR. Fork public, branch not protected.
- If real users exist by then (Play installs, GitHub release downloads, issues from strangers), say so; it is an exception to the 3-month rule.
