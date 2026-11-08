---
id: 4
status: done
depends_on: [1]
---

# 値の型と入力の下書きを作る

## 目的

不正な値を型と純粋関数で防ぐ。画面と保存の両方が使う土台にする。

## 作業

[api.md](../docs/architecture/api.md) の公開面の型のとおりに作る。

- `Model.kt`: `RecordId`、`ExerciseId`、`Kg`、`Reps`、`LoadType`、`Muscle`、`SetLoad`、`SetEntry`、`WorkoutSet`、`Exercise`、`ExerciseForm` など
- `EntryDraft.kt`、`RowEdit.kt`、`ExerciseDraft.kt`

## 完了条件

- [behaviors.md](../docs/architecture/behaviors.md) の B2、B4、B5、B9、B12 のテストがあり、`lightbuild test recorder:hostTest` が成功する
