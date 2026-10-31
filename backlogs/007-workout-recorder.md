---
id: 7
status: todo
depends_on: [6]
---

# WorkoutRecorder の記録側を作る

## 目的

画面が触る唯一の公開面を、反映を除いて完成させる。

## 作業

- [api.md](../docs/architecture/api.md) の `WorkoutRecorder` のうち、種目の操作、`todaySets`、`previous`、`firstDraft`、`saveSet`、`updateSet`、`deleteSet` を作る
- `saveSet`、`updateSet`、`deleteSet` は `NonCancellable` でコミットと反映の依頼を行う。依頼は `internal constructor` に渡す関数で受ける
- 日付またぎは [modules.md](../docs/architecture/modules.md) の「DI と時刻」のとおりに隠す

## 完了条件

- B1、B3、B11、B24、B27、B30 のテストがあり、`lightbuild test recorder:deviceTest` が成功する
- 画面用のモジュールから Room の型が見えない(`compile: private`)
