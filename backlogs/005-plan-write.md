---
id: 5
status: done
depends_on: [4]
---

# 反映の差分計算を作る

## 目的

反映の核になる純粋関数 `planWrite` を、通信も DB もなしで確かめる。

## 作業

- `sheet/SheetPlan.kt` に `SheetRow`、`PendingSet`、`RowOverwrite`、`SheetWrite`、`planWrite`、`toSheetRow` を作る
- 規則は [sync.md](../docs/architecture/sync.md) の「`planWrite` の規則」に従う

## 完了条件

- B6、B17、B23 のテストがあり、`lightbuild test recorder:hostTest` が成功する。B23 を最初に通す
- B31: `node docs/reconcile-check.js` の不一致が0
- [api.md](../docs/architecture/api.md) の Usage にある `planWrite` の例もテストにした
