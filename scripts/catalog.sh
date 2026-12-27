#!/usr/bin/env bash
# デザインのカタログアプリ（app/catalog）の release APK をビルドし、本体のものが混ざっていないかを検査する。
#
# 使い方:
#   scripts/catalog.sh build        ビルドして検査する。APK は署名前のまま app/catalog/build/ に残す
#   scripts/catalog.sh check <APK>  APK だけを検査する
#
# 環境変数:
#   JAVA_HOME     build に必須。lightbuild が使う JDK
#   ANDROID_HOME  Android SDK。省略時は ~/Library/Android/sdk
set -euo pipefail

APPLICATION_ID=com.github.mikan.workout.catalog
MODULE_YAML=app/catalog/lightbuild.yaml
UNSIGNED=app/catalog/build/catalog-release.apk
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}

fail() { echo "$1" >&2; exit 1; }

# app/core を参照すると起動画面が増え、core/recorder や feature/* を参照すると INTERNET などの権限が増える
check() {
  local apk=$1 aapt2 badging launchers permissions
  [[ -f $apk ]] || fail "APK がない: $apk"
  aapt2=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/aapt2
  badging=$("$aapt2" dump badging "$apk")
  launchers=$("$aapt2" dump xmltree --file AndroidManifest.xml "$apk" | grep -c 'android.intent.category.LAUNCHER' || true)
  permissions=$(sed -n "s/^uses-permission[^:]*: name='\([^']*\)'.*/\1/p" <<<"$badging")

  grep -q "^package: name='$APPLICATION_ID' " <<<"$badging" || fail "applicationId が $APPLICATION_ID ではない"
  [[ $launchers == 1 ]] && grep -q "^launchable-activity: name='$APPLICATION_ID.CatalogActivity' " <<<"$badging" ||
    fail "起動画面が CatalogActivity の 1 つだけではない（$launchers 個）。design/concepts から app/* を参照していないか確かめる"
  # AndroidX がアプリ内専用に足す権限。通信などの権限は要らない
  [[ $permissions == "$APPLICATION_ID.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" ]] ||
    fail "余分な権限がある。design/concepts から core/recorder や feature/* を参照していないか確かめる:"$'\n'"$permissions"
  echo "検査に通った: $apk"
}

build() {
  [[ -n ${JAVA_HOME:-} ]] || fail "JAVA_HOME が未設定。lightbuild に JDK が要る"

  # 番号は経過分なので、ブランチを変えても増え続ける。名前の末尾で、どのコミットのビルドかが分かる
  local version_code version_name original_yaml lightbuild version
  version_code=$(($(date +%s) / 60))
  version_name=$version_code-$(git rev-parse HEAD | cut -c1-7)
  [[ -z $(git status --porcelain) ]] || version_name+=-dirty

  # Lightbuild は lightbuild.yaml の値を外から上書きできないので、ビルドの間だけ書き換えて元に戻す
  original_yaml=$(mktemp)
  cp "$MODULE_YAML" "$original_yaml"
  trap "cp '$original_yaml' '$MODULE_YAML'; rm -f '$original_yaml'" EXIT
  sed -i.bak \
    -e "s/^  versionCode: .*/  versionCode: $version_code/" \
    -e "s/^  versionName: .*/  versionName: \"$version_name\"/" \
    "$MODULE_YAML"
  rm -f "$MODULE_YAML.bak"
  grep -q "^  versionName: \"$version_name\"$" "$MODULE_YAML" || fail "$MODULE_YAML の versionName を書き換えられない"
  echo "$version_name でビルドする"

  lightbuild=$(command -v lightbuild || true)
  if [[ -z $lightbuild ]]; then
    version=$(sed -n 's/^  version: "\(.*\)"$/\1/p' project.lightbuild.yaml)
    lightbuild=$SDK/build/lightbuild/$version/cli/lightbuild
  fi
  "$lightbuild" --plain build app/catalog:catalog-release.apk
  check "$UNSIGNED"
}

case ${1:-} in
  build)
    cd "$(dirname "$0")/.."
    build
    ;;
  check) check "${2:?検査する APK のパスを渡す}" ;;
  *) fail "使い方: scripts/catalog.sh build | check <APK>" ;;
esac
