#!/usr/bin/env bash
# Runs inside the emulator (reactivecircus/android-emulator-runner).
set -u
PKG=com.koodo.webly
OUT=artifacts
mkdir -p "$OUT/screenshots"

adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put secure show_ime_with_hard_keyboard 0 || true
# Let the freshly booted emulator settle (avoids "System UI isn't responding").
sleep 30
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell input keyevent 82 || true

# 1) Smoke test of the real (minified, signed) release APK: it must start without crashing.
if compgen -G 'apks/release/*.apk' >/dev/null; then
  adb install -r apks/release/*.apk || exit 1
  adb shell am start -W -a android.intent.action.MAIN -n "$PKG/.LauncherClassic" || exit 1
  sleep 4
  if ! adb shell pidof "$PKG" > /dev/null; then
    echo "::error::Release APK crashed on start"
    adb logcat -d > "$OUT/logcat-release.txt"
    exit 1
  fi
  adb exec-out screencap -p > "$OUT/screenshots/00_release_build_start.png"
  adb uninstall "$PKG" || exit 1
fi

# 2) Instrumented UI tests: Webly manager, then the generated-app template.
run_tests() { # $1 app pkg, $2 test pkg, $3 output name
  adb logcat -c
  adb shell am instrument -w "$2/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrumentation-$3.txt"
  adb logcat -d > "$OUT/logcat-$3.txt"
  if ! adb pull "/sdcard/Android/data/$1/files/screenshots/." "$OUT/screenshots/"; then
    adb exec-out run-as "$1" tar -cf - -C files/screenshots . | tar -xf - -C "$OUT/screenshots" || true
  fi
  grep -q "^OK (" "$OUT/instrumentation-$3.txt"
}

adb install -r -g apks/debug/*.apk || exit 1
adb install -r -g apks/androidTest/*.apk || exit 1
run_tests $PKG $PKG.test manager; MANAGER=$?

adb install -r -g apks/siteapp/*.apk || exit 1
adb install -r -g apks/siteappTest/*.apk || exit 1
run_tests com.koodo.weblytemplate com.koodo.weblytemplate.test siteapp; SITEAPP=$?

ls -la "$OUT/screenshots"
if [ $MANAGER -ne 0 ] || [ $SITEAPP -ne 0 ]; then
  echo "::error::Instrumented tests failed (manager=$MANAGER siteapp=$SITEAPP)"
  exit 1
fi
echo "Instrumented tests passed"
