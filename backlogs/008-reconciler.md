---
id: 8
status: todo
depends_on: [5, 7]
---

# 照合を作る

## 目的

未反映のセットがシートへ重複なく届き、どこで止まっても収束することを、本物の Room と `FakeSheet` で確かめる。

## 作業

- `sheet/SheetGateway.kt`: `SheetGateway`、`SheetFailure`
- `sheet/Reconciler.kt`: [sync.md](../docs/architecture/sync.md) の「1回のパス」と ack
- androidTest に `FakeSheet`
- `WorkoutRecorder.syncStatus`

## 完了条件

- B21 を最初に通す
- B8、B10、B13〜B22、B25、B26、B29 のテストがあり、`lightbuild test recorder:deviceTest` が成功する
- [states.md](../docs/architecture/states.md) の不変条件のうち、2、4、5 を破るコードがない
