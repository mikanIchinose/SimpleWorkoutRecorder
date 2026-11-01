# 今日のセット

今日保存したセットを一覧で見て、重量と回数を直したり、確認を挟んで削除したりする。変更はシートの同じ行に反映される。

## Sub-features

- `today-list` は今日のセットの一覧と、空のときの文言を出す。
- `today-edit` は行を編集して更新する。キャンセルすると値は変わらない。
- `today-delete` は2段階の確認の後に行を消す。

## How to get to it (user POV)

- ホームの今日の件数の `セット`。

## Driving it with control-workout

Preconditions:

- 今日のセットが自分の作った1件以上ある。なければ [セットの記録](./record-set.md) で作る。

- **一覧を開く。** ホームで `$C tap セット`。見出し `今日のセット` と行が出る。
- **編集をやめる。** `$C tap 編集 --nth <n>`、`$C tap + --nth 1`、`$C tap キャンセル`。行の値は元のまま。
- **編集する。** `$C tap 編集 --nth <n>`、`$C tap + --nth 1`、`$C tap 更新`。行の回数が1増える。`+` は重量が `--nth 0`、回数が `--nth 1`。
- **更新を確かめる。** `$C sql 'select seq, reps, version, syncedVersion from workout_set order by seq desc limit 1'`。回数が増え、反映の後に `version` と `syncedVersion` が等しい。
- **削除をやめる。** `$C tap 編集 --nth <n>`、`$C tap 削除`、`$C tap やめる`。行は残る。
- **削除する。** `$C tap 削除`、`$C tap 本当に削除`、`$C gone '<行の文言>'`。行が消える。
- **Proof.** 各段階で `$C proof`。更新と削除の後にシートの行を確かめる。

## Gotchas

- 行が複数あると `編集` は複数一致のエラーになる。`--nth` で自分の行を選ぶ。編集中の行の `編集` は `キャンセル` に変わるので、番号がずれる。
- 編集の入力欄のボタンは記録画面と違い `+` と `−` だけ。
- 他の実行やユーザーが作った行を編集しない。
