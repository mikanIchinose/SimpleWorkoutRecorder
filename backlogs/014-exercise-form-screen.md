---
id: 14
status: done
depends_on: [11]
---

# 種目フォームを作る

## 目的

種目の追加、編集、削除をできるようにする。FR-9〜11。

## 作業

- `ui/exercise`: 名前、筋肉、負荷種別のフォーム。`BodyMap` の正面と背面を並べて再利用する
- 長押しのメニューの編集と削除をつなぐ。削除は再確認する
- 状態は [states.md](../docs/architecture/states.md) の「種目フォーム」のとおり
- デザインは [09](../docs/design/09-exercise-form.png)

## 完了条件

- `lightbuild build app` が成功する
- 実機で、追加、改名、削除、同じ名前での追加、`NameInUse` の表示を確かめた
