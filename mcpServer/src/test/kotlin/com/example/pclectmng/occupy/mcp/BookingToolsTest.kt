package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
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

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
        tools = BookingTools(api)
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

    private fun call(name: String, json: String): JsonObject = BookingTools.all.single { it.name == name }.run(tools, Json.parseToJsonElement(json).jsonObject)

    private fun booking(name: String = "통계학", room: String = "A101", extra: String = "") = """
        {"type":"정규수업","pending":false,"semester":"2027-1","name":"$name","user":"김교수","headcount":30,$extra
         "weekly":[{"from":"2027-04-27","to":"2027-05-11","days":["수"],"start":"09:00","end":"10:15","rooms":["$room"]}]}
    """

    private fun JsonObject.id() = getValue("review_id").jsonPrimitive.content
    private fun JsonObject.flag(key: String) = getValue(key).jsonPrimitive.boolean
    private fun usageCount() = api.allUsages().size

    @Test
    fun onlyWhatWasReviewedIsSavedAndOnlyOnce() {
        val review = call("review_booking", booking())
        assertTrue(review.flag("can_register"))
        assertEquals(2, review.getValue("total_uses").jsonPrimitive.int)
        assertEquals(0, usageCount(), "확인만으로는 저장되지 않는다")

        val first = call("register_booking", """{"review_id":"${review.id()}"}""")
        val again = call("register_booking", """{"review_id":"${review.id()}"}""")
        assertFalse(first.flag("already_registered"))
        assertTrue(again.flag("already_registered"))
        assertEquals(first["usage_id"], again["usage_id"])
        val saved = api.allUsages().single()
        assertEquals("통계학" to 30, saved.usageName to saved.headcount)
        assertFalse(saved.isPending)
    }

    @Test
    fun conflictsAndInputErrorsGetNoReviewId() {
        call("register_booking", """{"review_id":"${call("review_booking", booking()).id()}"}""")
        val conflict = call("review_booking", booking(name = "경제학"))
        assertFalse(conflict.flag("can_register"))
        assertEquals(JsonNull, conflict["review_id"])
        assertContains(conflict.getValue("conflicts").jsonArray.first().jsonObject.getValue("with").jsonPrimitive.content, "통계학")

        val reversed = call("review_booking", booking(room = "B201").replace("10:15", "08:00"))
        assertEquals(JsonNull, reversed["review_id"])
        assertTrue(reversed.getValue("problems").jsonArray.isNotEmpty())
        assertEquals(1, usageCount())
    }

    @Test
    fun aChangeAfterTheReviewStopsTheRegistration() {
        val a = call("review_booking", booking())
        val b = call("review_booking", booking(name = "경제학"))
        call("register_booking", """{"review_id":"${a.id()}"}""")
        assertFailsWith<BadArgument> { call("register_booking", """{"review_id":"${b.id()}"}""") }
        assertEquals(listOf("통계학"), api.allUsages().map { it.usageName })
        assertFailsWith<BadArgument> { call("register_booking", """{"review_id":"없는 번호"}""") }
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
        assertTrue(call("review_booking", booking(room = "2캠퍼스 A101")).flag("can_register"))
    }

    @Test
    fun freeRoomsMustBeFreeOnEveryDateAndFit() {
        call("register_booking", """{"review_id":"${call("review_booking", booking()).id()}"}""")
        fun available(json: String) = call("find_free_rooms", json).getValue("available").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
        val weekly = """"from":"2027-05-01","to":"2027-05-31","days":["수"],"start":"10:00","end":"11:00""""
        assertEquals(listOf("B201"), available("{$weekly}"))
        assertEquals(emptyList(), available("""{$weekly,"headcount":30}"""))
        assertEquals(listOf("A101", "B201"), available("""{"dates":["2027-05-06"],"start":"10:00","end":"11:00"}"""))
    }

    @Test
    fun personalDetailsStayOutOfTheResults() {
        val extra = "\"contact\":\"010-0000-1234\",\"memo\":\"비공개메모\",\"applicant\":\"박조교\","
        call("register_booking", """{"review_id":"${call("review_booking", booking(extra = extra)).id()}"}""")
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
        tools = BookingTools(api)
        try {
            seed()
            val id = call("review_booking", booking()).id()
            DriverManager.getConnection("jdbc:sqlite:$file").use { other ->
                other.createStatement().use { it.execute("BEGIN IMMEDIATE") }
                assertContains(assertFailsWith<BadArgument> { call("register_booking", """{"review_id":"$id"}""") }.message, "다시 시도")
                other.createStatement().use { it.execute("ROLLBACK") }
            }
            assertEquals(0, usageCount())
            assertTrue(call("register_booking", """{"review_id":"$id"}""").flag("registered"))
        } finally {
            service.close()
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun everyCallIsRecordedAndOnlyARealRegistrationCountsAsOne() {
        val log = mutableListOf<McpActivityDTO>()
        fun ask(name: String, json: String) = answer(BookingTools.all.single { it.name == name }, tools, Json.parseToJsonElement(json).jsonObject, "a.db", log::add)
        ask("search_usages", """{"semester":"2027-1"}""")
        assertEquals(true, ask("search_usages", """{"semester":"없음"}""").isError)
        val id = call("review_booking", booking()).id()
        repeat(2) { ask("register_booking", """{"review_id":"$id"}""") }
        assertEquals(listOf(McpOutcome.READ, McpOutcome.REJECTED, McpOutcome.REGISTERED, McpOutcome.READ), log.map { it.outcome })
        assertEquals("‘통계학’ 사용 2회가 등록됨", log[2].summary)
        assertEquals(api.allUsages().single().id, log[2].usageId)

        // 기록에 실패해도 저장된 등록을 실패로 알리지 않는다.
        val other = call("review_booking", booking(name = "경제학", room = "B201").replace("\"headcount\":30,", "")).id()
        val result = answer(BookingTools.all.single { it.name == "register_booking" }, tools, Json.parseToJsonElement("""{"review_id":"$other"}""").jsonObject, "a.db") { error("디스크 오류") }
        assertEquals(null, result.isError)
        assertEquals(2, result.content.size)
    }

    @Test
    fun registeringIsTheOnlyToolThatWrites() {
        assertEquals(listOf("register_booking"), BookingTools.all.filter { it.writes }.map { it.name })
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
            answer(BookingTools.all.single { it.name == name }, tools, Json.parseToJsonElement(json).jsonObject, "a.db", log::add)
            return log.single().summary
        }
        assertEquals("시작일은 종료일보다 늦을 수 없습니다.", shown("list_schedule", """{"from":"2027-05-06","to":"2027-05-01"}"""))
        for ((name, json) in listOf("list_schedule" to "{}", "find_free_rooms" to """{"start":"09:00","end":"10:00"}""", "register_booking" to """{"review_id":"x"}""", "get_user_guide" to """{"pages":"1"}""")) {
            assertEquals(null, Regex("[a-z_]{2,}").find(shown(name, json))?.value, name)
        }
    }
}
