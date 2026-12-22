package com.example.pclectmng.occupy.mcp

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

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("pclectmng-follow")
        shared = OpenDatabase(dir.resolve("state/open-database"))
        app = AppFollower(shared::current)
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
        val result = app.call(BookingTools.all.single { it.name == name }, Json.parseToJsonElement(json).jsonObject)
        return (result.content.first() as TextContent).text to (result.isError == true)
    }

    private fun value(text: String, key: String) = Json.parseToJsonElement(text).jsonObject.getValue(key).jsonPrimitive.content
    private fun usages(file: Path) = openLocalApi(file).use { it.api.allUsages().size }

    private val booking = """{"type":"정규 외","pending":false,"semester":"2027-1","name":"특강","user":"김교수",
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
    fun aReviewFromOneFileNeverReachesAnother() {
        val a = database("a.db")
        val b = database("b.db")
        shared.publish(a)
        val id = value(call("review_booking", booking).first, "review_id")
        shared.publish(b)
        val (message, failed) = call("register_booking", """{"review_id":"$id"}""")
        assertTrue(failed)
        assertContains(message, "review_booking")
        assertEquals(0 to 0, usages(a) to usages(b))

        val again = value(call("review_booking", booking).first, "review_id")
        assertEquals("b.db", value(call("register_booking", """{"review_id":"$again"}""").first, "file"))
        assertEquals(0 to 1, usages(a) to usages(b))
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
