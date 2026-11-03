#!/usr/bin/env bash
# release APK を release 鍵で署名し、Firebase App Distribution へ配信する。
# パスワードは apksigner のプロンプトで入れる。
set -euo pipefail
cd "$(dirname "$0")/.."

FIREBASE_APP_ID=1:988786342719:android:5c3d9a01c370096ae9b18a
KEYSTORE=${KEYSTORE:-$HOME/.android/workout-release.jks}
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
UNSIGNED=app-release/build/app-release-release.apk
SIGNED=app-release/build/app-release-signed.apk

[[ -n ${TESTER_EMAIL:-} ]] || { echo "TESTER_EMAIL に App Tester で受け取る Google アカウントを入れる" >&2; exit 1; }
[[ -n ${JAVA_HOME:-} ]] || { echo "JAVA_HOME が未設定。apksigner に JDK が要る" >&2; exit 1; }
[[ -f $KEYSTORE ]] || { echo "キーストアがない: $KEYSTORE" >&2; exit 1; }

LIGHTBUILD=$(command -v lightbuild || true)
if [[ -z $LIGHTBUILD ]]; then
  version=$(sed -n 's/^  version: "\(.*\)"$/\1/p' project.lightbuild.yaml)
  LIGHTBUILD=$SDK/build/lightbuild/$version/cli/lightbuild
fi
APKSIGNER=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/apksigner

"$LIGHTBUILD" --plain build app-release:app-release-release.apk
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias workout --out "$SIGNED" "$UNSIGNED"
"$APKSIGNER" verify --print-certs "$SIGNED" | grep 'SHA-1 digest'

firebase appdistribution:distribute "$SIGNED" \
  --app "$FIREBASE_APP_ID" --testers "$TESTER_EMAIL" \
  --release-notes "$(git log -1 --format='%h %s')"
