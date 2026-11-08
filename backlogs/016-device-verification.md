---
id: 16
status: todo
depends_on: [11, 12, 13, 14, 15]
---

# 通しで実機確認する

## 目的

要件を実機と本物のシートで確かめ、残った未確認の事項を片付ける。

## 作業

- [behaviors.md](../docs/architecture/behaviors.md) の手動確認: B6、B28、B32〜B35
- [decisions.md](../docs/architecture/decisions.md) の残り
  - 12 の後半: 復元後の同じアカウントで `drive.file` の許可が続くか
  - 13: Testing のままログインが7日で切れるか。切れるなら同意画面を In production にするか、本人に判断を仰ぐ
  - 16: 自動バックアップから復元した DB を Room 3 で開けるか(NFR-10)

## 完了条件

- 全項目の結果を decisions.md に書いた
- 要件と違う結果は、backlogs にタスクを足した
- 13 は7日の経過を待つので、未確定なら待っている旨を書いて次回の確認日を残す
