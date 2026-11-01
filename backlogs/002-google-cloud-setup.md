---
id: 2
status: done
depends_on: []
---

# Google Cloud を設定する(本人の作業)

## 目的

アプリが Sheets と Drive を呼べるようにする。Google アカウントの操作なので、本人が行う。

## 作業

- Sheets API と Drive API を有効にする
- OAuth の同意画面を作り、スコープに `drive.file` を入れ、自分をテストユーザーに追加する
- Android の OAuth クライアントを作る
  - パッケージ名: `com.github.mikan.workout`
  - SHA-1: debug キーストアの値

```bash
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android | grep SHA1
```

## 完了条件

- 上の3つが済み、タスク 003 を始められる
