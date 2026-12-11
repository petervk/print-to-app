---
name: fdroid-resubmit
description: Prepare or review the F-Droid (fdroiddata) merge request for Print to App, including the planned resubmission around March 2027 and per-release recipe entries. Use for anything about F-Droid, fdroiddata, or the recipe yml.
---

# F-Droid submission

Source of truth: `docs/fdroid/RESUBMIT.md` (history, checklist), `docs/fdroid/MERGE-REQUEST.md` (description draft), `docs/fdroid/com.spaceklippe.printtoapp.yml` (recipe). Read them first; if they differ from this file, they win.

## Facts

- MR !61266 closed Dec 9, 2026 by linsui: template not followed, and the inclusion policy wants 3 months of public development. Earliest resubmission is early March 2027; confirm the date the repo went public first.
- Peter's fork: `gitlab.com/peter.vk/fdroiddata`. Open the MR only after v1.0.0 is released, and only with Peter's go-ahead. Contact for listings: hello@spaceklippe.com.
- Recipe needs `AuthorName`, `commit` as a full hash, auto-update (or a stated reason: our versionCode is derived from the tag, which blocks `UpdateCheckMode: Tags`), LF endings with trailing newline, no comments (`fdroid rewritemeta` strips them), and the prebuild removing `gradle/gradle-daemon-jvm.properties` and the foojay line.
- MR description uses fdroiddata's template headings (Abstract, checklist ticked honestly). Title `New app: Print to App`; one app per MR.

## Steps

1. Run `reproducible.yml` if the toolchain changed since the last run.
2. Update the recipe for the current release tag/hash; copy it to the fdroiddata fork branch.
3. Fill the template, mention active development and any real users (an exception to the 3-month rule).
4. Cloud sessions can't reach GitLab: give Peter the files and click path, or use Remote Control with his approval.
5. After acceptance, add a recipe entry by hand per release until auto-update works, and update the docs.
