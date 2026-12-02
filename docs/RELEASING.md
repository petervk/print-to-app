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

Where the secrets go is decided with the release workflow (#16, #58), which isn't written yet.
