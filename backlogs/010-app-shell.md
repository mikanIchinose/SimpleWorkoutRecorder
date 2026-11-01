---
id: 10
status: done
depends_on: [9]
---

# 画面の骨組みを作る

## 目的

テンプレートの画面を消し、各画面を別々に作れる状態にする。

## 作業

- テンプレートの `ui/main`、`data/DataRepository.kt` とそのテストを削除する
- `NavigationKeys.kt`: `Home`、`Record`、`TodaySets`、`ExerciseEdit`、`Settings`、`Licenses`
- `Navigation.kt`、`MainActivity.kt`、`theme/`。各画面は空でよい
- 色と文字は [00-components.png](../docs/design/00-components.png) に合わせる
- `MainActivity` の起動時に `WorkoutRecorder.get(context).requestSync()` を呼ぶ
- ViewModel へは `viewModelFactory` で `WorkoutRecorder` を渡す

## 完了条件

- `lightbuild build app` が成功する
- 実機で起動し、空の画面の間を行き来できる
