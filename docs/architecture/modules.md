# モジュールと層

どのコードをどこに置き、何を隠すのか。 [入口へ戻る](README.md)

## モジュール

```mermaid
flowchart LR
  APP["app/release, app/dev type application ソースなし"] --> NAV["app/core 起動と画面遷移"]
  NAV --> UI
  NAV --> W["feature/widget Glance"]
  subgraph feature["feature/home, record, today, exercise, settings"]
    UI["ui Compose"] --> VM["ViewModel + Presenter"]
    UI --> N["record 記録中の通知"]
  end
  NAV --> N
  N --> F
  VM --> F["WorkoutRecorder 公開面"]
  UI --> C["core/components 人体図、入力の部品"]
  UI --> M
  NAV --> M
  C --> DS["core/designsystem 色、書体、テーマ"]
  C --> M["core/model 値の型、入力の規則"]
  W --> DS
  W --> M
  W --> F
  F --> M
  CAT["app/catalog type application ソースなし"] --> CON["design/concepts デザインの試作"]
  CON --> C
  CON --> DS
  CON --> M
  subgraph recorder["core/recorder type library"]
    F --> DB[("db Room")]
    F --> WM["sheet SyncWorker"]
    WM --> R["sheet Reconciler"]
    R --> DB
    R --> GW["sheet GoogleSheets"]
    GW --> AU["sheet GoogleAuth"]
  end
```
依存は `app/release`(と `app/dev`)`→ app/core → feature/* → core/components → core/designsystem、core/model` と、`feature/* → core/recorder → core/model` の一方向だけ。`app/core` は `core/designsystem`、`core/model`、`core/recorder` も直接使い、`feature/*` は `core/designsystem` と、必要なら `core/model` も直接使う。`feature/widget` は `core/components` を使わない。`feature/*` どうしは参照しない。`core/*` と `feature/*` から `app/*` や `feature/*` を参照すると、CI の `Build and unit test` が失敗する。`core/components` は `core/recorder` を参照しない。カタログアプリは `app/catalog → design/concepts → core/components、core/designsystem、core/model` で、`app/core`、`feature/*`、`core/recorder` を参照しない。`app/core` を参照すると本体の起動画面が入り、`scripts/catalog.sh` の検査が失敗する。`feature/*` や `core/recorder` を参照すると `INTERNET` の権限が入る。逆に本体の `app/*` から `design/concepts` を参照しても、CI の `Build and unit test` が失敗する。モジュールへの依存は `compile: public` にしない。`core/model` の型を使うモジュールは、`core/recorder` を通さず `core/model` に直接依存する。`app/core` は起動と画面遷移のモジュールで、テンプレートにあった空の `backup_rules.xml`、`data_extraction_rules.xml` は削除する。`app/release` と `app/dev` のマニフェストは `allowBackup="true"` のままで、自動バックアップの対象は既定の全部とする(NFR-10)。

`core/recorder` の公開側は `WorkoutRecorder.kt`。internal 側は `WallClock.kt`、`db/WorkoutDatabase.kt`、`sheet/`(`SheetPlan.kt`, `Reconciler.kt`, `SheetGateway.kt`, `GoogleSheets.kt`, `GoogleAuth.kt`, `SyncWorker.kt`)。`app/core` は `WorkoutApplication.kt`、`MainActivity.kt`、`Navigation.kt`、`NavigationKeys.kt` と、アイコンなどのリソース。画面は `feature/home`(SyncChip, 種目ボトムシート)、`feature/record`、`feature/today`、`feature/exercise`、`feature/settings`(`SettingsScreen.kt`, `Licenses.kt`)に、ViewModel と一緒に置く。記録中の通知も `feature/record` に置く(`LiveRecording.kt`, `RecordingContent.kt`, `RecordingNotification.kt`, `LiveRecordingReceiver.kt`, `NotificationPermission.kt`)。`feature/widget` は `WorkoutWidget.kt`、`WidgetContent.kt`、`CalendarBitmap.kt` と receiver の宣言、`core/designsystem` は `theme/`(`Color.kt`, `Type.kt`, `Theme.kt`)とテーマのリソース。`core/components` は `ui/EntryControls.kt` と `ui/home/BodyMap.kt`、`core/model` は `Model.kt`、`EntryDraft.kt`、`RowEdit.kt`、`ExerciseDraft.kt`。どちらも移す前のパッケージ名のままで、`core/model` の型は `com.github.mikan.workout.recorder` にある。

ウィジェットの receiver の完全な名前 `com.github.mikan.workout.widget.WorkoutWidgetReceiver` は変えない。変えると、置いてあるウィジェットがホーム画面から消える。`feature/widget` と `feature/record` は `MainActivity` を参照できないので名前で指し、`app/core` の `MainActivityNameTest` で一致を確かめる。

`// ponytail: ライセンスは手書きの静的リストで、名前とライセンス名だけ。oss-licenses-plugin は Gradle 用で Lightbuild に使えない。公開配布するなら全文を載せる`

| モジュール | 隠すもの | 公開面 |
|---|---|---|
| `app/release`、`app/dev` | マニフェストの組み立て、パッケージング。`app/dev` は debug 用で、パッケージ名が `.debug` で終わる | なし(最終成果物) |
| `app/core` | 画面遷移、ViewModel の組み立て、記録中の通知の再開 | `MainActivity`、`WorkoutApplication` |
| `feature/home`、`feature/record`、`feature/today`、`feature/exercise`、`feature/settings` | 画面の構成と状態の組み立て。`feature/record` は、記録中の通知と許可の求め方も | 画面の Composable と ViewModel。`feature/record` は `LiveRecording`、`RECORDING_ACTIVITY`、`recordingExerciseId` も |
| `feature/widget` | Glance、カレンダーの描画、receiver の宣言 | `updateWorkoutWidgets`、`MAIN_ACTIVITY` |
| `core/components` | 人体の描画と当たり判定 | `BodyMap`、`EntryControls.kt` の部品と表示名 |
| `core/designsystem` | フォントの証明書、テーマのリソース | `WorkoutTheme`、`Typography`、フォント、配色 |
| `core/model` | 入力の検証と増減の規則 | 値の型、入力の下書き(`EntryDraft`, `RowEdit`, `ExerciseDraft`) |
| `core/testing` | なし | host テストで `android.jar` の代わりに使う `android.os.Trace` と `android.util.Log`。`tests` の `test` からだけ参照し、アプリには入れない |
| `app/catalog` | カタログアプリのパッケージング。パッケージ名は `com.github.mikan.workout.catalog` で、本体と並べて入れられる | なし(最終成果物) |
| `design/concepts` | 試作の一覧と中身、カタログ専用のアイコン | なし(起動画面 `CatalogActivity` だけ) |
| `core/recorder` | スキーマ、版の管理、照合の手順、WorkManager、HTTP、認証、日付の計算、シートの列形式 | `WorkoutRecorder` |

`core/recorder/lightbuild.yaml` の依存は `androidx.room3:room3-runtime:3.0.3`、`androidx.sqlite:sqlite-framework:2.7.1`、`androidx.work:work-runtime-ktx:2.12.0`、`com.google.android.gms:play-services-auth:22.0.0` を既定の `compile: private` で持つ。`kotlinx-coroutines-core:1.11.0`、`io.arrow-kt:arrow-core:2.4.0`、`kotlinx-datetime:0.9.1` は `compile: public`(Flow、Either、LocalDate が公開面に出るため)。`kspProcessors` に `room3-compiler:3.0.3`。`molecule-runtime:2.3.0` は、Presenter のある `feature/home`、`feature/record`、`feature/today`、`feature/exercise` に書く。版と理由は [tech-stack.md](tech-stack.md) にある。テストは `tests` の `test`(kotlin-test, kotlin-test-junit, junit, coroutines-test)と `androidTest`(kotlin-test, kotlin-test-junit, androidx.test)に置く。

**なぜ分けるか。** Lightbuild の `type: application` はソースを持たず `tests` も持てない(SKILL.md §3 で確認)ので、画面は library に置く。Kotlin の `internal` はモジュール単位なので、画面と同じモジュールに置くと DAO を呼べてしまう(importable internals)。この2つで、組み立て、画面、`core/recorder` に分かれる。`core/designsystem` は、本体、ウィジェット、デザインのカタログアプリが同じ色と書体を使うために分ける。`core/components` と `core/model` は、部品を使うだけで DB や通信まで付いてくるのを防ぐために分ける。画面とウィジェットは、互いに参照できないよう1つずつ分ける。画面をまたぐ移動は `app/core` だけが知り、各画面は `onOpenRecord` のような関数を受け取る。`app/` には起動と組み立て、`core/` には複数のモジュールが使うもの、`feature/` には画面やウィジェットを1つずつ、`design/` には本体に入れないデザインの試作を置く。APK の名前にはモジュールのパスの末尾だけが使われる(`app/release` なら `release-release.apk`)ので、末尾の名前は重ねない。

## 層とデータの流れ

`Compose → 薄い ViewModel(状態は molecule の Presenter が組み立てる)→ WorkoutRecorder → Room`。反映はこの流れの外にあり、Room の状態だけを見る。呼び出しの連鎖は `WorkoutRecorder → DAO`、`SyncWorker → Reconciler → GoogleSheets` で、いずれも3ファイル以内。`saveSet` はコミットして作業を積んだら戻るので、反映を待たない(NFR-7)。

**画面。** ナビゲーションキーは `Home`、`Record(exerciseId)`、`TodaySets`、`ExerciseEdit(exerciseId?, muscle?)`、`Settings`、`Licenses`。種目のボトムシートは `Home` の中の状態。`BodyMap` は筋肉ごとの中心座標の表を持ち、タップを最も近い筋肉へ解決し(NFR-6)、筋肉ごとに semantics を付ける(NFR-8)。種目フォームでは正面と背面を並べて再利用する。

**記録中の通知。** `LiveRecording` がプロセスに1つあり、`exerciseToday` を購読して通知を更新する。画面ではなくプロセスが持つので、画面を離れても更新が続く。`app/core` は、入力画面を開いたときに `open`、× か戻るで閉じたときに `close`、プロセスの起動時に `resume` を呼ぶだけで、回転や「最近のアプリ」から消したときの Activity の破棄では呼ばない。通知のボタンと横に払われたことは、manifest に宣言した `LiveRecordingReceiver` が受ける。通知から保存した後のウィジェットの更新は、`feature/widget` を知っている `app/core` が `onRepeated` に渡す。`LiveRecording` は `WorkoutRecorder` そのものではなく、使う関数を受け取る。DB の失敗をテストで起こすため。

**書き手の分離(separate-before-serializing-shared-state)。** 利用者の操作は内容の列と `version`、`deleted` だけを書く。照合は `syncedVersion` と `sheetId` だけを書く。同じ列を2者が書かないので、送信中の編集に調停が要らない。未反映かどうかは読むときに2列を比べて決まる。

## DI と時刻

- DI は手書き。`WorkoutRecorder.get(context)` が全部を組み立てる。ViewModel へは `viewModelFactory` で引数として渡す。テストは `internal constructor` に本物の Room、`FakeSheet`、固定時計を渡す。継ぎ目は `SheetGateway` だけで、Room は本物なので SQL の意味もテストできる。
- 日付と時刻は kotlinx-datetime を使う(minSdk 26 で desugaring が要らない)。`WallClock(clock: kotlin.time.Clock, zone: () -> TimeZone)` の1クラスが今日、`recordedAt` の文字列、残り時間を作る。`zone` を毎回呼ぶので、端末のタイムゾーンの変更にも追従する。
- 「今日」は `flow { while (true) { emit(clock.today()); delay(clock.millisToNextDay()) } }.distinctUntilChanged()` を `flatMapLatest` で各クエリにつなぐ。スリープで `delay` が遅れても、画面に戻ると `WhileSubscribed` の再購読で評価し直す。
