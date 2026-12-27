# 反映の内部

セットはどうやってシートへ届くのか。 [入口へ戻る](README.md)

## 型と継ぎ目

```kotlin
@JvmInline internal value class SheetId(val value: String)
internal data class SheetRow(val id: RecordId, val recordedAt: String, val exerciseName: String, val load: SetLoad, val reps: Reps)
internal data class PendingSet(val id: RecordId, val version: Int, val row: SheetRow, val deleted: Boolean)
internal data class RowOverwrite(val rowNumber: Int, val row: SheetRow)
internal data class SheetWrite(val overwrites: List<RowOverwrite>, val deleteRows: List<Int>, val appends: List<SheetRow>)

/** 純粋関数。行番号はこの戻り値の中でしか生きない。 */
internal fun planWrite(pending: List<PendingSet>, tombstones: Set<RecordId>, recordIdColumn: List<String>): SheetWrite = TODO()

/** シートの唯一の継ぎ目。実装は GoogleSheets とテスト用の FakeSheet。HTTP の型を出さない。 */
internal interface SheetGateway {
  suspend fun createSheet(): Either<SheetFailure, SheetId>
  suspend fun findSheets(): Either<SheetFailure, List<SheetId>>                 // ゴミ箱を除く同名のシート。新しい順
  suspend fun readRecordIds(id: SheetId): Either<SheetFailure, List<String>>   // シートがゴミ箱でも Missing
  suspend fun apply(id: SheetId, write: SheetWrite): Either<SheetFailure, Unit> // 全部適用か、何も適用しないか
}
internal sealed interface SheetFailure {
  data object NeedsLogin : SheetFailure; data object Missing : SheetFailure
  data object Unavailable : SheetFailure; data object Rejected : SheetFailure
}
internal class GoogleAuth(context: Context) {
  suspend fun accessToken(): Either<SheetFailure, String> = TODO()   // hasResolution なら NeedsLogin を返す
  suspend fun invalidate(token: String): Unit = TODO()
  suspend fun loginState(): LoginState = TODO()
  suspend fun revoke(): Unit = TODO()          // 失敗は例外。呼び出し側で false にする
}
internal enum class SyncOutcome { Converged, NeedsLogin, Unavailable, Failed }
internal class Reconciler(private val db: WorkoutDatabase, private val sheets: SheetGateway) { suspend fun run(): SyncOutcome = TODO() }
internal class SyncWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
  override suspend fun doWork(): Result = TODO() // Unavailable だけ retry。ほかは success。failure は連なる作業を取り消すので返さない
}
```

## 1回のパスと差分の規則

**1回のパス(make-operations-idempotent)**
```text
sheetId = meta.sheetId ?: moveToSheet(mayCreate = true)  // FR-12。未反映0件でも用意する。未ログインならここで NeedsLogin
confirmed でなければ sheets.readRecordIds(sheetId) で確かめ、読めたら confirmed にする
loop:
  pending = dao.pending(limit = 500)             // 空ならネットワークに触らず Converged
  column  = sheets.readRecordIds(sheetId)        // 行番号はこの読み取りのたびに作り直す
  write   = planWrite(pending, dao.tombstoneIds(), column)
  if write が空でない: sheets.apply(sheetId, write)
  dao.ack(pending)                               // 2xx の後だけ。トランザクション
Left(Missing) → moveToSheet(mayCreate = confirmed); loop へ戻る  /  Left(NeedsLogin, Unavailable, Rejected) → 対応する結果を返す

moveToSheet: findSheets() のうち今のシート以外で最も新しいものへ
  あれば引き取る: 1トランザクションで meta.sheetId を更新(confirmed=0) / UPDATE SET syncedVersion=0。削除印は残す
  なければ mayCreate のときだけ createSheet(ヘッダー込み) のあと、上に加えて DELETE WHERE deleted=1
  mayCreate でなければ Unavailable で後で試す
  移った先を読めたら confirmed にする
```
シートの作成は冪等にできない(`spreadsheets.create` に冪等キーがなく、Workspace ファイルに事前生成の ID も使えない)。応答を失っても一覧で孤児を引き取り、読めたことのないシートの `Missing` では作らないことで、シートが増えるのを防ぐ。

残る限界: 読めたことのあるシートが見えなくなり、移動先の作成の応答も失われ、一覧からも見えないときは、もう1つ作る(シートを失う原因1つと応答の喪失1つで計3シート)。読めたことのないシートが完全に削除されると、作らずに再試行を続ける。データは端末に残る。
**`planWrite` の規則**
1. A列のうち UUID 形式の値だけを `記録ID → 行番号のリスト` にする。ヘッダー、空欄、手入力の値は扱わない。
2. 同じ UUID が複数行あれば、最初の行以外を削除する。
3. 生きている未反映は、最初の行があれば上書き、なければ追記。削除印は未反映かどうかを問わず全行を削除し、行がなければ何もしない。
4. 未反映にも削除印にもない UUID は重複の除去以外で触らない。復元前のセットの行を消さないため(NFR-10)。
5. 適用順は `上書き → 行削除(降順)→ 追記`。上書きは読み取り時の行番号のまま有効で、削除は互いにずれない。`GoogleSheets.apply` は行削除があるとき、先頭に削除行数ぶんの `AppendDimension` を入れる。削除でグリッドが縮み、固定されていない行を消し切る 400 で反映が止まるのを防ぐ。末尾の空行は行番号をずらさず、追記でも再利用される。

**ack(版で確定する)。** `UPDATE ... SET syncedVersion=:sent WHERE recordId=:id AND syncedVersion<:sent`。生きているセットも削除印も同じ。送信中に編集されていれば未反映のまま残る。

**反映の起動。** `enqueueUniqueWork("sync", APPEND_OR_REPLACE, OneTimeWork<SyncWorker>)`、制約は `CONNECTED`、バックオフは LINEAR 30秒。一意のチェーンが「同時に1パス」を保証するので Mutex は持たない。起動元は `saveSet`、`updateSet`、`deleteSet`、アプリ起動、ログインからの復帰の5箇所で、全部 `requestSync` を通る(アプリ起動中は既定の GreedyScheduler ですぐ走る)。

## Sheets と認証の境界

検証境界はここ(boundary-discipline)。外から来た JSON と HTTP 状態はここで `List<String>` と `SheetFailure` に変わり、内側へ出ない。HTTP は `HttpURLConnection` と標準の `org.json`、接続15秒、読み取り180秒(諦めた書き込みが後から届く窓を減らす)。`INTERNET` 権限は `core/recorder` のマニフェストに置く。

| 用途 | API | 要点 |
|---|---|---|
| シート作成(FR-12, 17) | `spreadsheets.create` | タブ1つ(`sheetId=0`)、ヘッダー行込み |
| シートの一覧 | Drive `files.list`(`name`、`mimeType`、`trashed = false`、`orderBy=modifiedTime desc`) | `drive.file` なので、このアプリが作ったか開いたファイルだけが対象。改名されたシートは見つからない |
| A列の読み取り | `values:batchGetByDataFilter`(`gridRange` で `sheetId=0` の A列、`majorDimension=COLUMNS`) | 書き込みと同じタブを id で指す。タブの並べ替えや改名で食い違わない |
| ゴミ箱の確認 | Drive `files.get?fields=trashed` | 読み取りの前に毎回。ゴミ箱内も完全削除の直後も Sheets API は 200 を返すため、検出はこの確認に頼る |
| 書き込み | `spreadsheets.batchUpdate`(1回) | `AppendDimension`(行削除があるときだけ), `UpdateCells`, `DeleteDimension`, `AppendCells` を1リクエストに。公式仕様で全適用か全不適用、かつ指定順 |
| ログアウト | `POST https://oauth2.googleapis.com/revoke?token=...` のあと `clearToken` | `RevokeAccessRequest` は `Account` を取れないので使わない |

| 応答 | 変換 | 処理 |
|---|---|---|
| Drive 404、`trashed=true`、Sheets 404 | `Missing` | 別のシートがあれば引き取り、なければ新シートを作って全書き出し(FR-17)。読めたことのないシートなら作らず後で試す |
| 401 | `clearToken` して1回だけ再取得。だめなら `NeedsLogin` | 再試行しない。チップで知らせ、ログインは設定画面で行う |
| `authorize` が `hasResolution` | `NeedsLogin` | 同上 |
| IOException、タイムアウト、429、5xx、403 の `rateLimitExceeded` と `userRateLimitExceeded` | `Unavailable` | WorkManager が再試行 |
| 400、それ以外の 403 | `Rejected` | 再試行しない。`failed` でチップにエラーを出す。次の依頼で再度試す |

認証は `Identity.getAuthorizationClient(context).authorize(...)`、スコープは `drive.file` のみ(NFR-9)。トークンは保存せず毎回 Play Services に聞く。ログアウトは `authorize` で得たトークンを REST で revoke して許可を消し、`clearToken` でキャッシュを消す。`hasResolution` ならログアウト済みとして成功にする。revoke の 400 は失効済みとして成功にして `clearToken` へ進み、通信の失敗だけを失敗にする。ログアウトの状態を別に持たず、次の `authorize` が `hasResolution` を返すことで要ログインになる。`sheetId` は触らない。日時は `numberValue`(シリアル値)と `numberFormat` で書き、自重の重量は `fields` マスクで空にする。
