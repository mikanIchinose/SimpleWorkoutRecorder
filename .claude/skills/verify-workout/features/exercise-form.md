# 種目の管理

筋肉ごとの種目シートから種目を追加し、長押しで編集や削除をする。種目には鍛える筋肉と使える負荷種別を1つ以上選ぶ。

## Sub-features

- `exercise-add` は種目名、筋肉、負荷種別を選んで追加する。
- `exercise-edit` は既存の種目を変える。
- `exercise-delete` は確認の後に種目シートから消す。
- `exercise-invalid` は使えない種目名に文言を出す。

## How to get to it (user POV)

- 種目シートの `種目を追加`。
- 種目シートで種目を長押しして `編集` または `削除`。

## Driving it with control-workout

Preconditions:

- 種目 `verify press` がない。`$C sql "select name from exercise where name = 'verify press'"` で確かめる。

- **フォームを開く。** `$C tap 胸`、`$C tap 種目を追加`。見出し `種目を追加` が出る。
- **追加する。** `$C tap 種目名`、`$C type 'verify press'`、`$C tap 負荷`、`$C tap 追加`。種目シートに `verify press` が出る。胸はあらかじめ選ばれているかを `$C texts` と目視で確かめる。
- **保存を確かめる。** `$C sql "select name, muscles, loadTypes from exercise where name = 'verify press'"`。行がある。
- **編集する。** `$C longpress 'verify press'`、`$C tap 編集`。見出し `種目を編集` が出て、値が入っている。`$C tap 更新` で戻る。
- **削除をやめる。** `$C longpress 'verify press'`、`$C tap 削除`、`$C tap キャンセル`。種目は残る。
- **削除する。** `$C longpress 'verify press'`、`$C tap 削除`、ダイアログの `削除`。種目シートから消える。
- **Proof.** 追加、編集、削除の各段階で `$C proof`。

## Gotchas

- `$C type` は ASCII だけ。日本語の種目名を試すには人の入力が要る。
- 削除ダイアログと長押しメニューの両方に `削除` がある。画面が切り替わってから押す。
- フォームから戻ると種目シートへ戻る。ホームではない。
- `$C back` はキーイベントで、戻るジェスチャーの経路を通らない。戻る操作を確かめるときは `$C swipe-back` も実行する。
