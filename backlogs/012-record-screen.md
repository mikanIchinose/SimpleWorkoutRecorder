---
id: 12
status: done
depends_on: [10]
---

# 入力画面を作る

## 目的

セットを少ない操作で保存できるようにする。FR-3〜6、NFR-5。

## 作業

- `ui/record`: [api.md](../docs/architecture/api.md) の `RecordViewModel` と `recordPresenter`
- 状態は [states.md](../docs/architecture/states.md) の「入力画面」のとおり
- host テスト用に `app-core/src/test/java/android/os/Trace.java` と `android/util/Log.java` の空のスタブを置く
- デザインは [05](../docs/design/05-record-with-load-type.png)、[06](../docs/design/06-record-single-load-type.png)

## 完了条件

- `recordPresenter` のテストがあり、`lightbuild test app-core:hostTest` が成功する
- 実機で、保存後も下書きが残り、同じ内容の次のセットを1タップで保存できる
