---
id: 6
status: done
depends_on: [4]
---

# Room のスキーマと時計を作る

## 目的

セットと種目を端末に保存する土台を作る。

## 作業

- `db/WorkoutDatabase.kt`: [data.md](../docs/architecture/data.md) のテーブル、インデックス、主なアクセスの DAO
- FR-8 の初期データを `onCreate` で投入する
- `WallClock.kt`: 今日、`recordedAt`、次の日までの残り時間
- Room 3 と日付の書き方は [tech-stack.md](../docs/architecture/tech-stack.md) に従う

## 完了条件

- B7 のテストがあり、`lightbuild test recorder:deviceTest` が成功する
- `WallClock` の秒の固定形式と夏時間の日のテストがあり、`lightbuild test recorder:hostTest` が成功する
