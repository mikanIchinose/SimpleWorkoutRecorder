package com.github.mikan.workout.recorder

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.github.mikan.workout.recorder.sheet.GoogleSheets
import com.github.mikan.workout.recorder.sheet.HttpRequest
import com.github.mikan.workout.recorder.sheet.HttpResponse
import com.github.mikan.workout.recorder.sheet.RowOverwrite
import com.github.mikan.workout.recorder.sheet.SheetFailure
import com.github.mikan.workout.recorder.sheet.SheetId
import com.github.mikan.workout.recorder.sheet.SheetRow
import com.github.mikan.workout.recorder.sheet.SheetWrite
import com.github.mikan.workout.recorder.sheet.SyncOutcome
import com.github.mikan.workout.recorder.sheet.batchUpdateBody
import com.github.mikan.workout.recorder.sheet.toWorkerResult
import androidx.work.ListenableWorker
import java.io.IOException
import java.net.URL
import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

class GoogleSheetsTest {
    private val id = SheetId("sheet")
    private val requests = mutableListOf<HttpRequest>()
    private val responses = ArrayDeque<HttpResponse>()
    private val invalidated = mutableListOf<String>()
    private val tokens = ArrayDeque(listOf("old", "new"))
    private var tokenFailure: SheetFailure? = null

    private val sheets = GoogleSheets(
        accessToken = { tokenFailure?.left() ?: tokens.removeFirst().right() },
        invalidate = { invalidated += it },
        send = {
            requests += it
            responses.removeFirst()
        },
    )

    private fun respond(status: Int, body: String = "{}") = responses.addLast(HttpResponse(status, body))

    private fun row(load: SetLoad = SetLoad.Load(Kg.parse("102.5")!!)) =
        SheetRow(RecordId("x"), "2026-10-31T12:00:00", "ベンチプレス", load, Reps.of(8)!!)

    private fun <T> Either<SheetFailure, T>.failure() = leftOrNull()

    @Test
    fun `ゴミ箱のシートはSheetsを読まずに見つからない扱いになる`() = runBlocking {
        respond(200, """{"trashed":true}""")

        assertEquals(SheetFailure.Missing, sheets.readRecordIds(id).failure())
        assertEquals(1, requests.size)
        assertTrue(requests[0].url.contains("drive/v3/files/sheet"))
    }

    @Test
    fun `完全に削除されたシートは見つからない扱いになる`() = runBlocking {
        respond(404)

        assertEquals(SheetFailure.Missing, sheets.readRecordIds(id).failure())
    }

    @Test
    fun `A列は空欄の位置を保ったまま読める`() = runBlocking {
        respond(200, """{"trashed":false}""")
        respond(200, """{"valueRanges":[{"valueRange":{"values":[["記録ID","","x"]]}}]}""")

        assertEquals(listOf("記録ID", "", "x"), sheets.readRecordIds(id).getOrNull())
        val filter = JSONObject(requests[1].body!!).getJSONArray("dataFilters").getJSONObject(0).getJSONObject("gridRange")
        assertEquals(0, filter.getInt("sheetId"))
        assertEquals(1, filter.getInt("endColumnIndex"))
    }

    @Test
    fun `値のないシートのA列は空になる`() = runBlocking {
        respond(200, """{"trashed":false}""")
        respond(200, """{"valueRanges":[{"valueRange":{}}]}""")

        assertEquals(emptyList(), sheets.readRecordIds(id).getOrNull())
    }

    @Test
    fun `401ならトークンを捨てて1回だけ取り直す`() = runBlocking {
        respond(401)
        respond(200)

        assertTrue(sheets.apply(id, SheetWrite(emptyList(), emptyList(), listOf(row()))).isRight())
        assertEquals(listOf("old"), invalidated)
        assertEquals(listOf("old", "new"), requests.map { it.token })
    }

    @Test
    fun `取り直しても401ならログインが要る`() = runBlocking {
        respond(401)
        respond(401)

        assertEquals(SheetFailure.NeedsLogin, sheets.apply(id, SheetWrite(emptyList(), emptyList(), listOf(row()))).failure())
        assertEquals(2, requests.size)
    }

    @Test
    fun `トークンを得られなければ通信しない`() = runBlocking {
        tokenFailure = SheetFailure.NeedsLogin

        assertEquals(SheetFailure.NeedsLogin, sheets.createSheet().failure())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `通信の失敗は後で試せる失敗になる`() = runBlocking {
        val offline = GoogleSheets({ "t".right() }, {}, { throw IOException("offline") })

        assertEquals(SheetFailure.Unavailable, offline.createSheet().failure())
    }

    @Test
    fun `壊れた応答は例外にせず後で試せる失敗になる`() = runBlocking {
        respond(200, "not json")

        assertEquals(SheetFailure.Unavailable, sheets.createSheet().failure())
    }

    @Test
    fun `シートの作成は見出しを含み、番号0のタブを固定で作る`() = runBlocking {
        respond(200, """{"spreadsheetId":"new-sheet"}""")

        assertEquals(SheetId("new-sheet"), sheets.createSheet().getOrNull())
        val tab = JSONObject(requests[0].body!!).getJSONArray("sheets").getJSONObject(0)
        assertEquals(0, tab.getJSONObject("properties").getInt("sheetId"))
        assertEquals(1, tab.getJSONObject("properties").getJSONObject("gridProperties").getInt("frozenRowCount"))
        val header = tab.getJSONArray("data").getJSONObject(0).getJSONArray("rowData").getJSONObject(0).getJSONArray("values")
        val labels = List(header.length()) { header.getJSONObject(it).getJSONObject("userEnteredValue").getString("stringValue") }
        assertEquals(listOf("記録ID", "日時", "種目", "負荷種別", "重量(kg)", "回数"), labels)
    }

    @Test
    fun `シートの一覧はゴミ箱を除いて名前で探し、新しい順に受け取る`() = runBlocking {
        respond(200, """{"files":[{"id":"newer"},{"id":"older"}]}""")

        assertEquals(listOf(SheetId("newer"), SheetId("older")), sheets.findSheets().getOrNull())
        val url = URL(requests[0].url)
        assertEquals("GET", requests[0].method)
        assertEquals("/drive/v3/files", url.path)
        val query = URLDecoder.decode(url.query, "UTF-8")
        assertTrue("name = '筋トレ記録'" in query)
        assertTrue("trashed = false" in query)
        assertTrue("orderBy=modifiedTime desc" in query)
    }

    @Test
    fun `シートが1つもなければ一覧は空になる`() = runBlocking {
        respond(200, """{"files":[]}""")

        assertEquals(emptyList(), sheets.findSheets().getOrNull())
    }

    private fun kinds(body: String): List<String> {
        val requests = JSONObject(body).getJSONArray("requests")
        return List(requests.length()) { requests.getJSONObject(it).keys().next() }
    }

    @Test
    fun `書き込みは行の確保上書き行削除追記の順に1リクエストで送る`() {
        val write = SheetWrite(listOf(RowOverwrite(2, row())), listOf(5, 3), listOf(row()))

        assertEquals(
            listOf("appendDimension", "updateCells", "deleteDimension", "deleteDimension", "appendCells"),
            kinds(batchUpdateBody(write)),
        )
        val requests = JSONObject(batchUpdateBody(write)).getJSONArray("requests")
        assertEquals(2, requests.getJSONObject(0).getJSONObject("appendDimension").getInt("length"))
        assertEquals(1, requests.getJSONObject(1).getJSONObject("updateCells").getJSONObject("start").getInt("rowIndex"))
        val range = requests.getJSONObject(2).getJSONObject("deleteDimension").getJSONObject("range")
        assertEquals(4, range.getInt("startIndex"))
        assertEquals(5, range.getInt("endIndex"))
    }

    @Test
    fun `行を消さないなら行を確保しない`() {
        assertFalse("appendDimension" in kinds(batchUpdateBody(SheetWrite(emptyList(), emptyList(), listOf(row())))))
    }

    private fun cells(load: SetLoad) = JSONObject(batchUpdateBody(SheetWrite(listOf(RowOverwrite(2, row(load))), emptyList(), emptyList())))
        .getJSONArray("requests").getJSONObject(0).getJSONObject("updateCells").let { update ->
            assertTrue("userEnteredValue" in update.getString("fields"))
            update.getJSONArray("rows").getJSONObject(0).getJSONArray("values")
        }

    @Test
    fun `行の内容は列の順に書き、日時は書式つきの数値で書く`() {
        val cells = cells(SetLoad.Load(Kg.parse("102.5")!!))

        fun value(i: Int) = cells.getJSONObject(i).getJSONObject("userEnteredValue")
        assertEquals("x", value(0).getString("stringValue"))
        assertEquals(46_326.5, value(1).getDouble("numberValue"))
        assertEquals("DATE_TIME", cells.getJSONObject(1).getJSONObject("userEnteredFormat").getJSONObject("numberFormat").getString("type"))
        assertEquals("ベンチプレス", value(2).getString("stringValue"))
        assertEquals("負荷", value(3).getString("stringValue"))
        assertEquals(102.5, value(4).getDouble("numberValue"))
        assertEquals(8.0, value(5).getDouble("numberValue"))
    }

    @Test
    fun `自重の重量は空のセルで上書きして消す`() {
        val cells = cells(SetLoad.Bodyweight)

        assertEquals("自重", cells.getJSONObject(3).getJSONObject("userEnteredValue").getString("stringValue"))
        assertEquals(0, cells.getJSONObject(4).length())
    }

    @Test
    fun `アシストは種別の名前で書く`() {
        val cells = cells(SetLoad.Assist(Kg.parse("20")!!))

        assertEquals("アシスト", cells.getJSONObject(3).getJSONObject("userEnteredValue").getString("stringValue"))
    }

    @Test
    fun `一時的に使えないときだけWorkerは再試行する`() {
        assertEquals(ListenableWorker.Result.retry(), SyncOutcome.Unavailable.toWorkerResult())
        listOf(SyncOutcome.Converged, SyncOutcome.NeedsLogin, SyncOutcome.Failed).forEach {
            assertEquals(ListenableWorker.Result.success(), it.toWorkerResult(), "$it")
        }
    }
}
