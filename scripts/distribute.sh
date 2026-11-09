#!/usr/bin/env bash
# release APK をビルドし、release 鍵で署名して Firebase App Distribution へ配信する。
# ローカルからも GitHub Actions（.github/workflows/distribute.yml）からも使う。
#
# 環境変数:
#   TESTER_EMAIL       必須。App Tester で受け取る Google アカウント
#   JAVA_HOME          必須。lightbuild と apksigner が使う JDK
#   VERSION_CODE       APK の versionCode。省略時は HEAD までのコミット数
#   KEYSTORE           キーストアのパス。省略時は ~/.android/workout-release.jks
#   KEYSTORE_PASSWORD  キーストアのパスワード。省略時は apksigner のプロンプトで入れる
#   KEY_PASSWORD       鍵のパスワード。省略時はキーストアのパスワードを使う
#                      （どちらも省略したら apksigner がプロンプトで聞く）
set -euo pipefail
cd "$(dirname "$0")/.."

FIREBASE_APP_ID=1:988786342719:android:5c3d9a01c370096ae9b18a
KEYSTORE=${KEYSTORE:-$HOME/.android/workout-release.jks}
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
MODULE_YAML=app-release/lightbuild.yaml
UNSIGNED=app-release/build/app-release-release.apk
SIGNED=app-release/build/app-release-signed.apk

[[ -n ${TESTER_EMAIL:-} ]] || { echo "TESTER_EMAIL に App Tester で受け取る Google アカウントを入れる" >&2; exit 1; }
[[ -n ${JAVA_HOME:-} ]] || { echo "JAVA_HOME が未設定。lightbuild と apksigner に JDK が要る" >&2; exit 1; }
[[ -f $KEYSTORE ]] || { echo "キーストアがない: $KEYSTORE" >&2; exit 1; }

# versionCode は配信のたびに増やす。Lightbuild は lightbuild.yaml の値を外から上書きできないので、
# ビルドの間だけ yaml を書き換え、終わったら元に戻す。
VERSION_CODE=${VERSION_CODE:-$(git rev-list --count HEAD)}
[[ $VERSION_CODE =~ ^[1-9][0-9]*$ ]] || { echo "VERSION_CODE は正の整数: $VERSION_CODE" >&2; exit 1; }
base_name=$(sed -n 's/^  versionName: "\(.*\)"$/\1/p' "$MODULE_YAML")
VERSION_NAME=$base_name.$VERSION_CODE

original_yaml=$(mktemp)
cp "$MODULE_YAML" "$original_yaml"
trap 'cp "$original_yaml" "$MODULE_YAML"; rm -f "$original_yaml"' EXIT
sed -i.bak \
  -e "s/^  versionCode: .*/  versionCode: $VERSION_CODE/" \
  -e "s/^  versionName: .*/  versionName: \"$VERSION_NAME\"/" \
  "$MODULE_YAML"
rm -f "$MODULE_YAML.bak"
grep -q "^  versionCode: $VERSION_CODE$" "$MODULE_YAML" || { echo "$MODULE_YAML の versionCode を書き換えられない" >&2; exit 1; }
echo "versionCode $VERSION_CODE, versionName $VERSION_NAME でビルドする"

LIGHTBUILD=$(command -v lightbuild || true)
if [[ -z $LIGHTBUILD ]]; then
  version=$(sed -n 's/^  version: "\(.*\)"$/\1/p' project.lightbuild.yaml)
  LIGHTBUILD=$SDK/build/lightbuild/$version/cli/lightbuild
fi
APKSIGNER=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/apksigner

"$LIGHTBUILD" --plain build app-release:app-release-release.apk

sign_args=(--ks "$KEYSTORE" --ks-key-alias workout)
if [[ -n ${KEYSTORE_PASSWORD:-} ]]; then
  sign_args+=(--ks-pass env:KEYSTORE_PASSWORD)
fi
if [[ -n ${KEY_PASSWORD:-} ]]; then
  sign_args+=(--key-pass env:KEY_PASSWORD)
elif [[ -n ${KEYSTORE_PASSWORD:-} ]]; then
  sign_args+=(--key-pass env:KEYSTORE_PASSWORD)
fi
"$APKSIGNER" sign "${sign_args[@]}" --out "$SIGNED" "$UNSIGNED"
"$APKSIGNER" verify --print-certs "$SIGNED" | grep 'SHA-1 digest'

firebase appdistribution:distribute "$SIGNED" \
  --app "$FIREBASE_APP_ID" --testers "$TESTER_EMAIL" \
  --release-notes "$VERSION_NAME ($VERSION_CODE) $(git log -1 --format='%h %s')"
