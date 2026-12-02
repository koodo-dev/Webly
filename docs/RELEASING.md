# Release Webly

## Signing key and GitHub Actions secrets

Generate the release key once. Keep a recoverable private copy of the key and its password for future updates. Android requires updates to use the same signing certificate.

```sh
umask 077
key_dir="$HOME/.webly-signing"
mkdir -p "$key_dir"
keytool -genkeypair -storetype PKCS12 -keystore "$key_dir/webly-release.p12" \
  -alias webly-release -keyalg RSA -keysize 3072 -validity 10000 \
  -dname 'CN=Webly, O=Koodo'
```

In the target repository, open **Settings > Secrets and variables > Actions > New repository secret**. Add these four repository secrets.

| Secret | Value |
| --- | --- |
| `WEBLY_KEYSTORE_BASE64` | The complete keystore encoded as a single line of base64. |
| `WEBLY_KEYSTORE_PASSWORD` | The keystore password. |
| `WEBLY_KEY_ALIAS` | The key alias, such as `webly-release`. |
| `WEBLY_KEY_PASSWORD` | The key password. For the PKCS12 example, use the keystore password. |

If `gh` is authenticated to a GitHub identity with repository secrets access, use these commands from the repository. The first command works on Linux and macOS and sends base64 directly to GitHub with no intermediate file.

```sh
base64 < "$key_dir/webly-release.p12" | tr -d '\r\n' | gh secret set WEBLY_KEYSTORE_BASE64
gh secret set WEBLY_KEYSTORE_PASSWORD
printf '%s' webly-release | gh secret set WEBLY_KEY_ALIAS
gh secret set WEBLY_KEY_PASSWORD
```

For the web form, run `base64 < "$key_dir/webly-release.p12" | tr -d '\r\n'` in a private local terminal and paste the result into the secret field. Base64 is an encoding and should be treated as private key material.

## Publish the repository and first release

If needed, create an empty public `webly` repository in the intended GitHub account. In an existing private destination, use **Settings > General > Danger Zone > Change repository visibility** to make it public. Use this description and the listed topics in **About**.

- Description: Build standalone Android apps from websites, directly on your device.
- Topics: `android`, `apk`, `web-to-app`, `kotlin`, `jetpack-compose`, `webview`.

Use `git remote -v` to confirm that `origin` points at the new repository. If it has no remote, add it. Push `main` if it has not already been published.

```sh
git remote add origin https://github.com/koodo-dev/Webly.git
git push -u origin main
```

Set `appVersion` in `gradle.properties` to the version being released. Commit the corresponding notes to `docs/releases/vX.Y.Z.md`. After the source and the four secrets are in place, create and push the first tag if it is absent.

```sh
git tag -a v1.0.0 -m 'Webly v1.0.0'
git push origin v1.0.0
```

The workflow checks the tag, signs and verifies the APK, runs Android tests, and attaches the APK and its checksum to GitHub Releases. If a tag already exists and its build failed because the secrets were missing, add the secrets and rerun the workflow for that tag. For a manual release using the same key, sign with the keystore locally, verify with Android SDK `apksigner`, and attach both files to the release for the existing tag.
