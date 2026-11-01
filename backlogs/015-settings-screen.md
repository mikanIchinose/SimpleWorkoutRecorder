---
id: 15
status: in_progress
depends_on: [10]
---

# 設定画面を作る

## 目的

ログイン、ログアウト、ライセンス、アプリバージョンを扱えるようにする。FR-19、FR-20。

## 作業

- `ui/settings`: [api.md](../docs/architecture/api.md) の `SettingsViewModel` と同意画面の起動
- `Licenses.kt`: 名前とライセンス名の手書きの一覧
- 状態は [states.md](../docs/architecture/states.md) の「ログイン」のとおり
- デザインは [10](../docs/design/10-settings-logged-in.png)、[10b](../docs/design/10b-settings-logged-out.png)、[11](../docs/design/11-licenses.png)

## 完了条件

- `lightbuild build app` が成功する
- 実機でログインして、未反映がシートに反映される
