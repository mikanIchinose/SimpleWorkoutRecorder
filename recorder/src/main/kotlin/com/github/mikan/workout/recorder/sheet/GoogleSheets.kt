package com.github.mikan.workout.recorder.sheet

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import com.github.mikan.workout.recorder.SetLoad
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class HttpRequest(val method: String, val url: String, val token: String, val body: String?)

internal data class HttpResponse(val status: Int, val body: String)

/** 2xx 以外の応答の意味。401 の再取得は呼び出し側で済ませてある */
internal fun failureOf(status: Int, body: String): SheetFailure = when {
    status == 401 -> SheetFailure.NeedsLogin
    status == 404 -> SheetFailure.Missing
    status == 429 || status in 500..599 -> SheetFailure.Unavailable
    status == 403 && ("rateLimitExceeded" in body || "userRateLimitExceeded" in body) -> SheetFailure.Unavailable
    else -> SheetFailure.Rejected
}

/** スプレッドシートの日時は 1899-12-30 からの日数。壁時計の値をそのまま書く */
internal fun sheetSerial(recordedAt: String): Double {
    val time = LocalDateTime.parse(recordedAt)
    return time.date.toEpochDays() + DAYS_TO_UNIX_EPOCH + time.time.toSecondOfDay() / SECONDS_PER_DAY
}

/** HTTP と JSON の型はここで止める */
internal class GoogleSheets(
    private val accessToken: suspend () -> Either<SheetFailure, String>,
    private val invalidate: suspend (String) -> Unit,
    private val send: (HttpRequest) -> HttpResponse = ::sendOverHttp,
) : SheetGateway {
    override suspend fun createSheet(): Either<SheetFailure, SheetId> =
        call("POST", SHEETS, createBody()) { SheetId(it.getString("spreadsheetId")) }

    override suspend fun findSheets(): Either<SheetFailure, List<SheetId>> =
        call("GET", "$DRIVE?q=${URLEncoder.encode(FIND_QUERY, "UTF-8")}&orderBy=modifiedTime+desc&fields=files(id)", null) {
            val files = it.getJSONArray("files")
            List(files.length()) { i -> SheetId(files.getJSONObject(i).getString("id")) }
        }

    override suspend fun readRecordIds(id: SheetId): Either<SheetFailure, List<String>> = either {
        // ゴミ箱内も完全削除の直後も Sheets API は 200 を返す。削除の検出は Drive だけが頼り
        val trashed = call("GET", "$DRIVE/${id.value}?fields=trashed", null) { it.optBoolean("trashed") }.bind()
        ensure(!trashed) { SheetFailure.Missing }
        call("POST", "$SHEETS/${id.value}/values:batchGetByDataFilter", READ_BODY, ::recordIdsOf).bind()
    }

    override suspend fun apply(id: SheetId, write: SheetWrite): Either<SheetFailure, Unit> =
        call("POST", "$SHEETS/${id.value}:batchUpdate", batchUpdateBody(write)) { }

    private suspend fun <T> call(method: String, url: String, body: String?, parse: (JSONObject) -> T): Either<SheetFailure, T> =
        withContext(Dispatchers.IO) {
            either {
                fun exchange(token: String) = try {
                    send(HttpRequest(method, url, token, body))
                } catch (_: IOException) {
                    raise(SheetFailure.Unavailable)
                }

                val token = accessToken().bind()
                var response = exchange(token)
                if (response.status == 401) {
                    invalidate(token)
                    response = exchange(accessToken().bind())
                }
                ensure(response.status in 200..299) { failureOf(response.status, response.body) }
                try {
                    parse(JSONObject(response.body))
                } catch (_: JSONException) {
                    raise(SheetFailure.Unavailable)
                }
            }
        }
}

/** 全部適用か、何も適用しないかを Sheets が保証する。順序も指定どおり */
internal fun batchUpdateBody(write: SheetWrite): String {
    val requests = JSONArray()
    // 削除でグリッドが縮み、固定されていない行を消し切る 400 を防ぐ
    if (write.deleteRows.isNotEmpty()) {
        requests.put(
            JSONObject().put(
                "appendDimension",
                JSONObject().put("sheetId", TAB).put("dimension", "ROWS").put("length", write.deleteRows.size),
            ),
        )
    }
    write.overwrites.forEach {
        requests.put(
            JSONObject().put(
                "updateCells",
                JSONObject()
                    .put("rows", JSONArray().put(rowData(it.row)))
                    .put("start", JSONObject().put("sheetId", TAB).put("rowIndex", it.rowNumber - 1).put("columnIndex", 0))
                    .put("fields", CELL_FIELDS),
            ),
        )
    }
    write.deleteRows.forEach {
        requests.put(
            JSONObject().put(
                "deleteDimension",
                JSONObject().put(
                    "range",
                    JSONObject().put("sheetId", TAB).put("dimension", "ROWS").put("startIndex", it - 1).put("endIndex", it),
                ),
            ),
        )
    }
    if (write.appends.isNotEmpty()) {
        val rows = JSONArray()
        write.appends.forEach { rows.put(rowData(it)) }
        requests.put(JSONObject().put("appendCells", JSONObject().put("sheetId", TAB).put("rows", rows).put("fields", CELL_FIELDS)))
    }
    return JSONObject().put("requests", requests).toString()
}

private fun createBody(): String {
    val header = JSONArray()
    HEADER.forEach { header.put(text(it)) }
    val tab = JSONObject()
        .put("properties", JSONObject().put("sheetId", TAB).put("gridProperties", JSONObject().put("frozenRowCount", 1)))
        .put("data", JSONArray().put(JSONObject().put("rowData", JSONArray().put(JSONObject().put("values", header)))))
    return JSONObject()
        .put("properties", JSONObject().put("title", SHEET_TITLE))
        .put("sheets", JSONArray().put(tab))
        .toString()
}

private fun recordIdsOf(response: JSONObject): List<String> {
    val column = response.getJSONArray("valueRanges").getJSONObject(0).getJSONObject("valueRange")
        .optJSONArray("values")?.optJSONArray(0)
        ?: return emptyList()
    return List(column.length()) { column.getString(it) }
}

private fun rowData(row: SheetRow): JSONObject {
    val (type, kg) = when (val load = row.load) {
        is SetLoad.Load -> "負荷" to load.kg
        is SetLoad.Assist -> "アシスト" to load.kg
        SetLoad.Bodyweight -> "自重" to null
    }
    val values = JSONArray()
        .put(text(row.id.value))
        .put(
            number(sheetSerial(row.recordedAt)).put(
                "userEnteredFormat",
                JSONObject().put("numberFormat", JSONObject().put("type", "DATE_TIME").put("pattern", "yyyy-mm-dd hh:mm:ss")),
            ),
        )
        .put(text(row.exerciseName))
        .put(text(type))
        // 空のセルは fields マスクにより、以前の値を消す
        .put(kg?.let { number(it.grams / GRAMS_PER_KG) } ?: JSONObject())
        .put(number(row.reps.value.toDouble()))
    return JSONObject().put("values", values)
}

private fun text(value: String) = JSONObject().put("userEnteredValue", JSONObject().put("stringValue", value))

private fun number(value: Double) = JSONObject().put("userEnteredValue", JSONObject().put("numberValue", value))

internal fun sendOverHttp(request: HttpRequest): HttpResponse {
    val connection = URL(request.url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = request.method
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        // 諦めた書き込みが後から届く窓を減らすため長く待つ
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("Authorization", "Bearer ${request.token}")
        request.body?.let { body ->
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return HttpResponse(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
    } finally {
        connection.disconnect()
    }
}

private const val SHEETS = "https://sheets.googleapis.com/v4/spreadsheets"
private const val DRIVE = "https://www.googleapis.com/drive/v3/files"
private const val SHEET_TITLE = "筋トレ記録"
private const val FIND_QUERY =
    "name = '$SHEET_TITLE' and mimeType = 'application/vnd.google-apps.spreadsheet' and trashed = false"

/** 作成時に指定する、唯一のタブの id。名前と違い、タブの並べ替えや改名で変わらない */
private const val TAB = 0
private const val CELL_FIELDS = "userEnteredValue,userEnteredFormat.numberFormat"
private const val READ_BODY =
    """{"dataFilters":[{"gridRange":{"sheetId":0,"startColumnIndex":0,"endColumnIndex":1}}],"majorDimension":"COLUMNS"}"""
private val HEADER = listOf("記録ID", "日時", "種目", "負荷種別", "重量(kg)", "回数")

private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 180_000
private const val DAYS_TO_UNIX_EPOCH = 25_569
private const val SECONDS_PER_DAY = 86_400.0
private const val GRAMS_PER_KG = 1000.0
