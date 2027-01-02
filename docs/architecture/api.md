# 画面から見た使い方

画面のコードは `WorkoutRecorder` をどう呼ぶのか。 [入口へ戻る](README.md)

## Usage

画面が触るのは `WorkoutRecorder` だけ。反映、日付、ログイン状態を呼び出し側で調整する箇所がない。

```kotlin
// MainActivity。プロセス死と復元の受け皿は requestSync の1行
val recorder = WorkoutRecorder.get(this)
recorder.requestSync()
setContent { WorkoutTheme { MainNavigation(recorder) } }

// 入力画面。「今日」を渡さない。反映も依頼しない(saveSet が内部で依頼する)
class RecordViewModel(private val recorder: WorkoutRecorder, private val exerciseId: ExerciseId) : ViewModel() {
  val draft = MutableStateFlow<EntryDraft?>(null) // null は読み込み中。購読が切れても残るよう ViewModel に置く
  private val saveFailed = MutableStateFlow(false)
  val state = moleculeFlow(RecompositionMode.Immediate) {
    recordPresenter(recorder.todaySets(exerciseId), recorder.previous(exerciseId), draft, saveFailed)
  }.stateIn(viewModelScope, WhileSubscribed(5_000), RecordState.Initial)
  init { viewModelScope.launch { draft.value = recorder.firstDraft(exerciseId) } }
  fun save() { // 二度押しは saving フラグで防ぐ(省略)。draft は残す(FR-4, NFR-5)
    val entry = draft.value?.toEntry() ?: return
    viewModelScope.launch { // saveSet は内部で NonCancellable。画面を閉じてもコミットは走りきる
      try { recorder.saveSet(exerciseId, entry) } catch (e: SQLiteException) { saveFailed.value = true }
    }
  }
}
// 引数は Flow だけ。WorkoutRecorder も Room もなしで host テストできる
@Composable internal fun recordPresenter(
  todaySets: Flow<List<WorkoutSet>>, previous: Flow<Previous?>, draft: StateFlow<EntryDraft?>, saveFailed: StateFlow<Boolean>,
): RecordState {
  val sets by todaySets.collectAsState(emptyList())
  val last by previous.collectAsState(null)
  return RecordState(sets, last, draft.collectAsState().value, saveFailed.collectAsState().value)
}

// 今日のセット。編集モードは nullable 1個なので2行同時に編集できない(FR-7)
class TodaySetsViewModel(private val recorder: WorkoutRecorder) : ViewModel() {
  private val edit = MutableStateFlow<RowEdit?>(null)
  val state = moleculeFlow(RecompositionMode.Immediate) { todaySetsPresenter(recorder.todaySets(), edit) }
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

## 公開面の型

```kotlin
class WorkoutRecorder internal constructor(/* db, reconciler, clock, enqueueSync */) {
  companion object { fun get(context: Context): WorkoutRecorder = TODO() } // プロセスで1個。Worker も同じものを使う
  fun exercises(muscle: Muscle): Flow<List<ExerciseSummary>> = TODO()
  suspend fun addExercise(form: ExerciseForm): Either<NameInUse, Unit> = TODO()
  suspend fun updateExercise(id: ExerciseId, form: ExerciseForm): Either<NameInUse, Unit> = TODO()
  suspend fun deleteExercise(id: ExerciseId): Unit = TODO()
  fun todaySets(exerciseId: ExerciseId? = null): Flow<List<WorkoutSet>> = TODO() // 日付またぎはここで隠す
  fun exerciseToday(id: ExerciseId): Flow<ExerciseToday?> = TODO() // 記録中の通知が使う。削除した種目は null
  fun untilNextDay(): Duration = TODO()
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
@JvmInline value class Kg private constructor(val grams: Int) { // 0 より大きく小数点以下2桁まで。内部はグラムの整数で、10g 単位
  val text: String get() = TODO() // 末尾の 0 を除いた表記。`60`、`102.5`、`12.25`
  companion object { fun parse(text: String): Kg? = TODO(); fun ofGrams(grams: Int): Kg? = TODO() }
}
@JvmInline value class Reps private constructor(val value: Int) { companion object { fun of(value: Int): Reps? = TODO() } }
enum class LoadType { Load, Assist, Bodyweight } // 宣言順が「使える負荷種別の先頭」を決める
enum class Muscle(val label: String) { Chest("胸"), Back("背中") /* ほか GLOSSARY の11筋肉 */ }
sealed interface SetLoad { // 自重に重量を持たせる表現が存在しない
  val type: LoadType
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
data class ExerciseSummary(val exercise: Exercise, val previousDay: LocalDate?, val previousSetCount: Int)
data class ExerciseToday(val exercise: Exercise, val today: LocalDate, val sets: List<SetEntry>)
data class Previous(val day: LocalDate, val sets: List<SetEntry>)
data class SyncStatus(val pendingCount: Int, val needsLogin: Boolean, val failed: Boolean)
class ExerciseForm internal constructor(val name: String, val muscles: Set<Muscle>, val loadTypes: List<LoadType>)
data object NameInUse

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
