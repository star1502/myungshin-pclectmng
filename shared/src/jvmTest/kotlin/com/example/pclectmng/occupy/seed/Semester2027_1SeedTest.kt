package com.example.pclectmng.occupy.seed

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.weekOfTerm
import com.example.pclectmng.occupy.export.cellText
import com.example.pclectmng.occupy.export.writeUsageWorkbook
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2.B504
import com.example.pclectmng.occupy.seed.Semester2026_2.M103
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.key
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.View
import kotlinx.datetime.DayOfWeek
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 2027-1학기 데이터([Semester2027_1])를 새 DB에 넣고 학기·공휴일·수업이 정한 대로 들어갔는지 본다.
 *
 * 환경 변수
 *  - SEED_2027_1_DB_OUT: 이 경로에 데이터를 넣은 DB 파일을 만든다(이미 있으면 덮어쓰지 않고 실패).
 *  - UI_SNAPSHOT_DIR: 화면마다 PNG를 이 폴더에 남긴다.
 */
class Semester2027_1SeedTest {

    private lateinit var file: Path
    private lateinit var db: OccupyService
    private lateinit var report: SeedReport

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-2027-1", ".db").also(Files::delete)
        db = OccupyService.open(file)
        report = Semester2027_1.load(db)
    }

    @AfterTest
    fun tearDown() {
        db.close()
        Files.deleteIfExists(file)
    }

    private fun room(name: String) = db.classrooms().first { it.name == name }
    private fun on(roomName: String, day: String) = db.effectiveOccupancies(room(roomName).id, date(day), date(day)).sortedBy { it.startTime }

    @Test
    fun semesterHolidaysAndRoomsAreLoaded() {
        val semester = db.semesters().single()
        assertEquals(Semester2027_1.SEMESTER, semester.copy(id = Semester2027_1.SEMESTER.id))
        assertEquals(DayOfWeek.TUESDAY, semester.regularStartDate.dayOfWeek)
        // 16주 수업: 개강일이 1주차, 종강일이 16주차의 마지막 날이다.
        assertEquals(1 to 16, weekOfTerm(semester, date("2027-03-02")) to weekOfTerm(semester, date("2027-06-21")))
        assertEquals(null, weekOfTerm(semester, date("2027-06-22")))

        val holidays = db.holidays()
        assertEquals(24, holidays.size)
        assertTrue(holidays.all { it.date.year == 2027 })
        assertEquals(9, holidays.count { it.date.dayOfWeek == DayOfWeek.SATURDAY || it.date.dayOfWeek == DayOfWeek.SUNDAY })
        // 학기 중의 공휴일
        assertEquals(
            listOf("2027-05-01" to "노동절", "2027-05-03" to "대체공휴일(노동절)", "2027-05-05" to "어린이날", "2027-05-13" to "부처님오신날", "2027-06-06" to "현충일"),
            holidays.filter { it.date in semester.regularStartDate..semester.regularEndDate }.map { "${it.date}" to it.name },
        )

        assertEquals(Semester2026_2.ROOMS.map { (campus, name, capacity) -> Triple(campus, name, capacity) }.toSet(), db.classrooms().map { Triple(it.campus, it.name, it.capacity) }.toSet())
        assertEquals(Semester2026_2.PROGRAMS_BY_ROOM.mapValues { it.value.toSet() }, db.classrooms().associate { r -> r.name to r.programs.map { it.name }.toSet() })
    }

    @Test
    fun everyClassInThePdfIsLoadedForTheWholeTerm() {
        assertEquals(emptyList(), report.unexpected.map { (s, c) -> "${key(s)}: ${c.size}건" }, "사유 없이 새 중복이 생긴 수업")
        val semester = db.semesters().single()
        val all = db.allUsages()
        assertEquals(53, all.size)
        assertEquals(Semester2027_1.REGULAR.map { it.name }.sorted(), all.map { it.usageName }.sorted())
        assertTrue(all.all { it.usageType == UsageType.REGULAR_CLASS && !it.isCanceled && !it.isPending && it.semesterId == semester.id })
        assertTrue(all.all { it.startDate == date("2027-03-02") && it.endDate == date("2027-06-21") })
        assertTrue(all.all { it.memo.orEmpty().startsWith("학수번호 ") && it.memo.orEmpty().endsWith("인원 미기재") && it.headcount == 1 })
        assertEquals(Semester2027_1.REGULAR.sumOf { it.slots.size }, db.allOccupancies().size)

        // 주마다 같은 시간표: 요일마다 16번, 모두 개강일~종강일 안이다.
        val occurrences = db.effectiveOccupanciesBetween(date("2027-01-01"), date("2027-12-31"))
        assertEquals(Semester2027_1.REGULAR.sumOf { seed -> seed.slots.sumOf { it.days.size } } * 16, occurrences.size)
        assertEquals(date("2027-03-02") to date("2027-06-21"), occurrences.minOf { it.date } to occurrences.maxOf { it.date })
        assertTrue(occurrences.groupingBy { Triple(it.occupancyId, it.date.dayOfWeek, it.startTime) }.eachCount().values.all { it == 16 })

        // 2주차(3/8~3/13)의 시간표가 PDF(= 2026-2 예시의 정규수업)와 같다.
        val rooms = db.classrooms().associate { it.id to it.name }
        val expected = Semester2026_2.REGULAR.flatMap { seed -> seed.slots.flatMap { s -> s.days.map { day -> listOf(s.room, day, s.start, s.end, seed.name, seed.user) } } }
        val week = db.effectiveOccupanciesBetween(date("2027-03-08"), date("2027-03-13"))
        assertEquals(expected.toSet(), week.map { listOf(rooms.getValue(it.classroomId), it.date.dayOfWeek, it.startTime, it.endTime, it.usageName, it.userName) }.toSet())
        assertEquals(expected.size, week.size)

        // 남은 중복은 없고, 무시한 것은 백주년 504 토요일 수업 2쌍(쌍마다 토요일 16번)뿐이다.
        assertEquals(emptyList(), db.conflicts())
        assertEquals(listOf(16, 16), report.ignored.map { it.second.size })
        val ignores = db.overlapIgnores()
        assertEquals(2, ignores.size)
        assertTrue(ignores.all { "토요일 수업이 2개씩" in it.reason })
    }

    @Test
    fun timetableOfTheFirstAndLastDays() {
        // 개강일 3/2(화) 명신관 103
        assertEquals(
            listOf("10:30-11:45 AI와융합비즈니스 (001분반) 라돋보기", "13:30-14:45 경영과학2 (001분반) 목징검다리", "15:00-16:15 경영과학2 (002분반) 목징검다리"),
            on(M103, "2027-03-02").map { "${it.startTime}-${it.endTime} ${it.usageName} ${it.userName}" },
        )
        // 삼일절(월)은 개강 전이라 수업이 없고, 월요일 수업은 3/8부터 종강일 6/21(월)까지다.
        assertTrue(on(M103, "2027-03-01").isEmpty())
        assertEquals(listOf("모바일로배우는영상제작 (001분반)"), on(M103, "2027-03-08").map { it.usageName })
        assertEquals(listOf("모바일로배우는영상제작 (001분반)"), on(M103, "2027-06-21").map { it.usageName })
        assertTrue(on(M103, "2027-06-22").isEmpty())
        // 공휴일(5/5 어린이날, 수)에도 매주 반복 그대로다.
        assertEquals(listOf("모바일로배우는영상제작 (001분반)"), on(M103, "2027-05-05").map { it.usageName })
        // 백주년 504 토요일: 오전·오후에 2개씩
        assertEquals(
            listOf("09:00-13:50", "09:00-13:50", "14:00-18:50", "14:00-18:50"),
            on(B504, "2027-03-06").map { "${it.startTime}-${it.endTime}" },
        )
    }

    @Test
    fun usageWorkbookMarksOnlySaturdayClassesAsRestDayUse() {
        val target = Files.createTempFile("seed-2027-1-usages", ".xlsx")
        try {
            writeUsageWorkbook(target, db.allUsages(), db.classrooms(), db.semesters(), null, db.holidays().map { it.date }.toSet(), asOf = date("2026-12-18"))
            XSSFWorkbook(target.toFile()).use { book ->
                val form = book.getSheetAt(0)
                assertEquals("< 2027-1학기 실습실 사용신청서 목록 >", form.getRow(1).getCell(1).stringCellValue)
                val rows = (4..form.lastRowNum).map { form.getRow(it) }
                assertEquals(53, rows.size)
                fun values(name: String) = rows.single { it.getCell(5).stringCellValue == name }.let { row -> (1..13).map { cellText(row.getCell(it)) } }
                assertEquals(
                    listOf("2026-12-18", "정규수업", "3/2~6/17(화, 목)\n10:30~11:45", "명신관 103", "AI와융합비즈니스 (001분반)", "", "1", "", "", "라돋보기",
                        "학수번호 21105446-001 · 인원 미기재", "X", "진행중"),
                    values("AI와융합비즈니스 (001분반)"),
                )
                // 정규수업은 평일 공휴일(5/3·5/5·5/13)에 걸쳐도 X, 토요일 수업만 O
                assertEquals(4, rows.count { cellText(it.getCell(12)) == "O" })
                assertEquals("O", values("사례연구 (001분반)")[11])
            }
        } finally {
            Files.deleteIfExists(target)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun screensRenderWithTheNewTerm() {
        val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }
        val state = AppState(LocalOccupyApi(db), file)
        fun render(name: String) {
            val scene = ImageComposeScene(1600, 900, Density(1f)) { App(state, {}) }
            try {
                val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
                assertTrue(png != null && png.isNotEmpty(), "$name 화면이 그려지지 않았어요")
                assertEquals(null, state.error, "$name 화면에서 오류: ${state.error}")
                out?.let { Files.write(it.resolve("$name.png"), png) }
            } finally {
                scene.close()
            }
        }
        state.day = date("2027-03-08")
        assertEquals(db.semesters().single().id, state.semesterId)
        state.go(View.Week, room(M103).id)
        render("t01-week-m103")
        state.day = date("2027-03-06")
        state.go(View.Week, room(B504).id)
        render("t02-week-b504-saturday")
        listOf(View.Overview, View.Classes, View.Conflicts, View.Rooms, View.Semesters, View.Holidays).forEachIndexed { i, v ->
            state.go(v)
            render("t%02d-%s".format(i + 3, v.name.lowercase()))
        }
    }

    /** 앱에서 열어 볼 DB 파일 */
    @Test
    fun writesDatabaseFileWhenAsked() {
        val target = System.getenv("SEED_2027_1_DB_OUT")?.let { Path.of(it).toAbsolutePath() } ?: return
        check(!Files.exists(target)) { "$target 이(가) 이미 있어 덮어쓰지 않았어요. 지운 뒤 다시 실행해 주세요." }
        target.parent?.let(Files::createDirectories)
        OccupyService.open(target).use { Semester2027_1.load(it) }
    }
}
