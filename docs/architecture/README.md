# 設計: 状態の照合(reconcile)

図で読む版は [Artifact](https://claude.ai/artifact/6rTCs6LLqXmtGtkZFKwegS) にある。この設計書は実装の契約で、用語は [GLOSSARY.md](../../GLOSSARY.md)、要件は [requirements.md](../requirements.md) に従う。

## 要点

端末に保存したセットを、通信やログインの状態に関係なく失わず、シートへ重複なく届ける。難しいのは、応答が失われた追記、送信中の編集と削除、シートの行番号のずれ、復元で端末がシートより過去に戻ること、の4つだ。操作の列を再生する方式ではそれぞれに手当が要る。照合なら問いは1つで済む。「このセットの行は、シートで今どうあるべきか」。

- 正本はセットの表だけ。未反映は `version != syncedVersion` から導出する。操作ログ、送信中フラグ、シートの行番号は持たない。
- 反映処理は「未反映を取り出す → A列を読む → 純粋関数 `planWrite` で差分を出す → 原子的な `batchUpdate` を1回送る → 送った版で ack」の繰り返しだけ。どこで死んでも、最初からやり直せば収束する。
- モジュールは `app/release` と `app/dev`(ソースなしの組み立て)、`app/core`(画面遷移と起動)、`feature/*`(画面ごとに1つと、ホーム画面のウィジェット。記録中の通知は `feature/record`)、`core/components`(画面で共有する部品)、`core/designsystem`(色と書体)、`core/model`(値の型と入力の規則)、`core/testing`(host テスト用のスタブ)、`core/recorder`(それ以外すべて)。デザインの試作は、本体と別のカタログアプリ `app/catalog`(組み立て)と `design/concepts`(試作)に置く。Room、WorkManager、Google の型は `compile: private` で画面からコンパイル上見えない。

## どこから読むか

最初はこの順で3つだけ読めばよい。残りは必要になったときに開く。

| 順 | 文書 | 答える問い |
|---|---|---|
| 1 | [api.md](api.md) の Usage | 画面のコードは `WorkoutRecorder` をどう呼ぶのか |
| 2 | [states.md](states.md) の「1セットの反映」 | セットの状態はどう変わるのか |
| 3 | [decisions.md](decisions.md) の「決定事項」 | 何を決め、何が未確認なのか |

## 目的から探す

| 知りたいこと | 文書 |
|---|---|
| 使うライブラリと版、動作確認の結果 | [tech-stack.md](tech-stack.md) |
| ファイルの置き場所、依存 | [modules.md](modules.md) |
| デザインの試作の足し方、カタログアプリのビルド | [design/concepts/README.md](../../design/concepts/README.md) |
| テーブルと SQL | [data.md](data.md) |
| 反映の手順、`planWrite`、Sheets の応答 | [sync.md](sync.md) |
| 画面とログインの状態、不変条件 | [states.md](states.md) |
| タイムアウトやプロセス死で何が起きるか | [scenarios.md](scenarios.md) |
| 記録中の通知がいつ出て、いつ消えるか | [states.md](states.md#記録中の通知) |
| テストの一覧(B1〜B47) | [behaviors.md](behaviors.md) |
| 実機で確かめること、捨てた案 | [decisions.md](decisions.md) |

## 実装の最初の一歩

`planWrite` と `Reconciler` を Room と `FakeSheet` で作り、タイムアウト後の成功(B21)を最初に通してから画面に進む。
