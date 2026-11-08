# 設定とログイン

設定画面でログイン状態を見て、ログアウトと Google でのログインをする。ライセンスとアプリのバージョンも見られる。

## Sub-features

- `settings-state` は `ログイン済み`、`未ログイン`、`ログイン状態は不明` のいずれかを出す。
- `settings-logout` はログアウトして `未ログイン` へ変わる。
- `settings-login` は同意画面を経て `ログイン済み` へ戻る。
- `settings-info` はライセンスとバージョンを出す。

## How to get to it (user POV)

- ホームの `設定`。

## Driving it with control-workout

Preconditions:

- 種目シートが開いていない。
- ログアウトと再ログインの手順は、その場で同意できるユーザーがいる。いなければ `settings-logout` と `settings-login` は未検証と報告する。

- **開く。** `$C tap 設定`。見出し `設定` と現在のログイン状態が出る。
- **情報を見る。** `$C wait アプリバージョン`、`$C tap ライセンス`、`$C back`。ライセンス画面が開いて戻る。
- **ログアウトする。** `$C tap ログアウト`、`$C wait 未ログイン --timeout 20`。`Google でログイン` が出る。
- **ログインする。** `$C tap 'Google でログイン'`。同意画面が出たらユーザーに操作を頼む。終わると `$C wait ログイン済み --timeout 60` が通る。
- **Proof.** ログアウトの前後と再ログインの後に `$C proof`。

## Gotchas

- パスワードの入力と OAuth の許可はエージェントが行わない。必ずユーザーが操作する。
- ログアウトは権限を取り消すので、再ログインにユーザーの同意が要る。同意できる人がいないときにログアウトしない。
- 同意画面で `Google hasn't verified this app` が出る。`Continue` から先はユーザーの操作。
- emulator の既定の起動オプションでは system_server が落ちることがある。`$C launch` のオプションを使う。
