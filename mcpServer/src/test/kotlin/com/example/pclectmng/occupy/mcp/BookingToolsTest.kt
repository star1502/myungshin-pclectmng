package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** AI에 연 도구가 확인한 내용만, 한 번만, 중복 없이 등록하는지 */
class BookingToolsTest {
    private lateinit var service: OccupyService
    private lateinit var api: OccupyApi
    private lateinit var tools: BookingTools

    /** 앱에서 할 일을 대신한다. [presses]이면 요청을 받자마자 ‘등록’을 눌러 저장한 것으로 본다. */
    private inner class Desk : ApprovalDesk {
        var presses = true
        val asked = mutableListOf<AiRequest>()
        val answers = mutableMapOf<String, AiAnswer>()
        override fun submit(request: AiRequest) {
            asked += request
            if (presses) press(request.id)
        }
        fun press(id: String) {
            val booking = asked.last { it.id == id }.booking.copy(user = "김교수", contact = "010-0000-1234", applicant = "박조교")
            answers[id] = api.reviewBooking(booking).let { review -> when (val saved = api.saveBooking(booking, ConflictApproval(review.conflicts, "", leaveUnresolved = true))) {
                is SaveResult.Saved -> AiAnswer.Registered(saved.value, review.total, review.conflicts.size)
                is SaveResult.Conflicted -> AiAnswer.Blocked("중복")
            } }
        }
        override fun isWaiting(id: String) = id !in answers
        override fun answerOf(id: String) = answers[id]
        override fun forget(id: String) {}
    }
    private val desk = Desk()

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
        tools = BookingTools(api, desk)
        seed()
    }

    private fun seed() {
        api.saveSemester(
            SemesterDTO(
                name = "2027-1", regularStartDate = d("2027-03-02"), regularEndDate = d("2027-06-21"),
                seasonalStartDate = d("2027-06-22"), seasonalEndDate = d("2027-07-13"),
                vacationStartDate = d("2027-07-14"), vacationEndDate = d("2027-08-31"),
            ),
        )
        room("A101", 40)
        room("B201", 20)
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun room(name: String, seats: Int, campus: Campus = Campus.CAMPUS_1) =
        api.saveClassroom(ClassroomDTO(campus = campus, name = name, capacity = seats, programs = emptyList()), emptyList())

    /** 바로 ‘등록’을 누른 것으로 볼 때는 그 결과까지 다시 묻는다. */
    private fun call(name: String, json: String): JsonObject {
        fun once() = BookingTools.all.single { it.name == name }.run(tools, Json.parseToJsonElement(json).jsonObject)
        return once().let { if (desk.presses && it.isWaiting) once() else it }
    }

    private fun booking(name: String = "통계학", room: String = "A101", extra: String = "") = """
        {"type":"정규수업","pending":false,"semester":"2027-1","name":"$name","headcount":30,$extra
         "weekly":[{"from":"2027-04-27","to":"2027-05-11","days":["수"],"start":"09:00","end":"10:15","rooms":["$room"]}]}
    """

    private fun JsonObject.id() = getValue("review_id").jsonPrimitive.content
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.items() = getValue("results").jsonArray.map { it.jsonObject }
    private fun JsonObject.item() = items().single()
    private fun JsonObject.flag(key: String) = getValue(key).jsonPrimitive.boolean
    private fun usageCount() = api.allUsages().size

    @Test
    fun onlyWhatWasReviewedIsSavedAndOnlyOnce() {
        val review = call("review_booking", booking())
        assertTrue(review.flag("can_request"))
        assertEquals(2, review.getValue("total_uses").jsonPrimitive.int)
        assertEquals(0, usageCount(), "확인만으로는 저장되지 않는다")

        val first = call("request_booking", """{"review_ids":["${review.id()}"]}""")
        val again = call("request_booking", """{"review_ids":["${review.id()}"]}""")
        assertEquals("registered", first.item().text("status"))
        assertEquals(first, again)
        assertEquals(1, desk.asked.size, "같은 확인 번호로는 한 번만 요청한다")
        val saved = api.allUsages().single()
        assertEquals("통계학" to 30, saved.usageName to saved.headcount)
        assertFalse(saved.isPending)
    }

    @Test
    fun conflictsCanBeRequestedButInputErrorsCannot() {
        call("request_booking", """{"review_ids":["${call("review_booking", booking()).id()}"]}""")
        val conflict = call("review_booking", booking(name = "경제학"))
        assertTrue(conflict.flag("can_request"))
        assertContains(conflict.getValue("conflicts").jsonArray.first().jsonObject.getValue("with").jsonPrimitive.content, "통계학")

        val reversed = call("review_booking", booking(room = "B201").replace("10:15", "08:00"))
        assertEquals(JsonNull, reversed["review_id"])
        assertTrue(reversed.getValue("problems").jsonArray.isNotEmpty())
        assertFalse(reversed.flag("can_request"))
        assertEquals(1, usageCount())

        val item = call("request_booking", """{"review_ids":["${conflict.id()}"]}""").item()
        assertEquals("registered" to "2", item.text("status") to item.text("unresolved_conflicts"))
        assertEquals(2, usageCount())
    }

    @Test
    fun aChangeAfterTheReviewStopsTheRegistration() {
        val a = call("review_booking", booking())
        val b = call("review_booking", booking(name = "경제학"))
        call("request_booking", """{"review_ids":["${a.id()}"]}""")
        assertFailsWith<BadArgument> { call("request_booking", """{"review_ids":["${b.id()}"]}""") }
        assertEquals(listOf("통계학"), api.allUsages().map { it.usageName })
        assertFailsWith<BadArgument> { call("request_booking", """{"review_ids":["없는 번호"]}""") }
    }

    @Test
    fun holidaysAreReportedButKept() {
        api.addHoliday(d("2027-05-05"), "어린이날")
        val review = call("review_booking", booking())
        assertEquals(listOf("2027-05-05 어린이날"), review.getValue("holidays").jsonArray.map { it.jsonPrimitive.content })
        assertEquals(2, review.getValue("total_uses").jsonPrimitive.int)
    }

    @Test
    fun wrongNamesAndUnknownArgumentsAreRejected() {
        assertContains(assertFailsWith<BadArgument> { call("review_booking", booking(room = "A102")) }.message, "A101")
        assertContains(assertFailsWith<BadArgument> { call("review_booking", booking(extra = "\"room\":\"A101\",")) }.message, "room")
        assertFailsWith<BadArgument> { call("review_booking", booking().replace("\"pending\":false,", "")) }
        room("A101", 30, Campus.CAMPUS_2)
        assertContains(assertFailsWith<BadArgument> { call("review_booking", booking()) }.message, "2캠퍼스 A101")
        assertTrue(call("review_booking", booking(room = "2캠퍼스 A101")).flag("can_request"))
    }

    @Test
    fun freeRoomsMustBeFreeOnEveryDateAndFit() {
        call("request_booking", """{"review_ids":["${call("review_booking", booking()).id()}"]}""")
        fun available(json: String) = call("find_free_rooms", json).getValue("available").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
        val weekly = """"from":"2027-05-01","to":"2027-05-31","days":["수"],"start":"10:00","end":"11:00""""
        assertEquals(listOf("B201"), available("{$weekly}"))
        assertEquals(emptyList(), available("""{$weekly,"headcount":30}"""))
        assertEquals(listOf("A101", "B201"), available("""{"dates":["2027-05-06"],"start":"10:00","end":"11:00"}"""))
    }

    @Test
    fun namesAndContactsAreNotAccepted() {
        listOf("user" to "김교수", "contact" to "010-0000-1234", "applicant" to "박조교").forEach { (key, value) ->
            val refused = assertFailsWith<BadArgument> { call("review_booking", booking(extra = "\"$key\":\"$value\",")) }
            assertContains(refused.message, "직접 입력")
            assertFalse(value in refused.message)
        }
        val schema = BookingTools.all.single { it.name == "review_booking" }.schema.toString()
        assertFalse("contact" in schema || "applicant" in schema || "\"user\"" in schema)

        val review = call("review_booking", booking())
        assertTrue(review.flag("can_request"))
        assertEquals(0, review.getValue("problems").jsonArray.size, "사용자는 앱에서 입력하므로 입력 오류가 아니다")
        call("request_booking", """{"review_ids":["${review.id()}"]}""")
        assertEquals(listOf("", "", ""), desk.asked.single().booking.let { listOf(it.user, it.contact, it.applicant) })
    }

    @Test
    fun personalDetailsStayOutOfTheResults() {
        val extra = "\"memo\":\"비공개메모\","
        call("request_booking", """{"review_ids":["${call("review_booking", booking(extra = extra)).id()}"]}""")
        assertEquals("010-0000-1234", api.allUsages().single().userContact)
        val results = call("search_usages", """{"semester":"2027-1","text":"통계"}""").toString() + call("list_schedule", """{"from":"2027-05-01","to":"2027-05-31"}""")
        assertContains(results, "통계학")
        listOf("010-0000-1234", "비공개메모", "박조교").forEach { assertFalse(it in results, it) }
    }

    @Test
    fun aLockedFileKeepsTheReviewForAnotherTry() {
        val file = Files.createTempFile("pclectmng-mcp", ".db").also { Files.delete(it) }
        service.close()
        service = OccupyService.open(file)
        api = LocalOccupyApi(service)
        tools = BookingTools(api, desk)
        try {
            seed()
            val id = call("review_booking", booking()).id()
            DriverManager.getConnection("jdbc:sqlite:$file").use { other ->
                other.createStatement().use { it.execute("BEGIN IMMEDIATE") }
                assertContains(assertFailsWith<BadArgument> { call("request_booking", """{"review_ids":["$id"]}""") }.message, "다시 시도")
                other.createStatement().use { it.execute("ROLLBACK") }
            }
            assertEquals(0, usageCount())
            assertTrue(call("request_booking", """{"review_ids":["$id"]}""").getValue("registered").jsonPrimitive.int == 1)
        } finally {
            service.close()
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun everyCallIsRecordedAndOnlyARealRegistrationCountsAsOne() {
        val log = mutableListOf<McpActivityDTO>()
        fun ask(name: String, json: String): CallToolResult {
            val tool = BookingTools.all.single { it.name == name }
            val arguments = Json.parseToJsonElement(json).jsonObject
            return answer(tool, arguments, attempt(tool, tools, arguments), java.nio.file.Path.of("a.db"), log::add)
        }
        ask("search_usages", """{"semester":"2027-1"}""")
        assertEquals(true, ask("search_usages", """{"semester":"없음"}""").isError)
        val id = call("review_booking", booking()).id()
        assertEquals(null, ask("request_booking", """{"review_ids":["$id"]}""").isError)
        assertEquals(true, ask("request_booking", """{"review_ids":["없는 번호"]}""").isError)
        // 등록과 ‘등록 안 함’은 앱에서 남긴다. 서버에서는 앱에 요청하지 못한 것만 남긴다.
        assertEquals(listOf(McpOutcome.READ, McpOutcome.REJECTED, McpOutcome.REJECTED), log.map { it.outcome })
    }

    @Test
    fun nothingIsSavedUntilTheUserPressesRegisterInTheApp() {
        desk.presses = false
        val ids = listOf(booking(), booking("경제학", "B201").replace("\"headcount\":30,", ""), booking("회계학", "B201").replace("\"headcount\":30,", "")).map { call("review_booking", it).id() }
        val json = ids.joinToString(",", """{"review_ids":[""", "]}") { "\"$it\"" }
        val asked = call("request_booking", json)
        assertTrue(asked.isWaiting)
        assertEquals(0, usageCount())
        assertEquals(ids, desk.asked.map { it.id }, "한 번에 모두 요청한다")

        desk.press(ids[0])
        desk.answers[ids[1]] = AiAnswer.Declined
        val partly = call("request_booking", json)
        assertEquals(listOf("registered", "declined", "waiting"), partly.items().map { it.text("status") })
        assertEquals(1, usageCount())
        assertEquals(3, desk.asked.size, "기다리는 요청을 다시 넣지 않는다")
        desk.answers[ids[2]] = AiAnswer.Blocked("‘경제학’과 겹칩니다.")
        val done = call("request_booking", json)
        assertFalse(done.isWaiting)
        assertContains(done.items().last().text("reason"), "경제학")
    }

    @Test
    fun requestingIsTheOnlyToolThatWrites() {
        assertEquals(listOf("request_booking"), BookingTools.all.filter { it.writes }.map { it.name })
        assertEquals(7, BookingTools.all.size)
    }

    @Test
    fun guideRejectsWrongPages() {
        for (json in listOf("""{"pages":"70"}""", """{"pages":["70"]}""", """{"pages":[1]}""", """{"pages":[3,4,5,6,7,8]}""", """{"pages":[70],"text":"휴강"}""")) {
            assertFailsWith<BadArgument>(json) { call("get_user_guide", json) }
        }
    }

    /** 앱의 내역에는 AI에만 필요한 영어 이름이 보이지 않는다. */
    @Test
    fun failuresAreShownInPlainWords() {
        fun shown(name: String, json: String): String {
            val log = mutableListOf<McpActivityDTO>()
            val tool = BookingTools.all.single { it.name == name }
            val arguments = Json.parseToJsonElement(json).jsonObject
            answer(tool, arguments, attempt(tool, tools, arguments), java.nio.file.Path.of("a.db"), log::add)
            return log.single().summary
        }
        assertEquals("시작일은 종료일보다 늦을 수 없습니다.", shown("list_schedule", """{"from":"2027-05-06","to":"2027-05-01"}"""))
        for ((name, json) in listOf("list_schedule" to "{}", "find_free_rooms" to """{"start":"09:00","end":"10:00"}""", "request_booking" to """{"review_ids":["x"]}""", "get_user_guide" to """{"pages":"1"}""")) {
            assertEquals(null, Regex("[a-z_]{2,}").find(shown(name, json))?.value, name)
        }
    }
}
