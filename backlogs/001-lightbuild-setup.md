---
id: 1
status: done
depends_on: []
---

# Lightbuild の構成を選定どおりにする

## 目的

`recorder` モジュールを足し、選定した依存でビルドとテストが通る状態にする。

## 作業

- `project.lightbuild.yaml` の `modules` に `recorder` を足す
- `recorder/lightbuild.yaml` を作り、`app-core/lightbuild.yaml` に `//recorder` と molecule を足す
- 全モジュールを `compileSdk 37`、`targetSdk 36`、`minSdk 26` にそろえる
- `app-core` の空の `backup_rules.xml`、`data_extraction_rules.xml` を削除し、マニフェストの参照も外す。`app` の `allowBackup="true"` は残す(NFR-10)

版と置き場所は [tech-stack.md](../docs/architecture/tech-stack.md) と [modules.md](../docs/architecture/modules.md) に従う。

## 完了条件

- `lightbuild build app` が成功する
- `recorder` の仮のテスト(`kotlin.test.Test`)で `lightbuild test recorder:hostTest` が成功する
- `lightbuild test app-core:hostTest` が成功する
