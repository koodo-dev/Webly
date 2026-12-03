<p align="center"><img src="docs/assets/webly.svg" width="260" alt="Webly"></p>

<p align="center">Turn a website into an installable Android app, directly on your phone.</p>

<p align="center"><strong><a href="https://github.com/koodo-dev/Webly/releases/latest">Download Webly for Android</a></strong> · <a href="README.ar.md">العربية</a></p>

Webly gives site owners and Android users a way to package a website as a standalone app with its own launcher icon and settings. Enter a domain, make it your own, and build an APK without a server.

## Features

- Build, save, install, and update standalone APKs on your device.
- Start from a preset or customize the icon, colors, allowed domains, navigation, WebView options, and site permissions.
- Use the generated app's sign-in tab to continue on a site with your browser's signed-in session.
- Organize sites with categories, search, sorting, and an activity log. Share or import site settings and check site availability.
- Protect Webly and individual sites with a PIN and optional biometrics.
- Back up and restore sites, icons, and the on-device key used to update generated apps. Keep exported backups private.
- Choose English or Arabic with right-to-left layouts and light, dark, or system appearance.

## Install on Android

1. Open the [latest release](https://github.com/koodo-dev/Webly/releases/latest) and download the `Webly-vX.Y.Z.apk` asset.
2. Open the downloaded APK on an Android 8.0 (API 26) or newer device.
3. If Android blocks it, open **Settings** from the prompt and enable **Allow from this source** for the browser or file manager that opened the APK.
4. Return to the installer and tap **Install**. You can turn that permission off afterwards.
5. When installing an app built in Webly, Android may ask for the same permission for Webly itself.

## Screenshots

<!-- screenshots -->
<table>
  <tr><th>Sites dashboard</th><th>Site setup</th></tr>
  <tr>
    <td><img src="docs/screenshots/dashboard.png" width="245" alt="Sites dashboard"></td>
    <td><img src="docs/screenshots/editor.png" width="245" alt="Site setup"></td>
  </tr>
</table>
<table>
  <tr><th>Arabic dashboard in dark mode</th><th>Icon options in Arabic</th></tr>
  <tr>
    <td><img src="docs/screenshots/dashboard-ar-dark.png" width="245" alt="Arabic dashboard in dark mode"></td>
    <td><img src="docs/screenshots/icon-options-ar.png" width="245" alt="Icon options in Arabic"></td>
  </tr>
</table>
<table>
  <tr><th>Appearance and language settings</th><th>Activity log</th></tr>
  <tr>
    <td><img src="docs/screenshots/settings.png" width="245" alt="Appearance and language settings"></td>
    <td><img src="docs/screenshots/activity.png" width="245" alt="Activity log"></td>
  </tr>
</table>
<table>
  <tr><th>Arabic settings at 130% text size</th><th>Arabic site editor at 130% text size</th></tr>
  <tr>
    <td><img src="docs/screenshots/settings-ar-large-text.png" width="245" alt="Arabic settings at 130% text size"></td>
    <td><img src="docs/screenshots/editor-ar-large-text.png" width="245" alt="Arabic site editor at 130% text size"></td>
  </tr>
</table>
<!-- end screenshots -->

## Build from source

Use JDK 17 and the Android SDK with `platforms;android-37.0`, `build-tools;37.0.0` and `platform-tools`.

```sh
./gradlew testDebugUnitTest :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Gradle builds the unsigned WebView template as part of the app build. See the [release guide](docs/RELEASING.md) for publishing signed builds.

## by Koodo

Webly is developed by Koodo and distributed under the [MIT License](LICENSE). Cairo and Tajawal are distributed under the SIL Open Font License ([Cairo](fonts/Cairo-OFL.txt), [Tajawal](fonts/Tajawal-OFL.txt)). [Material Icons](licenses/Material-Icons.txt) are distributed under Apache 2.0.
