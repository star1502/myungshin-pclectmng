package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiLimits
import com.example.pclectmng.occupy.app.AiRequestBox
import com.example.pclectmng.occupy.app.AiSwitch
import com.example.pclectmng.occupy.app.McpActivityLog
import com.example.pclectmng.occupy.model.RoomUsageId
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.app.OpenDatabase
import com.example.pclectmng.occupy.app.openLocalApi
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 앱이 켜져 있을 때만, 앱에서 열어 둔 파일로만 동작하는지 */
class AppFollowerTest {
    private lateinit var dir: Path
    private lateinit var shared: OpenDatabase
    private lateinit var app: AppFollower
    private lateinit var requests: AiRequestBox
    private lateinit var switch: AiSwitch

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("pclectmng-follow")
        shared = OpenDatabase(dir.resolve("state/open-database"))
        requests = AiRequestBox(dir.resolve("requests"))
        switch = AiSwitch(dir.resolve("state/ai-switch-off"))
        app = AppFollower(shared::current, requests, switch)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        dir.toFile().deleteRecursively()
    }

    private fun database(name: String): Path = dir.resolve(name).also { file ->
        OccupyService.open(file).use { service ->
            fun d(s: String) = LocalDate.parse(s)
            val api = LocalOccupyApi(service)
            api.saveSemester(
                SemesterDTO(
                    name = "2027-1", regularStartDate = d("2027-03-02"), regularEndDate = d("2027-06-21"), seasonalStartDate = d("2027-06-22"),
                    seasonalEndDate = d("2027-07-13"), vacationStartDate = d("2027-07-14"), vacationEndDate = d("2027-08-31"),
                ),
            )
            api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "A101", capacity = 40, programs = emptyList()), emptyList())
        }
    }

    /** 결과 문장과 오류인지 */
    private fun call(name: String, json: String = "{}"): Pair<String, Boolean> {
        val result = app.call(BookingTools.all.single { it.name == name }, Json.parseToJsonElement(json).jsonObject, last = true)!!
        return (result.content.first() as TextContent).text to (result.isError == true)
    }

    private fun value(text: String, key: String) = Json.parseToJsonElement(text).jsonObject.getValue(key).jsonPrimitive.content
    private fun usages(file: Path) = openLocalApi(file).use { it.api.allUsages().size }

    private val booking = """{"type":"정규 외","pending":false,"semester":"2027-1","name":"특강",
        "dates":[{"date":"2027-05-06","start":"09:00","end":"10:00","room":"A101"}]}"""

    @Test
    fun worksOnlyWhileTheAppIsOpen() {
        assertEquals(APP_IS_OFF to true, call("get_reference_data"))
        shared.publish(database("a.db"))
        val (text, failed) = call("get_reference_data")
        assertTrue(!failed)
        assertEquals("a.db", value(text, "file"))
        shared.clear()
        assertEquals(APP_IS_OFF to true, call("get_reference_data"))
    }

    @Test
    fun nothingWorksWhileTheSwitchIsOff() {
        shared.publish(database("a.db"))
        switch.turnOff(null)
        assertEquals(AI_IS_OFF to true, call("get_reference_data"))
        assertEquals(AI_IS_OFF to true, call("get_user_guide"))
        switch.turnOn()
        assertTrue(!call("get_reference_data").second)
    }

    @Test
    fun anAbnormalRequestTurnsTheSwitchOff() {
        val file = database("a.db")
        shared.publish(file)
        fun weekly(from: String, to: String, rooms: String = """["A101"]""") = """{"type":"대여불가","pending":false,"semester":"2027-1","name":"점검",
            "weekly":[{"from":"$from","to":"$to","days":["월","화","수","목","금","토","일"],"start":"09:00","end":"10:00","rooms":$rooms}]}"""

        // 한도 안의 요청은 그대로 된다(3년).
        assertTrue(!call("review_booking", weekly("2027-03-02", "2030-03-01")).second)
        assertTrue(switch.state().on)

        // 기간이 3년을 넘으면 계산하지 않고 스위치가 꺼진다. 그 뒤로는 조회도 거절된다.
        val (text, failed) = call("review_booking", weekly("0001-01-01", "9999-12-31"))
        assertTrue(failed)
        assertTrue(text.startsWith(AI_IS_OFF) && AiLimits.PERIOD in text, text)
        assertEquals(AiLimits.PERIOD, switch.state().reason)
        assertEquals(AI_IS_OFF to true, call("get_reference_data"))
        assertTrue(McpActivityLog(file).readIfChanged().orEmpty().last().summary.endsWith(AiLimits.PERIOD))

        // 그 밖의 한도
        fun trips(tool: String, json: String): String? {
            switch.turnOn()
            call(tool, json)
            return switch.state().reason
        }
        assertEquals(AiLimits.TEXT, trips("search_usages", """{"semester":"2027-1","text":"${"가".repeat(AiLimits.MAX_TEXT + 1)}"}"""))
        assertEquals(null, trips("search_usages", """{"semester":"2027-1","text":"${"가".repeat(AiLimits.MAX_TEXT)}"}"""))
        assertEquals(AiLimits.REQUESTS, trips("request_booking", """{"review_ids":[${(0..AiLimits.MAX_REQUESTS).joinToString { "\"r$it\"" }}]}"""))
        val manyDates = (0..AiLimits.MAX_USES).joinToString(",") { """{"date":"2027-05-06","start":"09:00","end":"10:00","room":"A101"}""" }
        assertEquals(AiLimits.USES, trips("review_booking", """{"type":"대여불가","pending":false,"semester":"2027-1","name":"점검","dates":[$manyDates]}"""))
    }

    @Test
    fun theFolderOfTheFileIsNotToldToTheAi() {
        // 열지 못한 파일: 까닭은 전하고 경로는 뺀다.
        shared.publish(dir.resolve("gone.db"))
        val (missing, failed) = call("get_reference_data")
        assertTrue(failed)
        assertTrue(missing.startsWith("ERR_NO_FILE"), missing)
        assertTrue(dir.toString() !in missing && "경로" !in missing, missing)

        // 문장의 끝이 아닌 자리에 적힌 경로는 파일 이름으로 바뀐다.
        val file = dir.resolve("a.db")
        assertEquals("ERR_DBISBUSY: 다른 프로그램에서 쓰는 중입니다.", withoutPath("ERR_DBISBUSY: 다른 프로그램에서 쓰는 중입니다.\n데이터베이스 파일 경로: $file", file))
        assertEquals("a.db 파일을 열지 못함", withoutPath("$file 파일을 열지 못함", file))
        assertEquals("폴더에 쓸 수 없음:", withoutPath("폴더에 쓸 수 없음: $dir", file))
    }

    @Test
    fun aReviewFromOneFileNeverReachesAnother() {
        val a = database("a.db")
        val b = database("b.db")
        shared.publish(a)
        val id = value(call("review_booking", booking).first, "review_id")
        shared.publish(b)
        val (message, failed) = call("request_booking", """{"review_ids":["$id"]}""")
        assertTrue(failed)
        assertContains(message, "review_booking")
        assertEquals(0 to 0, usages(a) to usages(b))

        val again = value(call("review_booking", booking).first, "review_id")
        val inA = requests.openFor(a, McpActivityLog(a))
        val inB = requests.openFor(b, McpActivityLog(b))
        assertEquals("b.db", value(call("request_booking", """{"review_ids":["$again"]}""").first, "file"))
        assertEquals(0 to 0, usages(a) to usages(b), "앱에서 ‘등록’을 누르기 전에는 저장되지 않는다")
        assertEquals(emptyList(), inA.waiting())
        assertEquals(listOf("특강"), inB.waiting().map { it.booking.name })
    }

    @Test
    fun theCallWaitsUntilTheUserAnswersInTheApp() = runBlocking<Unit> {
        val file = database("a.db")
        shared.publish(file)
        val inApp = requests.openFor(file, McpActivityLog(file))
        val register = BookingTools.all.single { it.name == "request_booking" }
        fun ids() = Json.parseToJsonElement("""{"review_ids":["${value(call("review_booking", booking).first, "review_id")}"]}""").jsonObject
        fun CallToolResult.text() = (content.first() as TextContent).text

        val arguments = ids()
        val asking = async(Dispatchers.IO) { app.callAndWait(register, arguments, 20.seconds) }
        withTimeout(10.seconds) { while (inApp.waiting().isEmpty()) delay(20.milliseconds) }
        // 기다리는 동안에도 다른 요청은 처리된다.
        assertTrue(!call("get_reference_data").second)
        assertTrue(asking.isActive)
        inApp.answer(inApp.waiting().single(), AiAnswer.Registered(RoomUsageId(7), 1))
        assertEquals("1", value(asking.await().text(), "registered"))
        assertEquals("1", value(app.callAndWait(register, arguments, 0.seconds).text(), "registered"), "다시 물어도 같은 결과가 나온다")

        // 시간이 지나면 등록되지 않은 채로 알리고, 요청은 앱에 남는다.
        val second = ids()
        assertEquals("1", value(app.callAndWait(register, second, 0.seconds).text(), "waiting"))
        assertEquals(1, inApp.waiting().size)
        // 앱에서 파일을 다시 열어 요청이 사라지면 다시 요청한다.
        val reopened = requests.openFor(file, McpActivityLog(file))
        assertEquals(0, reopened.waiting().size)
        app.callAndWait(register, second, 0.seconds)
        assertEquals(1, reopened.waiting().size)
        // 기다리는 사이에 앱을 끄면 바로 알린다.
        val closing = async(Dispatchers.IO) { app.callAndWait(register, second, 20.seconds) }
        shared.clear()
        assertEquals(APP_IS_OFF, withTimeout(10.seconds) { closing.await() }.text())
    }

    @Test
    fun aRecordLeftByAKilledAppIsIgnored() {
        val file = database("a.db")
        val process = ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-version").redirectErrorStream(true).start()
        shared.publish(file, process.toHandle())
        process.inputStream.readAllBytes()
        process.waitFor()
        assertNull(shared.current())

        // 같은 프로세스 번호를 다른 프로그램이 다시 쓰는 경우: 시작 시각이 다르다.
        Files.writeString(dir.resolve("state/open-database"), "${ProcessHandle.current().pid()}\n1000\n$file")
        assertNull(shared.current())
    }
}
