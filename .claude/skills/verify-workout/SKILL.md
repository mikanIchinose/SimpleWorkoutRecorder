---
name: verify-workout
description: Simple Workout Recorder (Android アプリ) を emulator か実機で実際に操作して振る舞いを証明する。画面の変更、セットの記録、種目の編集、ログイン、スプレッドシートへの反映を、テストではなく本物のアプリで確かめるときに使う。
---

# Simple Workout Recorder を動かして証明する

操作面は Android アプリだけ。人体図の筋肉をタップして種目を選び、セットを記録すると Google スプレッドシートへ反映される。機能ごとの手順は [features/README.md](features/README.md) から辿る。

以下の `$C` はリポジトリのルートから見た `.claude/skills/verify-workout/control-workout` を指す。

```bash
C=.claude/skills/verify-workout/control-workout
```

## Launch

```bash
$C launch
```

emulator がなければ起動し、`lightbuild build app-dev:app-dev-debug.apk` で debug 版(`com.github.mikan.workout.debug`)をビルドして、インストールして、起動する。ホームに `鍛えたい筋肉をタップ` が出ると `ready:` を表示して終わる。これが準備完了の判定。

- `--no-build`: ビルドを飛ばす。
- `--fresh`: アプリのデータを消して空の状態から始める。emulator 限定。種目の初期データ22件は自動で入る。
- 環境変数: `WORKOUT_SERIAL`(端末の指定)、`WORKOUT_AVD`(既定 `Medium_Phone_API_36.1`)、`WORKOUT_RUN`(証拠のディレクトリ名。既定は今日の日付)。

実機は `WORKOUT_SERIAL` を明示したときだけ操作する。

## Doctor

読み取り専用。何かおかしいときは最初にこれを実行する。

```bash
$C doctor
```

端末の起動完了、APK の有無、APK がソースより新しいか、端末の APK がこのビルドと同じか、プロセスの有無を `OK` / `NG` で出す。`NG` が1つでもあれば終了コードは 1。続けて種目数、セット数、未反映数、シートの有無を出す。ログインの可否は出ない。設定画面で見る。

## Drive

要素は座標ではなく、画面の文言か content-desc で指定する。複数一致はエラーになり候補の座標を出すので、`--nth` で選ぶ。

| 操作 | コマンド |
|---|---|
| タップ | `$C tap 胸`、`$C tap セット目を保存 --contains`、`$C tap 編集 --nth 0` |
| 長押し | `$C longpress ベンチプレス` |
| 出るのを待つ | `$C wait 今日のセット --timeout 20` |
| 消えるのを待つ | `$C gone 未反映 --contains --timeout 60` |
| 入力欄へ入力(ASCII のみ) | `$C tap 種目名` の後に `$C type 'verify press'` |
| 戻る | `$C back` |
| 戻るジェスチャー | `$C swipe-back` |
| スクロール | `$C scroll 600` |
| いま見えるものの一覧 | `$C texts` |
| 端末の DB を読む(select のみ) | `$C sql 'select seq, version, syncedVersion from workout_set'` |
| シートの URL | `$C sheet-url` |

シートの中身は組み込みブラウザで `$C sheet-url` の URL を開いて読む。canvas 描画なので、スクリーンショットを目視する。

## Evidence

```bash
$C proof 01-before-save
```

`artifacts/verify-workout/<WORKOUT_RUN>/` に PNG と文言の一覧を保存し、パスを表示する。このディレクトリは git の対象外で、cleanup では消えない。PNG は必ず目視する。

証明の基準:

- 本物のユーザー経路を通す。DB を直接書き換えない。`sql` は確認だけに使う。
- 操作の前と後の両方を残す。最後の画面だけでは証明にならない。
- 副作用を別の経路で確かめる。セットなら DB の行とシートの行。
- 自動テストの成功を、端末で動いた証拠として報告しない。
- 確かめられなかった経路は、理由とともに未検証と報告する。別の経路で代用しない。

## Cleanup

```bash
$C teardown
```

アプリを止める。emulator は `launch` が起動したものだけ、記録した pid で止める。別の手段で起動した emulator は止めない。

作ったデータは消えないので、機能ファイルの手順に従いアプリの機能で消す。証拠は `artifacts/verify-workout/` に残る。

## Helpers

`control-workout` は標準ライブラリだけの Python スクリプト。`android` CLI が `PATH` に必要。`$C --help` と `$C <サブコマンド> --help` で引数を確かめられる。

## 分離

同じ applicationId は1端末に1つしか入らない。並行して動かすには AVD を分け、`WORKOUT_SERIAL` と `WORKOUT_RUN` を実行ごとに変える。`emulator.pid` は1つしか覚えないので、並行時の teardown は pid を確かめて自分で止める。他の実行が使っている端末は操作しない。
