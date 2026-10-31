---
id: 13
status: todo
depends_on: [10]
---

# 今日のセットの画面を作る

## 目的

今日のセットを見て、行ごとに編集と削除をできるようにする。FR-5〜7。

## 作業

- `ui/today`: [api.md](../docs/architecture/api.md) の `TodaySetsViewModel`
- 状態は [states.md](../docs/architecture/states.md) の「今日のセット行の編集モード」のとおり
- デザインは [07](../docs/design/07-today-sets.png)、[08](../docs/design/08-today-sets-row-edit.png)

## 完了条件

- `todaySetsPresenter` のテストがあり、`lightbuild test app-core:hostTest` が成功する
- 実機で、編集モードが一度に1行だけになり、更新、キャンセル、再確認つきの削除が動く
