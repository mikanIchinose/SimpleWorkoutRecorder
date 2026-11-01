---
id: 3
status: done
depends_on: [1, 2]
---

# Sheets と認可を実機で確かめる

## 目的

設計を覆しうる未確認の事項を、本実装の前に確かめる。コードは使い捨てのコピーで書き、リポジトリに残さない。

## 作業

[decisions.md](../docs/architecture/decisions.md) の次を確かめる。

- 11: `UpdateCells` の `fields` マスクで自重の重量セルが空になるか。ゴミ箱のシートの扱い。`AppendCells` と末尾の空行
- 12 の前半: Worker からアプリの Context で `authorize` を呼べるか
- 14: `authorize` が実行時に動くか
- 15 の前半: 見出し行の固定。最後のデータ行を削除しても 400 にならないか
- 17: `RevokeAccessRequest` に渡す `Account` を取れるか
- 18: `revokeAccess` の後に再度ログインして、元のシートに届くか

## 完了条件

- 各事項の結果を decisions.md に書いた
- 設計と違う結果が出たら、[sync.md](../docs/architecture/sync.md) を直してから次へ進む。Worker で `authorize` を呼べない場合は、本人に判断を仰ぐ
