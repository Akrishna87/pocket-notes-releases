#!/usr/bin/env bash
# Installs the new APK over the published one on an emulator, and checks that both start.
# Usage: upgrade-test.sh <published.apk> <new.apk>
set -euo pipefail

app=app.pocketnotes
image="system-images;android-35;default;x86_64"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
# Without it, the tools that make the device and that start it may look in different folders.
export ANDROID_AVD_HOME="$HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
sudo chmod 666 /dev/kvm
yes | sdkmanager "platform-tools" "emulator" "$image" >/dev/null || true
echo no | avdmanager create avd -n test -k "$image" --force >/dev/null
emulator -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >emulator.log 2>&1 &
trap 'code=$?; [ $code = 0 ] || tail -40 emulator.log; adb emu kill >/dev/null 2>&1 || true; exit $code' EXIT
timeout 300 adb wait-for-device
timeout 300 bash -c 'until [ "$(adb shell getprop sys.boot_completed | tr -d "\r")" = 1 ]; do sleep 3; done'

starts() {
  adb logcat -c
  adb shell am start -W -n "$app/.MainActivity"
  sleep 10
  local crashes
  crashes=$(adb logcat -d -s AndroidRuntime:E)
  if ! adb shell pidof "$app" >/dev/null || [[ $crashes == *"Process: $app"* ]]; then
    echo "$crashes"
    echo "::error::$1 does not start"
    exit 1
  fi
}
installed() { adb shell dumpsys package "$app" | tr -d '\r' | sed -n "s/.*$1=//p" | sort -u; }

adb install "$1"
starts "The published version"
first=$(installed firstInstallTime)
adb install -r "$2"
starts "The new version"
[ "$(installed firstInstallTime)" = "$first" ] || { echo "::error::The update replaced the app instead of updating it"; exit 1; }
echo "Updated to $(installed versionName) and it starts."
