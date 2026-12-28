# デザインのカタログアプリ

本体に入れる前のデザインや動きを、手元の端末で触って比べるためのアプリ。本体とは別のアプリ(`com.github.mikan.workout.catalog`)なので、並べて入れられ、本体の記録やログインには触れない。

- `design/concepts`: 試作の中身。一覧と、試作ごとの画面
- `app/catalog`: APK の組み立て。ソースは置かない

## 案を足す

1. `src/main/kotlin/com/github/mikan/workout/catalog/concepts/` に、`Concept` を実装した `object` を1ファイルで書く。
2. `Concepts.kt` の一覧に1行足す。

```kotlin
internal object MyIdea : Concept {
  override val title = "一覧に出す名前"

  @Composable
  override fun Content() {
    // 画面の中身。題名と戻るボタンは CatalogActivity が付ける
  }
}
```

採らない案は、「良い」と言われたあとのデザインの PR のコミットで、ファイルと一覧の1行を消す。採用した案は、本体との比較が終わってから、別の PR で消す。履歴は git に残る。

## 本体の部品を使う

人体図などの部品は `core/components`、色と書体は `core/designsystem`、値の型は `core/model` から、本物をそのまま呼ぶ。本体で直すと、カタログにも次のビルドで反映される。

- 部品の中の `private` な値を変えて試したいときは、本体を書き換えずにカタログ側へ写し、写した元のファイルとコミットをコメントに残す(例: `concepts/BodyMapFlip.kt`)。
- `feature/*`、`core/recorder`、`app/core` は参照しない。通信、DB、Google ログイン、本体の起動画面が入ってくる。本体の画面を試すときは、必要な部分を写す。

## ビルド

手元で見るだけなら debug で足りる。

```shell
lightbuild build app/catalog:catalog-debug.apk
adb install -r app/catalog/build/catalog-debug.apk
```

release のビルドと検査は次のコマンドで行う。`JAVA_HOME` と、既定の場所にないときは `ANDROID_HOME` も要る。

```shell
scripts/catalog.sh build
```

APK は署名前のまま `app/catalog/build/catalog-release.apk` にできる。一覧の上に出るビルド番号は `<versionCode>-<コミットの先頭7桁>` で、コミットしていない変更があると `-dirty` が付く。

検査では次の2つを見る。CI の `Build catalog` も同じコマンドを動かす。

- 起動画面が `CatalogActivity` の1つだけ
- 権限が、AndroidX がアプリ内専用に足す1つだけ
