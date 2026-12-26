# Release Signing Runbook (GitHub Actions)

By default, `.github/workflows/release.yml` falls back to a generated debug keystore when no signing secrets
are configured. To publish signature-consistent production releases that upgrade smoothly across devices,
create a dedicated release keystore once and upload it to GitHub Actions secrets.

## 1. Generate a release keystore (run locally, never commit!)
```sh
keytool -genkeypair -v \
  -keystore ~/bbdroid-release.jks \
  -alias bbdroid \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=BBDroid Release"
```

Store `~/bbdroid-release.jks` and its passwords securely offline (losing it prevents in-place upgrades).

## 2. Base64-encode the keystore
```sh
base64 -w 0 ~/bbdroid-release.jks > /tmp/bbdroid-release.jks.b64
```

## 3. Add GitHub repository secrets
Go to **GitHub → Repository → Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret name | Value |
|---|---|
| `BBDROID_KEYSTORE_BASE64` | Contents of `/tmp/bbdroid-release.jks.b64` |
| `BBDROID_KEY_ALIAS` | `bbdroid` (or your chosen alias) |
| `BBDROID_KEYSTORE_PASS` | Your keystore password |
| `BBDROID_KEY_PASS` | Your key password (optional if identical to keystore password) |

Delete the temporary base64 file afterwards:
```sh
rm -f /tmp/bbdroid-release.jks.b64
```

## 4. Local builds with the same key
Export the environment variables before running `./scripts/build-apk.sh` or `./scripts/privapp/build-module.sh`:
```sh
export BBDROID_KEYSTORE=~/bbdroid-release.jks
export BBDROID_KEY_ALIAS=bbdroid
export BBDROID_KEYSTORE_PASS='...'
export BBDROID_KEY_PASS='...'
```

> **Note:** Switching from the debug keystore (used in `v0.10.1`–`v0.10.4`) to a new release keystore requires
> users to uninstall the debug-signed APK once before installing the new release-signed APK.
