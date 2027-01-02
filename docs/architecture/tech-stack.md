# 技術選定

何を使い、どこまで動作を確かめたのか。 [入口へ戻る](README.md)

検証は使い捨てのコピーで行った(2026-10-31、Lightbuild 0.0.30、Kotlin 2.3.20)。リポジトリの `lightbuild.yaml` は実装の開始時に直す。

## 採用

| 用途 | 採用 | 置き場所 |
|---|---|---|
| 関数型の失敗表現 | `io.arrow-kt:arrow-core:2.4.0` | `core/recorder`(`compile: public`) |
| 画面の状態の組み立て | `app.cash.molecule:molecule-runtime:2.3.0` | `feature/home`、`feature/record`、`feature/today`、`feature/exercise` |
| 永続化 | `androidx.room3:room3-runtime:3.0.3`、`androidx.sqlite:sqlite-framework:2.7.1`、KSP に `room3-compiler:3.0.3` | `core/recorder` |
| バックグラウンド実行 | `androidx.work:work-runtime-ktx:2.12.0` | `core/recorder` |
| 認可 | `com.google.android.gms:play-services-auth:22.0.0` | `core/recorder` |
| 非同期 | `kotlinx-coroutines-core:1.11.0` | `core/recorder`(`compile: public`) |
| UI | compose ui と foundation `1.13.1`、material3 `1.5.0`、navigation3 `1.2.2`、lifecycle `2.11.1`、activity-compose `1.13.1`、core-ktx `1.20.0` | `app/core`(ui と material3 は `core/components`、`core/designsystem`、`feature/*`、`design/concepts` も。lifecycle は画面のある `feature/*` も、activity-compose は `feature/record` と `design/concepts` も、core-ktx は `feature/record` も) |
| 記録中の通知 | `NotificationCompat`(core-ktx が依存する androidx.core) | `feature/record` |
| 書体 | `androidx.compose.ui:ui-text-google-fonts:1.13.1` | `core/designsystem` |
| ウィジェット | `androidx.glance:glance-appwidget:1.2.0` | `feature/widget` |
| ナビゲーションキーの直列化 | `kotlinx-serialization-core:1.13.0` | `app/core`(直接使うので明示) |
| HTTP | `HttpURLConnection`、`org.json`(追加なし) | `core/recorder` |
| DI | 手書き(追加なし) | `core/recorder` |
| 日付と時刻 | `org.jetbrains.kotlinx:kotlinx-datetime:0.9.1` | `core/model` と `core/recorder`(どちらも `compile: public`) |
| テスト | `org.jetbrains.kotlin:kotlin-test:2.4.21` と `kotlin-test-junit:2.4.21`(Kotlin と同じ版)、junit `4.13.2`、coroutines-test `1.11.0`、androidx.test `1.7.0` | 各モジュール |

SDK は `compileSdk 37.1`、`targetSdk 36`、`minSdk 26` を全モジュールでそろえる。

## 構成の変更点

| 変更 | 理由 |
|---|---|
| `minSdk` を 24 から 26 へ | kotlinx-datetime が Android で使う `java.time` が、desugaring なしで動く |
| `compileSdk` を 36 から 37.1 へ | compose ui と foundation の `1.13.1` が 37.1 を要求する。`targetSdk` は実行時の挙動を変えるので 36 のまま |
| `kotlinx-serialization-core:1.13.0` を明示 | `NavigationKeys.kt` が直接使う。Room 3 では明示を外してもビルドは通るが、推移の依存に頼らない |

## Arrow と molecule の使い方

- **Arrow は呼び出し側が失敗の種類で分岐するところだけ。** `SheetGateway` と `GoogleAuth` の戻り値(`Either<SheetFailure, T>`)と `addExercise` / `updateExercise`(`Either<NameInUse, Unit>`)に使う。入力の検証(`Kg.parse`、`toEntry`)は理由を問わないので nullable のまま。DB の失敗は `android.database.sqlite.SQLiteException`(ドライバーが `AndroidSQLiteDriver` だから)。
- **`either { }` の中で `catch (e: Throwable)` と `CancellationException` の捕捉を書かない。** Arrow の `Raise` は内部で `CancellationException` を使うので、横取りすると失敗が消える。
- **molecule は ViewModel の中身。** ViewModel は `moleculeFlow(RecompositionMode.Immediate) { presenter(...) }.stateIn(viewModelScope, WhileSubscribed(5_000), 初期値)` で状態を公開する。
- **入力中の値は Presenter の `remember` に置かない。** `WhileSubscribed` で購読が切れると `remember` は消える。下書きと編集モードは ViewModel の `MutableStateFlow` に残し、Presenter へ引数で渡す(FR-4, NFR-5)。切れた購読を戻すのは、日付の評価し直しに必要なので残す。
- **Presenter の引数は `Flow` にする。** `WorkoutRecorder` を渡さないので、Room なしで host テストできる。

## Room 3 の使い方

- **ドライバーは `AndroidSQLiteDriver`。** OS の SQLite を使うので、ネイティブライブラリが増えない。組み立ては `Room.databaseBuilder<WorkoutDatabase>(context, name).setDriver(AndroidSQLiteDriver())`。
- **DAO は `suspend` か `Flow` だけ。** 複数の DAO をまたぐトランザクションは `withWriteTransaction` で書く(`withTransaction`、`runInTransaction` はない)。1つの DAO の中なら `@Transaction` も使える。
- **初期データは `suspend fun onCreate(connection: SQLiteConnection)` の中で `connection.executeSQL(...)`。** 型変換が要るなら `@ColumnTypeConverter` を使う(`@TypeConverter` はない)。
- **Room 2 も APK に残る。** WorkManager が自分の DB のために `androidx.room:room-runtime:2.7.0` を持つ。パッケージが別なので衝突しないが、同じプロセスに2つの Room が載る。

## 日付と時刻の扱い

- **公開面の日付は `kotlinx.datetime.LocalDate`。** `Day` 型は持たない。
- **`recordedAt` は TEXT のまま、秒までの固定形式で書く。** `LocalDateTime.Format` で `2026-10-31T10:24:00` の形にする。文字列の範囲検索と `substr` が桁の固定に依存する。
- **現在時刻の継ぎ目は標準の `kotlin.time.Clock`。** `WallClock(clock, zone)` が今日、`recordedAt`、次の日までの残り時間を作る。翌日の開始は `atStartOfDayIn(zone)` で求めるので、夏時間の日も正しい。

## 動作確認

| 確認 | コマンド | 結果 |
|---|---|---|
| 全依存の解決と APK のビルド | `build app` | 成功。debug APK は 11.8MB → 13.9MB(Room 2.8.5 のときは 13.7MB) |
| Arrow の純粋関数、molecule の Presenter | `test core/recorder:hostTest`、`test feature/home:hostTest` | 成功 |
| Room 3: Flow の再通知、`@Transaction` と `withWriteTransaction` のロールバック、ファイル DB の開き直し、`onCreate` の初期データ | `test core/recorder:deviceTest`(compileSdk 37、API 36.1 のエミュレーター) | 成功 |
| Room 3: 主キー重複の例外 | `test core/recorder:deviceTest` | `android.database.sqlite.SQLiteException` として捕まる。ディスク満杯などほかの失敗は未確認 |
| `CoroutineWorker` の実行と、その中での Room 3 の書き込み(WorkManager の Room 2 と同居) | `test core/recorder:deviceTest` | 成功 |
| kotlinx-datetime(秒の固定形式、タイムゾーン、夏時間の日) | `test core/recorder:hostTest`、`test core/recorder:deviceTest` | 成功 |
| kotlin-test(`kotlin.test.Test`、`assertEquals`、`assertFailsWith`) | `test core/recorder:hostTest`、`test app/core:hostTest`、`test core/recorder:deviceTest` | 成功 |
| power-assert | `test core/recorder:hostTest` | 効かない。[テストの制約](#テストの制約)を参照 |
| `authorize` | `build app` | コンパイルは成功。実行は未確認 |

## テストの制約

- molecule を host で動かすと Compose が `android.os.Trace` を呼び、`not mocked` で落ちる。空のスタブ(`android/util/Log.java` も)を置いた `core/testing` を、Presenter のテストがあるモジュールの `tests` から参照すると通る。`platform: jvm` にすると Lightbuild 0.0.30 のビルドが失敗するので、android のライブラリにしている。`Log` のスタブがないと、合成中の例外が `Log.e` の `not mocked` に隠れる。
- Room のテストは androidTest に置く。host で動かすための Robolectric は下の理由で使えない。
- `kotlin-test` と `kotlin-test-junit` を両方書く。片方だけだと `kotlin.test.Test` が解決できない(Room 2.8.5 の構成では自動で入ったが、Room 3 では入らない)。JUnit4 の上で動く。
- **power-assert は Lightbuild 0.0.30 では使えない(本人の希望だが未採用)。** コンパイラプラグインを指定する設定がない。`optionalFeatures: [power-assert]` はエラー(使えるのは ksp と protobuf だけ)、`kotlin.freeCompilerArgs` はスキーマで拒否、`kotlin-power-assert-compiler-plugin-embeddable` を依存に足してもテストの classpath に入るだけで、生成された Gradle の `plugins` にプラグイン自体が適用されない。`.lightbuild/` は生成物で git の対象外なので、手で直さない。Lightbuild が対応したら足す。
- それまでは、値が失敗メッセージに出る `assertEquals` を `assertTrue` より優先する。

## 捨てた案

| 案 | 捨てた理由 |
|---|---|
| `java.time` を直接使う | 本人の希望で kotlinx-datetime にそろえる |
| Robolectric 4.16.1 | Lightbuild で `guava:33.4.8-jre` の解決に失敗する。`33.4.8-android` の明示でも直らない |
| Room 2.8.5 | 本人の希望で Room 3 にする |
| `BundledSQLiteDriver` | ネイティブライブラリの分だけ APK が増える(未測定)。OS の SQLite で足りる。替えると公開面の `catch (e: SQLiteException)` が合わなくなる可能性がある(未確認)ので、替えるときは例外の型も確かめる |
| Ktor、Retrofit | 4エンドポイントに対して重い |
| Turbine | `first()` で足りる。Presenter の遷移を順に追うテストが増えたら足す |
| Arrow の `arrow-optics` など | `Either` と `Raise` は `arrow-core` で足りる |
| `launchMolecule` を `viewModelScope` で常時実行 | 購読が切れないので、日付の評価し直しの設計が崩れる |
