#!/bin/bash
# Installs the emulator and patch tools, then reports to sandbox/results/setup.txt.
cd "$(dirname "$0")"
exec > >(tee setup.log) 2>&1
export ANDROID_HOME=$HOME/android
(
  set -e
  sudo apt-get update -qq
  sudo apt-get install -y -qq libpulse0 libnss3 libxcursor1 libxi6 libxkbfile1 unzip jq >/dev/null
  mkdir -p $ANDROID_HOME/cmdline-tools
  curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -o /tmp/tools.zip
  unzip -qo /tmp/tools.zip -d $ANDROID_HOME/cmdline-tools
  rm -rf $ANDROID_HOME/cmdline-tools/latest
  mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest
  SM=$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager
  yes | $SM --licenses >/dev/null || true
  $SM emulator platform-tools 'build-tools;35.0.0' 'system-images;android-35;default;x86_64' >/dev/null
  echo no | $ANDROID_HOME/cmdline-tools/latest/bin/avdmanager create avd --force -n test -k 'system-images;android-35;default;x86_64'
  ID=$(gh api repos/$GITHUB_REPOSITORY/actions/runs/53143098635/artifacts --jq '.artifacts[0].id')
  gh api repos/$GITHUB_REPOSITORY/actions/artifacts/$ID/zip > patches.mpp
  URL=$(gh api repos/MorpheApp/morphe-desktop/releases/latest --jq '.assets[] | select(.name | endswith("-all.jar")) | .browser_download_url')
  curl -fsSL "$URL" -o cli.jar
  curl -fsSL https://github.com/MorpheApp/MicroG-RE/releases/download/7.6.2/microg-7.6.2.apk -o microg.apk
)
STATUS=$?
{
  echo "setup exit code: $STATUS"
  echo "kvm: $(ls -l /dev/kvm 2>&1)"
  ls -l patches.mpp cli.jar microg.apk 2>&1
  tail -15 setup.log
} > results/setup.txt
git add results/setup.txt
git commit -qm "test: codespace setup result"
git push -q
