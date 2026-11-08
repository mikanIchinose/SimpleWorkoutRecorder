---
id: 9
status: done
depends_on: [3, 8]
---

# Sheets への接続とバックグラウンド実行を作る

## 目的

照合を本物のシートと WorkManager につなぐ。

## 作業

- `sheet/GoogleAuth.kt`: `accessToken`、`invalidate`、`loginState`、`revoke`。スコープは `drive.file` のみ
- `sheet/GoogleSheets.kt`: `HttpURLConnection` と `org.json`。[sync.md](../docs/architecture/sync.md) の API と応答の表のとおり
- `sheet/SyncWorker.kt`: `Unavailable` だけ retry、ほかは success
- `WorkoutRecorder.get`、`requestSync`、`loginState`、`logout`
- `recorder` のマニフェストに `INTERNET`

タスク 003 の結果を反映する。

## 完了条件

- HTTP 状態から `SheetFailure` への変換のテストがあり、`lightbuild test recorder:hostTest` が成功する
- `SyncOutcome` から Worker の結果への変換のテストがあり、`lightbuild test recorder:deviceTest` が成功する
- 実機で保存すると、本物のシートに1行入る

## 未確認

本物のシートに1行入ることは未確認。エミュレーターに Google アカウントがなく、同意の画面もログイン画面の実装を待つ。
