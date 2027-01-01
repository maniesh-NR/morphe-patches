#!/bin/bash
# Usage: upload an unpatched YouTube APK into sandbox/, then run: bash sandbox/test.sh [video id]
cd "$(dirname "$0")"
export ANDROID_HOME=$HOME/android
export PATH=$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/35.0.0:$PATH
VIDEO=${1:-aqz-KE-bpKQ}
APK=$(ls *.apk 2>/dev/null | grep -vE '^(microg|patched)\.apk$' | head -1)
[ -n "$APK" ] || { echo "Upload a YouTube APK into sandbox/ first"; exit 1; }
mkdir -p results
exec > >(tee results/test.txt) 2>&1
publish() { git add results; git commit -qm "test: codespace results"; git push -q; }
trap 'publish; adb emu kill >/dev/null 2>&1' EXIT
set -e

java -jar cli.jar patch -p patches.mpp --validate -e 'Return YouTube Username' --unsigned -o patched.apk "$APK" > patch.log 2>&1 || { tail -30 patch.log; exit 1; }
[ -f test.jks ] || keytool -genkeypair -keystore test.jks -keyalg RSA -alias test -storepass android -dname CN=Test
apksigner sign --ks test.jks --ks-pass pass:android patched.apk
PKG=$(aapt dump badging patched.apk | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
echo "patched $APK as $PKG"

sudo chmod 666 /dev/kvm
emulator -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 > emulator.log 2>&1 &
timeout 400 bash -c 'until adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; do sleep 5; done'
adb root; adb wait-for-device
adb install -r microg.apk
adb install -r patched.apk
adb shell wm size 1080x2400; adb shell wm density 420

shot() { adb exec-out screencap -p > "results/$1.png"; echo "screenshot $1"; }
open_video() { adb shell am start -a android.intent.action.VIEW -d "https://youtu.be/$VIDEO" -p $PKG >/dev/null; sleep 25; }
# Writes the Morphe settings of the patched app. $1 = true or false.
set_option() {
  adb shell am force-stop $PKG
  cat > prefs.xml <<X
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="morphe_return_youtube_username" value="$1" />
    <string name="morphe_return_youtube_username_display_format">CHANNEL_NAME_AND_HANDLE</string>
</map>
X
  DIR=/data/data/$PKG/shared_prefs
  OWNER=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
  adb shell mkdir -p $DIR
  adb push prefs.xml $DIR/morphe_prefs.xml >/dev/null
  adb shell chown -R $OWNER:$OWNER $DIR
  adb shell restorecon -R $DIR
}
fullscreen() {
  adb shell settings put system accelerometer_rotation 0
  adb shell settings put system user_rotation 1
  sleep 8
  adb shell input tap 1200 540; sleep 1
}

open_video; shot first-launch
for state in true false; do
  set_option $state
  adb shell settings put system user_rotation 0
  open_video; shot "$state-watch-page"
  fullscreen; shot "$state-fullscreen-landscape"
done
echo "done. Check the screenshots for dialogs or playback errors."
