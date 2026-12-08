# Releasing

## Create the release key (once)

Android only installs an update signed with the same key. If the key or its password is lost, users must uninstall before they can get a new version.

In PowerShell, using the `keytool` bundled with Android Studio:

```powershell
New-Item -ItemType Directory -Force "$HOME\keys"
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v `
  -keystore "$HOME\keys\print-to-app-release.jks" `
  -alias printtoapp -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password and your name. The key uses the same password as the keystore. Keep the file outside the repo.

Back up both the `.jks` file and the password somewhere off this computer, such as a password manager that holds attachments.

## Values the build needs

| Variable | Value |
| --- | --- |
| `RELEASE_KEYSTORE_FILE` | Path to the `.jks` file |
| `RELEASE_KEYSTORE_PASSWORD` | The password |
| `RELEASE_KEY_ALIAS` | `printtoapp` |
| `RELEASE_KEY_PASSWORD` | The same password |

For GitHub, the keystore is stored as base64 text. This copies it to the clipboard:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\keys\print-to-app-release.jks")) | Set-Clipboard
```

## Restore from backup

Do this once before the first release, to prove the backup works. Copy the `.jks` file from the backup (not the original) to a temporary folder, then run this with the password from the backup:

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -list -v -keystore "$env:TEMP\print-to-app-release.jks" -alias printtoapp
```

The SHA256 fingerprint must match the original's. Delete the temporary copy.

## GitHub setup (once)

1. **Settings → Environments → New environment**, named `release`.
2. Under **Deployment branches and tags**, choose selected, and add a **tag** rule `v*`.
3. Add these environment secrets: `RELEASE_KEYSTORE_BASE64` (the base64 text above), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`.

## Make a release

Open a **Publish a release** issue in the milestone first (New issue → Publish a release) and tick it off as you go.

1. Tag a commit on `main` and push the tag from your desktop. Cloud Claude sessions can't push tags (GitHub answers 403), so a session asks you to do this step, or does it through Remote Control on your computer:

   ```powershell
   git switch main
   git pull
   git tag v0.1.0
   git push origin v0.1.0
   ```

2. The **Release** workflow runs the CI checks, builds and signs the APK, and creates a **draft** release.
3. Download the APK from the draft and install it with `adb install print-to-app-0.1.0.apk`. A debug build on the phone must be uninstalled first (`adb uninstall com.spaceklippe.printtoapp`), which also removes its quick printers.
4. Run the device checklist in [TESTING.md](TESTING.md) on that APK. `run-as` steps don't work on a release build.
5. Only if it passes, edit the draft: replace the first line with the date, phone and Android version, then **Publish release**.

6. **For Google Play only:** build the bundle with the Play flag, `./gradlew bundleRelease -PplayBuild` (with the release signing variables set), and upload that, never the GitHub APK. Open About on a build from it and check there is no **Support this app** section. See "Play build and donation links" below. In the Play Console, set the privacy policy URL to `https://printtoapp.spaceklippe.com/privacy/`.

If it fails, delete the draft, fix the problem and release the next patch version. Don't move or reuse a tag.

## Play build and donation links

**Easy to forget: CI does not build or check the Play bundle, so a bundle built without `-PplayBuild` would carry the donation link and could breach Play policy.**

The Play bundle must be built with `-PplayBuild` (for example `./gradlew bundleRelease -PplayBuild`). That hides the **Support this app** section on the About screen, because Play's payments policy bars donation links. The signed GitHub APK, which F-Droid also uses, is built without the flag and shows it. Before uploading a bundle to Play, open About on a build from it and check that the section is missing.
