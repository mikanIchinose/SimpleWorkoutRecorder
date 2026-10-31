# 設計: 状態の照合(reconcile)

図で読む版は [Artifact](https://claude.ai/artifact/6rTCs6LLqXmtGtkZFKwegS) にある。この文書は実装の契約で、用語は [GLOSSARY.md](../GLOSSARY.md)、要件は [requirements.md](requirements.md) に従う。

## 1. Problem と要点
端末に保存したセットを、通信やログインの状態に関係なく失わず、シートへ重複なく届ける。難しいのは、応答が失われた追記、送信中の編集と削除、シートの行番号のずれ、復元で端末がシートより過去に戻ること、の4つだ。操作の列を再生する方式ではそれぞれに手当が要る。照合なら問いは1つで済む。「このセットの行は、シートで今どうあるべきか」。

- 正本はセットの表だけ。未反映は `version != syncedVersion` から導出する。操作ログ、送信中フラグ、シートの行番号は持たない。
- 反映処理は「未反映を取り出す → A列を読む → 純粋関数 `planWrite` で差分を出す → 原子的な `batchUpdate` を1回送る → 送った版で ack」の繰り返しだけ。どこで死んでも、最初からやり直せば収束する。
- モジュールは `app`(ソースなしの組み立て)、`app-core`(画面)、`recorder`(それ以外すべて)の3つ。Room、WorkManager、Google の型は `compile: private` で画面からコンパイル上見えない。

## 2. Usage(呼び出し側を先に)
画面が触るのは `WorkoutRecorder` だけ。反映、日付、ログイン状態を呼び出し側で調整する箇所がない。

```kotlin
// MainActivity。プロセス死と復元の受け皿は requestSync の1行
val recorder = WorkoutRecorder.get(this)
recorder.requestSync()
setContent { WorkoutTheme { MainNavigation(recorder) } }

// 入力画面。「今日」を渡さない。反映も依頼しない(saveSet が内部で依頼する)
class RecordViewModel(private val recorder: WorkoutRecorder, private val exerciseId: ExerciseId) : ViewModel() {
  val todaySets = recorder.todaySets(exerciseId).stateIn(viewModelScope, WhileSubscribed(5_000), emptyList())
  val previous = recorder.previous(exerciseId).stateIn(viewModelScope, WhileSubscribed(5_000), null)
  val draft = MutableStateFlow<EntryDraft?>(null) // null は読み込み中
  init { viewModelScope.launch { draft.value = recorder.firstDraft(exerciseId) } }
  fun save() { // 二度押しは saving フラグで防ぐ(省略)。draft は残す(FR-4, NFR-5)
    val entry = draft.value?.toEntry() ?: return
    viewModelScope.launch { // saveSet は内部で NonCancellable。画面を閉じてもコミットは走りきる
      try { recorder.saveSet(exerciseId, entry) } catch (e: SQLiteException) { saveFailed.value = true }
    }
  }
}

// 今日のセット。編集モードは nullable 1個なので2行同時に編集できない(FR-7)
class TodaySetsViewModel(private val recorder: WorkoutRecorder) : ViewModel() {
  private val edit = MutableStateFlow<RowEdit?>(null)
  val state = combine(recorder.todaySets(), edit) { sets, e -> TodaySetsState(sets, e?.visibleIn(sets)) }
    .stateIn(viewModelScope, WhileSubscribed(5_000), TodaySetsState(emptyList(), null))
  fun startEdit(set: WorkoutSet) { if (state.value.editing == null) edit.value = RowEdit.start(set) }
  fun update() {
    val e = state.value.editing ?: return
    val entry = e.draft.toEntry() ?: return
    viewModelScope.launch { recorder.updateSet(e.id, entry); edit.value = null }
  }
}

// ホーム。チップは未反映の件数と要ログインを示す。チップも歯車も設定を開くだけ
val status by recorder.syncStatus.collectAsStateWithLifecycle(SyncStatus(0, false, false))
AssistChip(label = { Text(status.label()) }, onClick = { backStack.add(Settings) })
IconButton(onClick = { backStack.add(Settings) }) { Icon(Icons.Rounded.Settings, "設定") }

// 設定。同意画面の結果は解釈せず、確認し直す
class SettingsViewModel(private val recorder: WorkoutRecorder) : ViewModel() {
  val login = MutableStateFlow<LoginState>(LoginState.Unknown)
  val logoutFailed = MutableStateFlow(false)
  fun refresh() { viewModelScope.launch { login.value = recorder.loginState() } }
  fun logout() { viewModelScope.launch { logoutFailed.value = !recorder.logout(); refresh() } }
}
val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { recorder.requestSync(); vm.refresh() }
val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName

// 反映の核。入出力だけでテストできる。A列の添字 i が i+1 行目
val write = planWrite(
  pending = listOf(live("x", version = 2), live("z", version = 1)),
  tombstones = setOf(y), // 反映済みも含む全削除印
  recordIdColumn = listOf("記録ID", x, y, x),
)
check(write == SheetWrite(overwrites = listOf(RowOverwrite(2, rowOf("x"))), deleteRows = listOf(4, 3), appends = listOf(rowOf("z"))))
```
## 3. Shape: モジュール設計
```mermaid
flowchart LR
  APP["app type application ソースなし"] --> UI
  subgraph core["app-core type library"]
    UI["ui Compose"] --> VM["ViewModel"]
  end
  VM --> F["WorkoutRecorder 公開面"]
  subgraph recorder["recorder type library"]
    F --> DB[("db Room")]
    F --> WM["sheet SyncWorker"]
    WM --> R["sheet Reconciler"]
    R --> DB
    R --> GW["sheet GoogleSheets"]
    GW --> AU["sheet GoogleAuth"]
  end
```
依存は `app → app-core → recorder` の一方向だけ。テンプレートの `app-core` は画面のモジュールとして残し、その空の `backup_rules.xml`、`data_extraction_rules.xml` は削除する。`app` のマニフェストは `allowBackup="true"` のままで、自動バックアップの対象は既定の全部とする(NFR-10)。

`recorder` の公開側は `WorkoutRecorder.kt`、`Model.kt`、`EntryDraft.kt`、`RowEdit.kt`、`ExerciseDraft.kt`。internal 側は `Clock.kt`、`db/WorkoutDatabase.kt`、`sheet/`(`SheetPlan.kt`, `Reconciler.kt`, `SheetGateway.kt`, `GoogleSheets.kt`, `GoogleAuth.kt`, `SyncWorker.kt`)。`app-core` は `MainActivity.kt`、`Navigation.kt`、`NavigationKeys.kt`、`theme/`、`ui/home`(BodyMap, SyncChip, 種目ボトムシート)、`ui/record`、`ui/today`、`ui/exercise`、`ui/settings`(`SettingsScreen.kt`, `Licenses.kt`)。

`// ponytail: ライセンスは手書きの静的リストで、名前とライセンス名だけ。oss-licenses-plugin は Gradle 用で Lightbuild に使えない。公開配布するなら全文を載せる`

| モジュール | 隠すもの | 公開面 |
|---|---|---|
| `app` | マニフェストの組み立て、パッケージング | なし(最終成果物) |
| `app-core` | 画面構成、人体の当たり判定、ナビゲーション | `MainActivity` |
| `recorder` | スキーマ、版の管理、照合の手順、WorkManager、HTTP、認証、日付の計算、シートの列形式 | `WorkoutRecorder`、値の型、入力の下書き(`EntryDraft`, `RowEdit`, `ExerciseDraft`) |

`recorder/lightbuild.yaml` の依存は `androidx.room:room-runtime:2.8.5`、`androidx.work:work-runtime-ktx:2.12.0`、`com.google.android.gms:play-services-auth:22.0.0` を既定の `compile: private` で持つ。`kotlinx-coroutines-core:1.10.2` だけ `compile: public`(Flow が公開面に出るため)。`kspProcessors` に `room-compiler:2.8.5`。`app-core` の依存に `//recorder` を足す。Compose 系は `app-core` に既にある。テストは `tests` の `test`(junit, coroutines-test)と `androidTest` に置く。

**なぜ3つか。** Lightbuild の `type: application` はソースを持たず `tests` も持てない(SKILL.md §3 で確認)ので、画面は library に置く。Kotlin の `internal` はモジュール単位なので、画面と同じモジュールに置くと DAO を呼べてしまう(importable internals)。この2つで3モジュールになる。

## 4. Shape: アーキテクチャ設計
### 4.1 層とデータの流れ
`Compose → 薄い ViewModel → WorkoutRecorder → Room`。反映はこの流れの外にあり、Room の状態だけを見る。呼び出しの連鎖は `WorkoutRecorder → DAO`、`SyncWorker → Reconciler → GoogleSheets` で、いずれも3ファイル以内。`saveSet` はコミットして作業を積んだら戻るので、反映を待たない(NFR-7)。

**画面。** ナビゲーションキーは `Home`、`Record(exerciseId)`、`TodaySets`、`ExerciseEdit(exerciseId?, muscle?)`、`Settings`、`Licenses`。種目のボトムシートは `Home` の中の状態。`BodyMap` は筋肉ごとの中心座標の表を持ち、タップを最も近い筋肉へ解決し(NFR-6)、筋肉ごとに semantics を付ける(NFR-8)。種目フォームでは正面と背面を並べて再利用する。

**書き手の分離(separate-before-serializing-shared-state)。** 利用者の操作は内容の列と `version`、`deleted` だけを書く。照合は `syncedVersion` と `sheetId` だけを書く。同じ列を2者が書かないので、送信中の編集に調停が要らない。未反映かどうかは読むときに2列を比べて決まる。

### 4.2 永続化スキーマ
```sql
CREATE TABLE exercise (
  id        INTEGER PRIMARY KEY AUTOINCREMENT,
  name      TEXT NOT NULL UNIQUE,   -- 使用中と削除済みを合わせて一意(FR-11)
  muscles   TEXT NOT NULL,          -- "Chest,Shoulder"。絞り込みはメモリで(100行未満)
  loadTypes TEXT NOT NULL,          -- "Load,Bodyweight"。LoadType の宣言順で保存する
  deleted   INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE workout_set (
  seq           INTEGER PRIMARY KEY AUTOINCREMENT,  -- 保存順(FR-5)。シートの書き出し順にも使う
  recordId      TEXT NOT NULL UNIQUE,               -- 記録ID。UUID
  exerciseId    INTEGER NOT NULL REFERENCES exercise(id) ON DELETE RESTRICT,
  exerciseName  TEXT NOT NULL,                      -- 保存時の種目名。以後変えない(FR-11)
  recordedAt    TEXT NOT NULL,                      -- 壁時計 "2026-10-31T10:24:05"。以後変えない
  loadType      TEXT NOT NULL,
  centiKg       INTEGER,                            -- 自重は NULL
  reps          INTEGER NOT NULL,
  version       INTEGER NOT NULL DEFAULT 1,         -- 内容または deleted を変えるたびに +1
  syncedVersion INTEGER NOT NULL DEFAULT 0,         -- シートへ反映済みの版。0 は未確認
  deleted       INTEGER NOT NULL DEFAULT 0          -- 削除印。シートの付け替えまで残す
);
CREATE INDEX set_by_exercise ON workout_set(exerciseId, recordedAt);
CREATE INDEX set_by_time ON workout_set(recordedAt);
CREATE TABLE sync_meta (id INTEGER PRIMARY KEY CHECK (id = 0), sheetId TEXT);
```
- 「シートに書くべき内容」はセットの列からの純粋な写像 `toSheetRow()` で求める。別に保存しない。
- 削除印は行の状態であり、操作ログではない。1セットに最大1つで、順序も履歴もない。反映後も残し、遅れて届いた行を次のパスで消せるようにする。
- `syncedVersion` を nullable にしないのは、`version != NULL` が SQL で真にならず未反映を取りこぼすから。
- `sheetId` を Room に置くのは、シートの付け替えと全セットのリセットを1トランザクションにするため(FR-17)。トークンとログイン状態は保存せず、`needsLogin` はパスごとに決まるメモリ上の値とする。
- `updateSet` は `version=version+1`、`deleteSet` は `deleted=1, version=version+1`。どちらも `WHERE recordId=:id AND deleted=0`。
- `addExercise` はトランザクションで同名を引き、なければ INSERT、削除済みなら同じ id で復活、使用中なら `NameInUse`。`updateExercise` は別の行に同名があれば `NameInUse`。`deleteExercise` は `deleted=1` のみ。初期データは `RoomDatabase.Callback.onCreate` で投入するので、復元した DB には走らない。

| 主なアクセス | SQL の要点 | 頻度 |
|---|---|---|
| 今日のセット | `deleted=0 AND recordedAt >= :day AND recordedAt < :next ORDER BY seq` | 画面を開くたび |
| 前回 | 同じ種目で `recordedAt < :today` の最大の日付 `substr(recordedAt,1,10)` の全行 | 入力画面 |
| 未反映の取り出し | `version != syncedVersion ORDER BY seq LIMIT 500` | パスごと |
| 未反映の件数 | `version != syncedVersion AND NOT (deleted=1 AND syncedVersion=0)` を Flow で | ホーム |
| 削除印の記録ID | `deleted=1` の `recordId` 全件 | パスごと |

`// ponytail: 未反映の判定は全行走査。10年分(7万行)でも数 ms の見込み。遅くなったら部分インデックスを足す`

### 4.3 公開面の型
```kotlin
class WorkoutRecorder internal constructor(/* db, reconciler, clock, enqueueSync */) {
  companion object { fun get(context: Context): WorkoutRecorder = TODO() } // プロセスで1個。Worker も同じものを使う
  fun exercises(muscle: Muscle): Flow<List<ExerciseSummary>> = TODO()
  suspend fun addExercise(form: ExerciseForm): ExerciseResult = TODO()
  suspend fun updateExercise(id: ExerciseId, form: ExerciseForm): ExerciseResult = TODO()
  suspend fun deleteExercise(id: ExerciseId): Unit = TODO()
  fun todaySets(exerciseId: ExerciseId? = null): Flow<List<WorkoutSet>> = TODO() // 日付またぎはここで隠す
  fun previous(exerciseId: ExerciseId): Flow<Previous?> = TODO()
  suspend fun firstDraft(exerciseId: ExerciseId): EntryDraft = TODO()
  // 3つとも withContext(NonCancellable) でコミットと反映の依頼を行う(NFR-3)。DB の失敗は SQLiteException で呼び出し側へ
  suspend fun saveSet(exerciseId: ExerciseId, entry: SetEntry): Unit = TODO()
  suspend fun updateSet(id: RecordId, entry: SetEntry): Unit = TODO()
  suspend fun deleteSet(id: RecordId): Unit = TODO()
  val syncStatus: Flow<SyncStatus> = TODO()
  fun requestSync(): Unit = TODO() // 何度呼んでもよい
  suspend fun loginState(): LoginState = TODO() // 毎回 Play Services に聞く。保存しない
  suspend fun logout(): Boolean = TODO() // false は取り消せなかった。成功なら needsLogin を立てる
}
sealed interface LoginState {
  data object LoggedIn : LoginState
  data class NeedsLogin(val consent: IntentSender) : LoginState
  data object Unknown : LoginState // 確認できない。ボタンを出さない
}

@JvmInline value class RecordId(val value: String)
@JvmInline value class ExerciseId(val value: Long)
@JvmInline value class Day(val iso: String) // "yyyy-MM-dd"
@JvmInline value class Kg private constructor(val centiKg: Int) { // 0 より大きく小数点以下2桁まで。±2.5 は整数の ±250
  companion object { fun parse(text: String): Kg? = TODO(); fun ofCenti(centiKg: Int): Kg? = TODO() }
}
@JvmInline value class Reps private constructor(val value: Int) { companion object { fun of(value: Int): Reps? = TODO() } }
enum class LoadType { Load, Assist, Bodyweight } // 宣言順が「使える負荷種別の先頭」を決める
enum class Muscle(val label: String) { Chest("胸"), Back("背中") /* ほか GLOSSARY の11筋肉 */ }
sealed interface SetLoad { // 自重に重量を持たせる表現が存在しない
  data class Load(val kg: Kg) : SetLoad
  data class Assist(val kg: Kg) : SetLoad
  data object Bodyweight : SetLoad
}
data class SetEntry(val load: SetLoad, val reps: Reps)
data class WorkoutSet( // GLOSSARY の Set。kotlin.collections.Set との衝突を避ける
  val id: RecordId, val exerciseId: ExerciseId, val exerciseName: String /* 保存時の種目名 */, val entry: SetEntry,
  val usableLoadTypes: List<LoadType> /* 今の種目の負荷種別(FR-11) */, val pending: Boolean /* 導出 */,
)
data class Exercise(val id: ExerciseId, val name: String, val muscles: Set<Muscle>, val loadTypes: List<LoadType>)
data class ExerciseSummary(val exercise: Exercise, val previousDay: Day?, val previousSetCount: Int)
data class Previous(val day: Day, val sets: List<SetEntry>)
data class SyncStatus(val pendingCount: Int, val needsLogin: Boolean, val failed: Boolean)
class ExerciseForm internal constructor(val name: String, val muscles: Set<Muscle>, val loadTypes: List<LoadType>)
sealed interface ExerciseResult { data object Ok : ExerciseResult; data object NameInUse : ExerciseResult }

// 入力の下書き。入力画面と行の編集で同じ規則を使う
data class EntryDraft(val usable: List<LoadType>, val loadType: LoadType, val kgText: String, val repsText: String) {
  fun toEntry(): SetEntry? = TODO() // 不正なら null。保存ボタンの有効、無効もこれで決める
  fun stepKg(direction: Int): EntryDraft = TODO()   // ±2.5。0 以下になるなら変えない
  fun stepReps(direction: Int): EntryDraft = TODO() // ±1。1 未満になるなら変えない
  companion object { fun from(latest: SetEntry?, usable: List<LoadType>): EntryDraft = TODO() } // FR-3
}
data class RowEdit(val id: RecordId, val draft: EntryDraft, val confirmingDelete: Boolean = false) {
  fun visibleIn(sets: List<WorkoutSet>): RowEdit? = TODO() // 行が一覧にないなら null(日付またぎ)
  companion object { fun start(set: WorkoutSet): RowEdit = TODO() }
}
data class ExerciseDraft(val name: String, val muscles: Set<Muscle>, val loadTypes: Set<LoadType>) {
  fun toForm(): ExerciseForm? = TODO() // 名前が空、筋肉なし、負荷種別なしは null(FR-10)
}
```
### 4.4 反映の内部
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
  suspend fun createSheet(): SheetId
  suspend fun readRecordIds(id: SheetId): List<String>   // シートがゴミ箱でも Missing
  suspend fun apply(id: SheetId, write: SheetWrite)      // 全部適用か、何も適用しないか
}
internal sealed class SheetFailure : Exception() {
  data object NeedsLogin : SheetFailure(); data object Missing : SheetFailure()
  data object Unavailable : SheetFailure(); data object Rejected : SheetFailure()
}
internal class GoogleAuth(context: Context) {
  suspend fun accessToken(): String = TODO()   // hasResolution なら NeedsLogin を投げる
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
**1回のパス(make-operations-idempotent)**
```text
sheetId = meta.sheetId ?: adoptNewSheet()        // FR-12。未反映0件でも作る。未ログインならここで NeedsLogin
loop:
  pending = dao.pending(limit = 500)             // 空ならネットワークに触らず Converged
  column  = sheets.readRecordIds(sheetId)        // 行番号はこの読み取りのたびに作り直す
  write   = planWrite(pending, dao.tombstoneIds(), column)
  if write が空でない: sheets.apply(sheetId, write)
  dao.ack(pending)                               // 2xx の後だけ。トランザクション
catch Missing → adoptNewSheet(); loop へ戻る  /  NeedsLogin, Unavailable, Rejected → 対応する結果を返す

adoptNewSheet: createSheet(ヘッダー込み) のあと、1トランザクションで
  meta.sheetId を更新 / DELETE WHERE deleted=1 / UPDATE SET syncedVersion=0
```
**`planWrite` の規則**
1. A列のうち UUID 形式の値だけを `記録ID → 行番号のリスト` にする。ヘッダー、空欄、手入力の値は扱わない。
2. 同じ UUID が複数行あれば、最初の行以外を削除する。
3. 生きている未反映は、最初の行があれば上書き、なければ追記。削除印は未反映かどうかを問わず全行を削除し、行がなければ何もしない。
4. 未反映にも削除印にもない UUID は重複の除去以外で触らない。復元前のセットの行を消さないため(NFR-10)。
5. 適用順は `上書き → 行削除(降順)→ 追記`。上書きは読み取り時の行番号のまま有効で、削除は互いにずれない。

**ack(版で確定する)。** `UPDATE ... SET syncedVersion=:sent WHERE recordId=:id AND syncedVersion<:sent`。生きているセットも削除印も同じ。送信中に編集されていれば未反映のまま残る。

**反映の起動。** `enqueueUniqueWork("sync", APPEND_OR_REPLACE, OneTimeWork<SyncWorker>)`、制約は `CONNECTED`、バックオフは LINEAR 30秒。一意のチェーンが「同時に1パス」を保証するので Mutex は持たない。起動元は `saveSet`、`updateSet`、`deleteSet`、アプリ起動、ログインからの復帰の5箇所で、全部 `requestSync` を通る(アプリ起動中は既定の GreedyScheduler ですぐ走る)。

### 4.5 Sheets と認証の境界
検証境界はここ(boundary-discipline)。外から来た JSON と HTTP 状態はここで `List<String>` と `SheetFailure` に変わり、内側へ出ない。HTTP は `HttpURLConnection` と標準の `org.json`、接続15秒、読み取り180秒(諦めた書き込みが後から届く窓を減らす)。`INTERNET` 権限は `recorder` のマニフェストに置く。

| 用途 | API | 要点 |
|---|---|---|
| シート作成(FR-12, 17) | `spreadsheets.create` | タブ1つ(`sheetId=0`)、ヘッダー行込み |
| A列の読み取り | `values:batchGetByDataFilter`(`gridRange` で `sheetId=0` の A列、`majorDimension=COLUMNS`) | 書き込みと同じタブを id で指す。タブの並べ替えや改名で食い違わない |
| ゴミ箱の確認 | Drive `files.get?fields=trashed` | 読み取りの前に毎回。ゴミ箱内も API で読み書きできるという報告があるため |
| 書き込み | `spreadsheets.batchUpdate`(1回) | `UpdateCells`, `DeleteDimension`, `AppendCells` を1リクエストに。公式仕様で全適用か全不適用、かつ指定順 |

| 応答 | 変換 | 処理 |
|---|---|---|
| Drive 404、`trashed=true`、Sheets 404 | `Missing` | 新シートへ付け替えて全書き出し(FR-17) |
| 401 | `clearToken` して1回だけ再取得。だめなら `NeedsLogin` | 再試行しない。チップで知らせ、ログインは設定画面で行う |
| `authorize` が `hasResolution` | `NeedsLogin` | 同上 |
| IOException、タイムアウト、429、5xx、403 の `rateLimitExceeded` と `userRateLimitExceeded` | `Unavailable` | WorkManager が再試行 |
| 400、それ以外の 403 | `Rejected` | 再試行しない。`failed` でチップにエラーを出す。次の依頼で再度試す |

認証は `Identity.getAuthorizationClient(context).authorize(...)`、スコープは `drive.file` のみ(NFR-9)。トークンは保存せず毎回 Play Services に聞く。ログアウトは `revokeAccess(RevokeAccessRequest)` で、許可とキャッシュ済みトークンを消す。ログアウトの状態を別に持たず、次の `authorize` が `hasResolution` を返すことで要ログインになる。`sheetId` は触らない。日時は `numberValue`(シリアル値)と `numberFormat` で書き、自重の重量は `fields` マスクで空にする。

### 4.6 DI と時刻
- DI は手書き。`WorkoutRecorder.get(context)` が全部を組み立てる。ViewModel へは `viewModelFactory` で引数として渡す。テストは `internal constructor` に本物の Room、`FakeSheet`、固定時計を渡す。継ぎ目は `SheetGateway` だけで、Room は本物なので SQL の意味もテストできる。
- `java.time` は使わない(minSdk 24 で、Lightbuild に desugaring の手段が文書化されていない)。`Clock(nowMillis: () -> Long)` の1クラスが `SimpleDateFormat` と `Calendar` で文字列と残り時間を作る。
- 「今日」は `flow { while (true) { emit(clock.today()); delay(clock.millisToNextDay()) } }.distinctUntilChanged()` を `flatMapLatest` で各クエリにつなぐ。スリープで `delay` が遅れても、画面に戻ると `WhileSubscribed` の再購読で評価し直す。

## 5. Shape: ステートマシン
### 5.1 入力画面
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
### 5.2 今日のセット行の編集モード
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

### 5.3 種目フォーム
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
### 5.4 ログイン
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
  LoggingOut --> NeedsLogin : revokeAccess 成功
  LoggingOut --> LoggedIn : 失敗 エラーを表示
  NeedsLogin --> Consent : 設定でログインをタップ
  NeedsLogin --> LoggedIn : 次のパスが通る
  Consent --> Unknown : 戻る 結果は解釈せず確認し直す
```

### 5.5 1セットの反映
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

### 5.6 反映処理全体
```mermaid
stateDiagram-v2
  state "待機" as Queued
  state "収束" as Converged
  state "要ログインで停止" as Blocked
  state "再試行待ち" as Backoff
  state "エラー表示で停止" as Failed
  state "1回のパス" as Pass {
    state "シート作成と付け替え" as Adopt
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
### 5.7 常に成り立つ不変条件
1. 未反映はセットの列からの導出だけで決まる。独立したキュー、件数、フラグ、「送信中」の状態はないので、プロセス死で取り残されるものがない。
2. `0 ≤ syncedVersion ≤ version`。`syncedVersion` は単調増加で、シートの付け替えのときだけ 0 に戻る。
3. シートの行番号は永続化しない。1回の読み取りとそれに続く1回の `batchUpdate` の間だけ有効。
4. `syncedVersion` と `sheetId` の書き手は照合だけ。内容と `version`、`deleted` の書き手は利用者の操作だけ。
5. ack は `batchUpdate` の 2xx の後にだけ行い、送った版を使う。今の版は読まない。
6. `exerciseName` と `recordedAt` は INSERT 後に変わらない。
7. 削除印は生きた状態に戻らず、版も凍結される。消えるのはシートの付け替え時だけ。
8. 種目の行は物理削除しない。`name` は削除済みを含めて一意。
9. 照合が触るシートの行は、未反映の記録ID、削除印の記録ID、重複した UUID の行だけ。不明な ID、空欄、手入力の行には触らない。
10. 同時に走るパスは1つ。編集モードの行は最大1つ(`RowEdit?`)で、今の一覧にある行だけ。
11. 自重のセットは重量を持たず(型)、シートの重量は空欄。トークンは端末に保存しない。

## 6. 場面トレース
| 場面 | 流れ | 結果 |
|---|---|---|
| **シートへの追記がタイムアウトしたが実は成功していた(NFR-4)** | パス1: A列に X なし → 追記を送信 → 読み取りタイムアウト → `Unavailable`、ack しない。30秒以上後のパス2: A列に X を r 行目で見つける → `planWrite` は追記でなく上書き(r) → ack | X は1行。内容も同じ |
| 同上、書き込みがパス2の読み取りより後に届く | X が2行になる。次のパスで後の行を削除 | 次の保存で収束する |
| 同上、遅れた書き込みが新しい内容や行番号を追い越す | 諦めた書き込みが後から着くと、古い内容で上書きする、重複の除去で古い方の行が残る、または行番号のずれで隣のセットの行を消すことがある。Sheets に条件付き書き込みはない。全状態探索(`docs/reconcile-check.js delay`)で2種類の不一致として確認済み | `// ponytail:` 読み取りを180秒待った後でさらに遅れた場合のみ。そのセットを編集するか、シートをゴミ箱へ入れて FR-17 の全書き出しで直る |
| **送信中に編集** | v=2 を送信中に v=3 へ。ack は 2 で確定 → `3 != 2` なのでループが再び拾う → 上書き → ack(3) | シートは v=3。取りこぼしなし |
| **送信中に削除** | v=2 を送信中に削除印 v=3。ack は 2 → まだ未反映 → 行を見つけて削除 → ack(3) | 行は消える。一覧からは操作時点で消えている |
| **一度も反映していないセットを削除** | 物理削除せず削除印にする(タイムアウトした追記がシートにあるかもしれない)。一覧と件数からは即座に消える。次のパスで A列を読む: 行なし → 書き込まず ack、行あり → 削除して ack。削除印は残るので、追記が後から着いても次のパスで消える | 削除したセットの行は次のパスまでに消える(全状態探索で確認)。未ログインの間は無害に残り、ログイン時に消える |
| **反映済みセットの削除後に行番号がずれる(FR-16)** | 2行目 A、3行目 B、4行目 C。A を削除、C を編集 → 読み取りで A=2, C=4 → 上書き(4) → 削除(2) → C は3行目へ。次のパスで読み直す | 行番号を持たないので、ずれる対象がない。シート側で並べ替えても動く |
| **改名後に、改名前のセットを編集して再反映(FR-11)** | `exerciseName` は不変なので上書きは旧名のまま。編集で選べる負荷種別は今の種目のもの(`usableLoadTypes`)。今使えない負荷種別のセットは、下書きの時点で使える先頭に移る。キャンセルすれば変わらない | シートの種目名は旧名を保つ |
| **種目を削除して同名で追加(FR-9)** | `addExercise` が削除済みの同名を見つけ、同じ id で復活させ、筋肉と負荷種別をフォームの値にする | `前回` は `exerciseId` で引くので引き継がれる |
| **改名と前回** | id が変わらないので引き継がれる。使用中または削除済みの名前へは `NameInUse`。A→B の改名後に新しく A を作ると別の id で前回なし | シートで同じ名前に2種目分が混ざるのは許す |
| **恒久的に拒否される(タブを手で削除など)** | 400 → `Rejected` → Worker は success → `failed` でチップにエラー。保存は溜まる。次の保存か起動でもう一度試す | 無限に再試行しない。原因を直せば収束する |
| **ログイン切れ(FR-13)** | 401 → `clearToken` → 再取得で `hasResolution` → `NeedsLogin` → Worker は success(無駄に再試行しない)→ チップに表示。保存は通常どおり溜まる。チップから設定を開いてログイン → `requestSync` | 収束する |
| **ログアウト(FR-19)** | 設定でログアウト → `revokeAccess` → 成功なら `needsLogin` を立てる。セットと未反映はそのまま。通信なしなどの失敗ではエラーを出し、ログイン済みのまま。次の保存のパスは `hasResolution` で `NeedsLogin`。再ログイン → `requestSync`。元のシートに届かなければ `Missing` → FR-17 | セットを失わない。未反映0件で再起動するとチップは要ログインを出さないが、設定画面は正しく未ログインを示す |
| **シートが見つからない(FR-17)** | Drive 404 かゴミ箱 → `Missing` → 新シート作成 → トランザクションで `sheetId` 更新、削除印を物理削除、全セットの `syncedVersion=0` → `seq` 順に500件ずつ書き出し | 手で消した場合も別アカウントでログインした場合も同じ道を通る |
| **全書き出しの途中で中断** | 500件ごとに原子的な `batchUpdate` と ack。ack 済みは終わり、不明な塊は再読み取りで上書きになる | 重複せず続きから再開。作成自体のタイムアウトは空のシートを孤児にして残す(`// ponytail:` 害なし) |
| **保存直後にプロセスが死ぬ(NFR-3)** | コミット前: 画面にも出ていない。コミット後 enqueue 前: 未反映のまま、次回起動の `requestSync` で拾う。送信中: WorkManager が再実行し読み直す。書き込み後 ack 前: 上書きになって ack | セットは失われず重複もしない |
| **自動バックアップで別端末に復元(NFR-10)** | 記録IDが UUID なので、バックアップ後にシートへ出た行と衝突しない。不明な ID の行には触らない。バックアップ時点の未反映は上書きで冪等。トークンなし → `NeedsLogin`。WorkManager の DB は `no_backup` で復元されないが起動時の `requestSync` が拾う。シートにアクセスできなければ Drive 404 → `Missing` → FR-17 の道で端末の全セットを新シートへ | シートの行は失わない(古いシートも残る)。バックアップ後に編集された行は、アプリでまた編集するまでシートが新しいまま |
| **23:59 に開いたままの画面が日付をまたぐ** | `today` が変わり、今日のセットは空、ボタンは「1セット目を保存」、前回は昨日に。下書きは残す(FR-3 は開いたときだけ)。`recordedAt` はコミット時に採るので 00:10 の保存は新しい日。編集中の行は一覧から消えて編集モードも消え、下書きは捨てる | 暦日の前提どおり。`recordedAt` は壁時計で固定なのでタイムゾーンをまたいでも日付が動かない |

## 7. 振る舞い(Given/When/Then)
層: **H** = `recorder` のホスト JVM テスト(純粋関数)、**D** = `recorder` の androidTest(本物の Room と `FakeSheet`)、**M** = 実機の手動確認。画面は自動テストを置かない(必要になったら `type: test` モジュールを足す)。最初に動かすのは B21 と B23。

| ID | 要件 | Given | When | Then | 層 |
|---|---|---|---|---|---|
| B1 | FR-2, 10 | ベンチプレスが胸と上腕三頭筋に属す | `exercises(胸)` と `exercises(上腕三頭筋)` | 同じ id が返る | D |
| B2 | FR-3, NFR-5 | 最新のセットが 負荷 60kg × 8、今は使えない負荷種別、またはセットなし | `EntryDraft.from` | 順に同じ値、使える負荷種別の先頭、`toEntry` が値を返す(3タップで保存できる) | H |
| B3 | FR-5, 6 | 3日前に3セット、昨日に2セット、今日に1セット | `todaySets`、`previous` | 今日は `seq` 順(番号は添字+1 で保存しない)。前回は昨日の2セットだけ。昨日分を全部削除すると3日前の分 | D |
| B4 | FR-7 | A 行を編集中 | `visibleIn` に A のない一覧 | null | H |
| B5 | 入力制約 | `"0"`, `"-1"`, `"12.345"`, `"12.25"`。2.5kg と 100kg | `Kg.parse`。`stepKg(-1)`, `stepKg(+1)` | 順に null, null, null, 値。2.5 のまま、102.5 | H |
| B6 | 入力制約 | 自重のセット | `toSheetRow` と書き出し | 重量のセルが空 | H, M |
| B7 | FR-8 | 初回起動 | DB を開く | 初期データの種目がそろう | D |
| B8 | FR-9 | 種目 X にセットとシートの行、前回がある | 削除して同名で追加 | 削除で一覧から消えるがセットと行は残る。追加で同じ id、前回を引き継ぐ、フォームの負荷種別になる | D |
| B9 | FR-10 | 筋肉なし、負荷種別なし、名前が空 | `toForm` | null | H |
| B10 | FR-11 | 種目 A のセットが反映済み | B に改名して、そのセットを編集 | シートの行は旧名 A のまま数値だけ更新。前回も引き継ぐ | D |
| B11 | FR-11 | 使用中の名前と削除済みの名前 | 改名 | `NameInUse` | D |
| B12 | FR-11 | 負荷のセット、種目を自重のみに変更 | `RowEdit.start` | 自重が選ばれ、選択肢も自重のみ | H |
| B13 | FR-12 | ログイン済みで `sheetId` なし、未反映0件 | パス | シート作成、ヘッダー1行 | D |
| B14 | FR-13 | 未ログインで3セット保存 | パス | `NeedsLogin`、3件のまま。ログイン後のパスで3行 | D |
| B15 | FR-14 | 書き込みが通信エラー | パス | `Unavailable`、未反映のまま。次のパスで収束 | D |
| B16 | FR-15 | 新規1、編集1、反映済みの削除1、未反映の削除1 | `syncStatus` | 件数は3 | D |
| B17 | FR-16 | 反映済みの2つの離れた行 | 削除と編集を同じパスで | 正しい行に効き、ほかの行は不変 | H, D |
| B18 | FR-16 | FakeSheet の適用中に編集、または削除 | パス | 最終的に新しい値、または行なし。未反映0 | D |
| B19 | FR-16 | 未反映のセットを削除、シートに行なし。その後、その行が遅れて届く | パスを2回 | 1回目は読むだけで書かず未反映0。2回目(別のセットの保存で起動)で行を消す | D |
| B20 | FR-17 | シートが消えた、またはゴミ箱。全書き出しの途中で例外 | パスを再度 | 新シートに全セットが `seq` 順で重複なくそろう。削除印は書かない | D |
| B21 | NFR-4 | FakeSheet が適用してから例外(タイムアウト後の成功) | パスを2回 | 行は1つ | D |
| B22 | NFR-4 | FakeSheet の適用が次の読み取りの後に届く | パス、別のセットを保存してパス | そのセットの行は1つ | D |
| B23 | NFR-4, 10 | A列に手入力の値、空欄、不明な UUID | `planWrite` | どれにも触らない | H |
| B24 | NFR-3 | `saveSet` が戻った | DB を閉じて開き直す | セットがある | D |
| B25 | NFR-7 | 遅い FakeSheet | `saveSet` | シートを呼ばず戻る。依頼は1回 | D |
| B26 | NFR-10 | 復元相当: DB を古い状態に戻し、シートに新しい行 | パス | 新しい行に触らず、未反映だけ収束 | D |
| B27 | 前提 | 固定時計で 23:59 に購読 | 仮想時間で2分進める | `todaySets` が空に変わり `previous` が昨日になる | D |
| B29 | FR-14 | FakeSheet が `Rejected` | パス | `failed=true`、未反映のまま、再試行しない。次のパスが通れば `failed=false` | D |
| B30 | NFR-3 | `saveSet` の途中で呼び出し元のスコープを取り消す | 待つ | コミットされ、反映が依頼されている | D |
| B31 | NFR-4 | 全状態探索 | `node docs/reconcile-check.js` | 遅延着信なしで不一致0 | H |
| B28 | FR-1, 4, 14, NFR-2, 5, 6, 8, 9 | 実機 | 人体の切替とタップ、保存後の留まり、機内モードでの全操作と解除後の再送、3タップと1タップ、48dp、TalkBack、同意画面のスコープ | すべて要件どおり | M |
| B32 | FR-18, 19 | 未ログインで未反映あり | ホームの歯車かチップ → 設定 → ログイン → 同意 | ログイン済みの表示になり、未反映が反映される | M |
| B33 | FR-19 | ログイン済みでセットあり | ログアウト → 保存 | セットは残り、チップは要ログイン。再ログインで反映される | M |
| B34 | FR-19 | ログイン済みで通信なし | ログアウト | エラーを表示し、ログイン済みのまま | M |
| B35 | FR-20 | 設定画面 | 開く、ライセンスをタップ | `versionName` とライセンスの一覧を表示 | M |

## 8. Tradeoffs accepted
- パスごとに A列を読む往復を受け入れ、行の対応表を持たずに済ませる。
- 遅れて届く書き込みが古い内容で上書きする、または隣の行を消す狭い窓を受け入れ、リースや条件付き書き込みの代用品を作らずに済ませる。
- 削除印を物理削除せず残す(記録は年に数百件の見込み)ことを受け入れ、遅れて届いた行を消せるようにする。
- 依存3つ(Room、WorkManager、Play Services auth)を受け入れ、スケジューリングと SQL とトークン管理を自作しない。
- 画面に自動テストがないのを受け入れ、判断は `recorder` の純粋関数に寄せて画面を薄くする。
- オフラインの間チェーンに作業が溜まるのを受け入れる。収束後の作業は通信せず終わるので、単一実行と「最後の保存の取りこぼしなし」を一意のチェーン1行で得る。再試行中は新しい保存も同じ待ちの後ろに並ぶ(障害が長引くと待ちも伸びる)。

## 9. 検討して捨てた案(Alternatives considered)
| 案 | 捨てた理由 |
|---|---|
| 操作ログ(outbox) | 順序と畳み込みと再送の規則がキューの外へ漏れる。未反映の件数を別に定義する必要があり、正本が2つになる。本候補の方向性に反する |
| `dirty` フラグ | 送信中の編集で ack がフラグを落とし、更新を失う |
| シートの行番号を保存 | 他の行の削除や手での並べ替えで壊れる。必要なのは記録IDだけ |
| A〜F列を読んで全項目を比較 | シートの手修正を毎回上書きする。「同じセットを編集したら上書き」の前提に反する |
| シート全体を端末の状態に収束 | 手で消した行が復活し、不明な ID を消すと復元で古いセットの行を失う(NFR-10) |
| 書き込みを `values.append` などに分ける | 途中で失敗すると部分的な状態が生まれ、ack の判定が複雑になる。1回の `batchUpdate` なら原子的 |
| 未反映セットの削除は物理削除 | タイムアウトした追記が着いていると、シートに消せない行が残る |
| フォアグラウンドだけで再送、JobScheduler 直接 | ジムでアプリを閉じると次の起動まで届かない。接続待ち、バックオフ、単一実行の手書きが増える |
| `REPLACE` / `KEEP` | `REPLACE` は実行中のパスを中断して遅延着信を増やす。`KEEP` は実行中の最後に来た依頼を落とす |
| Google API クライアント、Hilt / Koin | 4エンドポイントと組み立て対象1つに対して重い |
| 種目名を外部キーにする | 改名で前回を失う。FR-11 により名前の書き換えもできない |
| 自動採番の記録ID | 復元後に別のセットへ同じ ID を振り、シートの行を上書きする |
| エポックミリ秒 + 日付キー | 2列をそろえて持つことになり、タイムゾーンで日時の表示が動く |
| `app` に画面を置く2モジュール | Lightbuild の `type: application` はソースを持てない |
| 空の `app` + 全部入りの core | `internal` の境界がなくなり画面から DAO を呼べる |
| 重複を見つけたら未反映に戻す | 探索で確かめると古い内容の窓の1経路しか塞げない。不変条件2を崩す割に合わない |
| 4モジュール以上、ストアの interface | 3つで依存の隔離は足りる。ストアは実装が1つで、Room を本物でテストすれば足りる |

## 10. 決定事項とリスク
**決定事項**
1. セットがない種目の初期値は 20kg × 10回(要件の入力の制約に記載)。
2. ログインとログアウトの入口は設定画面。ホームの歯車とチップから開く(FR-18, 19)。デザインは 01b、10、10b、11。
3. A→B と改名した後に新しい A を作ると、シートで同じ「A」に2種目分が混ざるのを許す。
4. シートで手で消した行は、そのセットを編集すると末尾に追記されるのを許す(未到達の追記と区別できない)。
5. 未反映は「シートへの反映が済んでいない変更がある状態」として扱う(FR-15, 16)。GLOSSARY の定義「まだシートへ書き出されていない」より広く、GLOSSARY は未編集。
6. 今日のセットの種目名は保存時の名前(シートと一致)。入力画面の「今日のセット」はその種目だけで、行の編集は 07 の画面だけ。
7. シートのタブを手で削除した場合は全書き出しにせず、`Rejected` としてチップにエラーを出す。
8. 画面の自動テストは置かない。要るようになったら `type: test` モジュール(`testedTarget: //app`)を足す。
9. セットの削除ではシートの行を消す。空にする案は遅延時の行の消失を防げる(`node docs/reconcile-check.js delay blank`)が、分析に空行が混ざる。
10. FR-3 の「直近」は編集せず、設計では「最新のセット」と書く。

**実機で確かめること**

11. `UpdateCells` の `fields` マスクで自重の重量セルが空になるか? ゴミ箱のシートを Sheets API がどう扱うか? `AppendCells` が末尾の空行をどう扱うか?
12. Worker からアプリの Context で `authorize` を呼べるか? 復元後の同じアカウントで `drive.file` の許可が続くか?
13. OAuth の公開ステータスが Testing だと7日でログインが切れる可能性がある。`drive.file` と Android の認可で実際に起きるか? 起きるなら Google Cloud の同意画面を In production にするか?
14. `recorder` の Room テスト(D 層)は androidTest で動く。host で Room が動くかは未確認。`play-services-auth:22.0.0` の版はローカルキャッシュになく未確認。
15. 見出し行の固定、最後のデータ行の削除で 400 にならないか? Google Cloud の Android クライアント(パッケージ名と SHA-1)、Sheets と Drive の API 有効化は実装前に本人の作業が要る。
16. Room は 2.8.5 と 3.0.3 がどちらも安定版で、本案は追加の依存(`SQLiteDriver`)が要らない 2.8.5 を置く。Kotlin 2.3.20 と Lightbuild の KSP で通るか? `room-ktx` なしで Flow の DAO が通るか? 3.0.3 への移行は `db/` の中に閉じるか?
17. `RevokeAccessRequest` に渡す `Account` は公式の例に入手元の記載がない。`AuthorizationResult.toGoogleSignInAccount()?.account` で取れる想定。取れなければ `logout()` は false を返す。
18. `revokeAccess` の後に再度ログインしたとき、`drive.file` で元のシートに届くか? 届かなければ `Missing` → FR-17 の全書き出しで新しいシートへ移る。

**赤旗の自己点検。** 残るのは shallow な `deleteExercise` などの素通しで、Room を隠すために受け入れる。深さは `todaySets` の日付処理と反映側にある。hand-synced list になりうる `Muscle` と人体の座標表は網羅的な `when` で書き、足し忘れをコンパイルエラーにする(encode-lessons-in-structure)。split ownership は不変条件4、two ways は `requestSync` の一本化、importable internals は `compile: private` で防ぐ。

## 11. Next implementation step
`planWrite` と `Reconciler` を Room と `FakeSheet` で作り、タイムアウト後の成功(B21)を最初に通してから画面に進む。

## 12. Synthesis decision
- **土台**: 候補 A(照合方式)。判定役の採点は A 23点、B 17点。B の送信箱と3モジュール分割より、未反映の正本が1つで済む点を取った。
- **B から移植**: `NonCancellable` の書き込み、保存失敗の遷移、恒久的な失敗の分離(`Rejected` と `Failed`)。
- **合成で変更**: 3モジュール化(Lightbuild の制約)、削除印を残す、読み取り180秒。削除印の変更は全状態探索で遅延時の不一致を5種類から2種類へ減らした結果による。
- **runner**: 候補 A は claude-opus-5-5 xhigh、候補 B はセッションのモデル。既定の grok は使えず代替した。
