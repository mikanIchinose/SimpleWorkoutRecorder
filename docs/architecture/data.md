# 永続化スキーマ

端末に何をどう保存するのか。 [入口へ戻る](README.md)

## テーブル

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
  grams         INTEGER,                            -- 自重は NULL
  reps          INTEGER NOT NULL,
  version       INTEGER NOT NULL DEFAULT 1,         -- 内容または deleted を変えるたびに +1
  syncedVersion INTEGER NOT NULL DEFAULT 0,         -- シートへ反映済みの版。0 は未確認
  deleted       INTEGER NOT NULL DEFAULT 0          -- 削除印。シートの付け替えまで残す
);
CREATE INDEX set_by_exercise ON workout_set(exerciseId, recordedAt);
CREATE INDEX set_by_time ON workout_set(recordedAt);
CREATE TABLE sync_meta (
  id        INTEGER PRIMARY KEY,
  sheetId   TEXT,
  confirmed INTEGER NOT NULL DEFAULT 1              -- このシートを一度でも読めたか。読めていなければ Missing でも次を作らない
);
```
- 「シートに書くべき内容」はセットの列からの純粋な写像 `toSheetRow()` で求める。別に保存しない。
- 版1から2への移行で、既存のシートは `confirmed=1`(読めていた扱い)にする。さもないと既に失われたシートで同期が止まり続ける。
- 削除印は行の状態であり、操作ログではない。1セットに最大1つで、順序も履歴もない。反映後も残し、遅れて届いた行を次のパスで消せるようにする。
- `syncedVersion` を nullable にしないのは、`version != NULL` が SQL で真にならず未反映を取りこぼすから。
- `sheetId` を Room に置くのは、シートの付け替えと全セットのリセットを1トランザクションにするため(FR-17)。トークンとログイン状態は保存せず、`needsLogin` はパスごとに決まるメモリ上の値とする。
- `updateSet` は `version=version+1`、`deleteSet` は `deleted=1, version=version+1`。どちらも `WHERE recordId=:id AND deleted=0`。
- `addExercise` はトランザクションで同名を引き、なければ INSERT、削除済みなら同じ id で復活、使用中なら `NameInUse`。`updateExercise` は別の行に同名があれば `NameInUse`。`deleteExercise` は `deleted=1` のみ。初期データは `RoomDatabase.Callback.onCreate` で投入するので、復元した DB には走らない。

## 主なアクセス

| 主なアクセス | SQL の要点 | 頻度 |
|---|---|---|
| 今日のセット | `deleted=0 AND recordedAt >= :day AND recordedAt < :next ORDER BY seq` | 画面を開くたび |
| 前回 | 同じ種目で `recordedAt < :today` の最大の日付 `substr(recordedAt,1,10)` の全行 | 入力画面 |
| 未反映の取り出し | `version != syncedVersion ORDER BY seq LIMIT 500` | パスごと |
| 未反映の件数 | `version != syncedVersion AND NOT (deleted=1 AND syncedVersion=0)` を Flow で | ホーム |
| 削除印の記録ID | `deleted=1` の `recordId` 全件 | パスごと |

`// ponytail: 未反映の判定は全行走査。10年分(7万行)でも数 ms の見込み。遅くなったら部分インデックスを足す`
