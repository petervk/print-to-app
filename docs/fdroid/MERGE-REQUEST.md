# fdroiddata merge request draft

**Status: declined Dec 9, 2026. Do not reuse this text as is; follow `RESUBMIT.md`.** Open this from `gitlab.com/peter.vk/fdroiddata` only after v1.0.0 is released (tag pushed, signed APK on GitHub Releases). Copy `com.spaceklippe.printtoapp.yml` to `metadata/com.spaceklippe.printtoapp.yml` on a branch.

**Title:** New app: Print to App (com.spaceklippe.printtoapp)

**Description:**

```
Print to App adds a print service to Android. Printing from any app saves the
document as a PDF and opens the share sheet, so the PDF can go to a printer
app, e-mail or a file manager. It has no network access (the only permission
is POST_NOTIFICATIONS) and no analytics, ads or crash reporting. Saved PDFs
are kept in app-private storage and deleted on dismiss or after a retention
period.

- Source: https://github.com/spaceklippe/print-to-app (GPL-3.0-only)
- Store text, icon and screenshots: fastlane/metadata/android/en-US/ in the repo
- Reproducible build: the recipe uses Binaries and AllowedAPKSigningKeys, so
  F-Droid publishes our signed APK once its own build matches. Signing
  certificate SHA-256: 2fc75ae7ba10f933e39482a9f0ea32205f4a2d6329ae8438765dc728e8b7dea0
- versionCode comes from the git tag (major*1000000 + minor*1000 + patch), which
  F-Droid's scanner can't read from Gradle, so UpdateCheckMode is None and I will
  add a Builds entry per release.
- The Gradle daemon JDK is pinned to JetBrains 21 via foojay; the recipe installs
  OpenJDK 21 and, in prebuild, removes gradle/gradle-daemon-jvm.properties and
  the foojay plugin line in settings.gradle.kts (F-Droid's scanner rejects
  foojay), so nothing is downloaded during the build.
- The default build has a "Support this app" link to GitHub Sponsors (donation
  links are allowed for F-Droid).

Checks: `fdroid lint` is clean and `fdroid rewritemeta` changes nothing
(fdroidserver 2.4.6, with fdroiddata's config/categories.yml).

- [x] The app complies with the inclusion criteria
- [x] The upstream app source code repo contains the app metadata
- [x] Tested with `fdroid build`: the F-Droid CI build passes (pipeline 3171400064)
```
