# ステートマシン

画面、ログイン、反映はどの状態を取るのか。 [入口へ戻る](README.md)

## 入力画面

```mermaid
stateDiagram-v2
  state "読み込み中" as Loading
  state "入力可" as Valid
  state "入力不正 保存ボタン無効" as Invalid
  state "保存中" as Saving
  [*] --> Loading
  Loading --> Valid : firstDraft 取得
  Valid --> Invalid : toEntry が null
  Invalid --> Valid : toEntry が値
  Valid --> Saving : 保存タップ
  Saving --> Valid : コミット完了 下書きは残す
  Saving --> Valid : SQLiteException エラーを表示
  Valid --> Valid : 日付が変わる 一覧と前回だけ更新
```

## 記録中の通知

![入力画面を開くと表示し、閉じると消す。横に払われた後は閉じるまで出し直さない。日付で消えた後は次のセットの保存で表示する](recording-notification.svg)

- どの状態からでも、別の種目の入力画面を開くと、その種目の「表示中」になる。
- 状態は `SharedPreferences` の `live_recording`(種目の ID、通知を最後に出した日、横に払われたか)に置く。プロセスが終了しても通知は残るので、メモリーには置けない。セットの内容は置かず、毎回 DB から読む。
- 通知が許可されていない間も、状態は同じように変わる。許可されて入力画面に戻ると表示する。
- 強制停止では Android が通知を消す。アプリからは変えられない。

## 今日のセット行の編集モード

```mermaid
stateDiagram-v2
  state "閲覧 全行の編集ボタン有効" as Viewing
  state "編集中 ほかの行の編集は無効" as Editing
  state "削除の再確認" as Confirm
  [*] --> Viewing
  Viewing --> Editing : 行の編集
  Editing --> Viewing : キャンセルまたは行が一覧から消える
  Editing --> Viewing : 更新 下書きが有効でコミット完了
  Editing --> Editing : SQLiteException エラーを表示
  Editing --> Confirm : 削除
  Confirm --> Editing : やめる
  Confirm --> Viewing : 本当に削除 コミット完了
```

## 種目フォーム

```mermaid
stateDiagram-v2
  state "入力中" as Drafting
  state "送信中" as Submitting
  state "名前が使えない" as NameInUse
  [*] --> Drafting
  Drafting --> Submitting : 更新 toForm が値
  Submitting --> [*] : Ok
  Submitting --> NameInUse : NameInUse
  NameInUse --> Drafting : 名前を変更
```

## ログイン

```mermaid
stateDiagram-v2
  state "不明 起動直後" as Unknown
  state "ログイン済み" as LoggedIn
  state "要ログイン" as NeedsLogin
  state "同意画面" as Consent
  state "ログアウト中" as LoggingOut
  [*] --> Unknown
  Unknown --> LoggedIn : authorize がトークンを返す
  Unknown --> NeedsLogin : hasResolution
  LoggedIn --> NeedsLogin : 401 かつ再取得できない
  LoggedIn --> LoggingOut : 設定でログアウトをタップ
  LoggingOut --> NeedsLogin : revoke 成功
  LoggingOut --> LoggedIn : 失敗 エラーを表示
  NeedsLogin --> Consent : 設定でログインをタップ
  NeedsLogin --> LoggedIn : 次のパスが通る
  Consent --> Unknown : 戻る 結果は解釈せず確認し直す
```

## 1セットの反映

```mermaid
stateDiagram-v2
  state "新規 s=0" as New
  state "反映済み v=s" as Synced
  state "編集あり v>s>0" as Edited
  state "削除印 v>s" as Tomb
  state "削除印 v=s 行があれば毎パス消す" as TombDone
  [*] --> New : 保存
  New --> New : 編集
  New --> Synced : ack
  Synced --> Edited : 編集
  Edited --> Edited : 編集または古い版の ack
  Edited --> Synced : ack
  New --> Tomb : 削除
  Synced --> Tomb : 削除
  Edited --> Tomb : 削除
  Tomb --> TombDone : ack
  TombDone --> [*] : シート付け替え
  Tomb --> [*] : シート付け替え
  Synced --> New : シート付け替え
  Edited --> New : シート付け替え
```

## 反映処理全体

```mermaid
stateDiagram-v2
  state "待機" as Queued
  state "収束" as Converged
  state "要ログインで停止" as Blocked
  state "再試行待ち" as Backoff
  state "エラー表示で停止" as Failed
  state "1回のパス" as Pass {
    state "シートの引き取りか作成と確認の読み取り" as Adopt
    state "未反映の取り出しとA列の読み取りと差分計算" as Plan
    state "batchUpdate" as Apply
    state "ack" as Ack
    [*] --> Plan : sheetId あり
    [*] --> Adopt : sheetId なし
    Adopt --> Plan
    Plan --> Apply : 差分あり
    Plan --> Ack : 差分なし
    Apply --> Ack : 2xx
    Ack --> Plan
    Plan --> Adopt : Missing
    Apply --> Adopt : Missing
  }
  [*] --> Queued
  Queued --> Pass : 接続あり
  Pass --> Converged : 未反映0件
  Pass --> Blocked : NeedsLogin
  Pass --> Backoff : Unavailable
  Pass --> Failed : Rejected
  Backoff --> Queued : 30秒以上後
  Blocked --> Queued : ログイン後 requestSync
  Failed --> Queued : requestSync
  Converged --> Queued : requestSync
```

## 常に成り立つ不変条件

1. 未反映はセットの列からの導出だけで決まる。独立したキュー、件数、フラグ、「送信中」の状態はないので、プロセス死で取り残されるものがない。
2. `0 ≤ syncedVersion ≤ version`。`syncedVersion` は単調増加で、シートの付け替えのときだけ 0 に戻る。
3. シートの行番号は永続化しない。1回の読み取りとそれに続く1回の `batchUpdate` の間だけ有効。
4. `syncedVersion` と `sheetId`、`confirmed` の書き手は照合だけ。内容と `version`、`deleted` の書き手は利用者の操作だけ。
5. ack は `batchUpdate` の 2xx の後にだけ行い、送った版を使う。今の版は読まない。
6. `exerciseName` と `recordedAt` は INSERT 後に変わらない。
7. 削除印は生きた状態に戻らず、版も凍結される。消えるのは新しく作ったシートへ付け替えるときだけ。既存のシートを引き取るときは、残っている行を消すために保つ。
8. 種目の行は物理削除しない。`name` は削除済みを含めて一意。
9. 照合が触るシートの行は、未反映の記録ID、削除印の記録ID、重複した UUID の行だけ。不明な ID、空欄、手入力の行には触らない。
10. 同時に走るパスは1つ。編集モードの行は最大1つ(`RowEdit?`)で、今の一覧にある行だけ。
11. 自重のセットは重量を持たず(型)、シートの重量は空欄。トークンは端末に保存しない。
