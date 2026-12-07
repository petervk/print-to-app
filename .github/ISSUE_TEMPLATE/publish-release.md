---
name: Publish a release
about: Track a milestone's release from the signed draft to publishing. One per milestone that ships a release.
title: Publish vX.Y.Z
labels: testing, release
---

Tracks the last step of <milestone>: publishing vX.Y.Z. Stays open until the release is published.

<!-- Fill this in once the Release run has created the draft: link the run, the signing certificate, the version (versionName and versionCode) and the APK's permissions (POST_NOTIFICATIONS only). -->

**Done when**
- [ ] The device checklist in `docs/TESTING.md` passes on the signed APK from the draft, including the checks added in this milestone. Steps skipped because `run-as` doesn't work on release builds are listed here.
- [ ] Any failures are fixed and released as a new patch tag (don't reuse a tag).
- [ ] The draft's first line is replaced with the sign-off: date, device, Android version.
- [ ] The release is published.

Steps: `docs/RELEASING.md`, "Make a release".
