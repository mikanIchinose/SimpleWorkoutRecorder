---
id: 11
status: done
depends_on: [10]
---

# ホーム画面を作る

## 目的

人体から筋肉を選び、種目へ進めるようにする。FR-1、FR-2、FR-9 のメニュー、FR-15、FR-18、NFR-6、NFR-8。

## 作業

- `ui/home`: `BodyMap`、`SyncChip`、種目のボトムシート、長押しのメニュー
- `BodyMap` はタップを最も近い筋肉へ解決し、筋肉ごとに semantics を付ける。`Muscle` と座標表は網羅的な `when` で書く
- デザインは [01](../docs/design/01-home-front.png)、[01b](../docs/design/01b-home-needs-login.png)、[02](../docs/design/02-home-back-pending.png)、[03](../docs/design/03-exercise-sheet.png)、[04](../docs/design/04-long-press-menu.png)

## 完了条件

- `lightbuild build app` が成功する
- 実機で、正面と背面の切り替え、筋肉のタップ、種目の選択、未反映の件数の表示を確かめた
