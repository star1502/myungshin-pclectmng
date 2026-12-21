package com.example.pclectmng.occupy.seed

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.weekOfTerm
import com.example.pclectmng.occupy.export.cellText
import com.example.pclectmng.occupy.export.writeUsageWorkbook
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2.B504
import com.example.pclectmng.occupy.seed.Semester2026_2.C112
import com.example.pclectmng.occupy.seed.Semester2026_2.C113A
import com.example.pclectmng.occupy.seed.Semester2026_2.C113B
import com.example.pclectmng.occupy.seed.Semester2026_2.J201
import com.example.pclectmng.occupy.seed.Semester2026_2.M103
import com.example.pclectmng.occupy.seed.Semester2026_2.M104
import com.example.pclectmng.occupy.seed.Semester2026_2.M105
import com.example.pclectmng.occupy.seed.Semester2026_2.P203
import com.example.pclectmng.occupy.seed.Semester2026_2.P204
import com.example.pclectmng.occupy.seed.Semester2026_2.S217
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.key
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.View
import kotlinx.datetime.DayOfWeek
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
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
    @get:Rule val ui = OnUiThread()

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
        assertTrue(all.all { it.headcount == 1 && Regex("""학정번호 \d{8}-\d{3} · 인원 미기재""").matches(it.memo.orEmpty()) })
        // 학정번호 하나에 수업 1건
        assertEquals(53, all.map { it.memo }.distinct().size)
        assertTrue(all.all { u -> u.usageName.endsWith("(${u.memo.orEmpty().substring(14, 17)}분반)") })

        // 강의실마다 PDF 한 쪽: 쪽에 적힌 학정번호의 수
        val rooms = db.classrooms().associate { it.id to it.name }
        assertEquals(
            mapOf(M103 to 5, M104 to 8, M105 to 6, B504 to 3, S217 to 7, J201 to 3, C112 to 1, C113A to 3, C113B to 2, P204 to 11, P203 to 4),
            all.groupingBy { u -> rooms.getValue(u.roomOccupancies.map { it.classroomId }.distinct().single()) }.eachCount(),
        )
        // 담당 교수가 비어 있는 수업은 사용자가 ‘미기재’
        assertEquals(
            listOf(
                "3D CAD Ⅰ (002분반)", "AI INNOVATOR 양성과정 (001분반)", "경영과학1 (001분반)", "경영과학1 (002분반)",
                "경영데이터분석워크숍(캡스톤디자인) (001분반)", "모바일로배우는영상제작 (001분반)", "상업교수법 (001분반)", "상업교육론 (001분반)",
                "웹프로그래밍첫걸음 (001분반)", "통계와융합연구I (001분반)",
            ),
            all.filter { it.userName == Semester2027_1.NO_PROFESSOR }.map { it.usageName }.sorted(),
        )

        // 주마다 같은 시간표: 요일마다 16번, 모두 개강일~종강일 안이다.
        assertEquals(Semester2027_1.REGULAR.sumOf { it.slots.size }, db.allOccupancies().size)
        val occurrences = db.effectiveOccupanciesBetween(date("2027-01-01"), date("2027-12-31"))
        assertEquals(Semester2027_1.REGULAR.sumOf { seed -> seed.slots.sumOf { it.days.size } } * 16, occurrences.size)
        assertEquals(date("2027-03-02") to date("2027-06-21"), occurrences.minOf { it.date } to occurrences.maxOf { it.date })
        assertTrue(occurrences.groupingBy { Triple(it.occupancyId, it.date.dayOfWeek, it.startTime) }.eachCount().values.all { it == 16 })

        // 남은 중복은 없고, 무시한 것은 백주년 504 토요일 오후 수업 1쌍(토요일 16번)뿐이다.
        assertEquals(emptyList(), db.conflicts())
        assertEquals(listOf(16), report.suppressed.map { it.second.size })
        val suppression = db.suppressDuplicateOccupancies().single()
        assertTrue("토요일 오후 수업이 2개" in suppression.reason)
    }

    @Test
    fun timetableFollowsThePdf() {
        fun day(roomName: String, date: String) = on(roomName, date).map { "${it.startTime}-${it.endTime} ${it.usageName} ${it.userName}" }
        // 개강일 3/2(화) 명신관 103
        assertEquals(listOf("10:30-11:45 모바일로배우는영상제작 (001분반) 미기재"), day(M103, "2027-03-02"))
        // 삼일절(월)은 개강 전이라 수업이 없고, 월요일 수업은 3/8부터 종강일 6/21(월)까지다.
        val monday = listOf("12:00-13:15 환대산업재무분석 (001분반) 섭달팽이", "13:30-14:45 미디어글쓰기 (001분반) 갈두루미", "15:00-16:15 미디어글쓰기 (002분반) 갈두루미")
        assertTrue(on(M103, "2027-03-01").isEmpty())
        assertEquals(monday, day(M103, "2027-03-08"))
        assertEquals(monday, day(M103, "2027-06-21"))
        assertTrue(on(M103, "2027-06-22").isEmpty())
        // 공휴일(5/5 어린이날, 수)에도 매주 반복 그대로다.
        assertEquals(monday, day(M103, "2027-05-05"))

        // 50분씩 끊겨 적힌 수업은 끊긴 시간마다 따로 들어간다.
        assertEquals(
            listOf(
                "10:00-10:50 AI뷰티일러스트레이션(캡스톤디자인) (001분반) 맹등대", "11:00-11:50 AI뷰티일러스트레이션(캡스톤디자인) (001분반) 맹등대",
                "15:00-16:15 소셜미디어와빅데이터 (001분반) 단까치", "19:00-21:50 시장조사와R실습 (002분반) 국거북이",
            ),
            day(M104, "2027-03-08"),
        )
        assertEquals(
            listOf(
                "09:00-10:15 객체지향프로그래밍 (001분반) 미눈사람", "10:30-11:45 객체지향프로그래밍 (002분반) 미눈사람",
                "17:00-17:50 상업교수법 (001분반) 미기재", "18:00-18:50 상업교수법 (001분반) 미기재", "19:00-19:50 상업교수법 (001분반) 미기재",
            ),
            day(M104, "2027-03-04"),
        )
        assertEquals(
            listOf(
                "13:00-16:50 CAD및3D프린팅(캡스톤디자인) (001분반) 서문북극곰",
                "17:00-17:50 상업교육론 (001분반) 미기재", "18:00-18:50 상업교육론 (001분반) 미기재", "19:00-19:50 상업교육론 (001분반) 미기재",
            ),
            day(M104, "2027-03-05"),
        )
        // 창학 B112는 월~금 종일 한 수업
        (8..12).forEach { assertEquals(listOf("09:00-18:00 AI INNOVATOR 양성과정 (001분반) 미기재"), day(C112, "2027-03-%02d".format(it))) }
        assertTrue(on(C112, "2027-03-13").isEmpty())
        // 백주년 504 토요일: 오전 1개, 오후 2개
        assertEquals(
            listOf("09:00-13:50 기초통계학 (001분반) 범물뿌리개", "14:00-18:50 시스템안전보건경영론 (001분반) 설두더지", "14:00-18:50 근로관계와노동법 (001분반) 모돛단배"),
            day(B504, "2027-03-06"),
        )
        // 그 밖의 강의실에서 하루씩
        assertEquals(
            listOf("10:00-12:50 잠재변인모형I (001분반) 야장수풍뎅이", "13:30-14:45 인문학도를위한코딩 (001분반) 애사마귀", "19:00-21:50 환경통계학 (001분반) 석물개"),
            day(S217, "2027-03-08"),
        )
        assertEquals(listOf("13:30-14:45 인문학도를위한코딩 (001분반) 애사마귀", "20:10-21:50 유아교육양적연구방법 (001분반) 나잠자리"), day(S217, "2027-03-03"))
        assertEquals(listOf("10:00-12:50 양적연구방법론II (001분반) 복호루라기"), day(J201, "2027-03-05"))
        assertEquals(listOf("09:30-12:20 의생명정보학 (001분반) 감너구리", "14:00-16:50 의생명정보학 (002분반) 감너구리"), day(C113A, "2027-03-05"))
        assertEquals(listOf("10:00-12:50 3D CAD Ⅰ (002분반) 미기재"), day(C113B, "2027-03-02"))
        assertEquals(listOf("10:00-12:50 3D CAD Ⅰ (001분반) 승비둘기"), day(C113B, "2027-03-04"))
        assertEquals(
            listOf("11:00-12:50 서피스패턴디자인 (001분반) 아나비", "14:00-16:50 공예CADⅠ (001분반) 아나비", "18:20-21:20 인공지능과데이터사이언스 (001분반) 반바람개비"),
            day(P204, "2027-03-03"),
        )
        assertEquals(
            listOf("10:00-12:50 통계와융합연구I (001분반) 미기재", "13:00-14:50 재료과학을위한파이썬 (001분반) 노펭귄", "15:00-16:15 경영데이터분석워크숍(캡스톤디자인) (001분반) 미기재"),
            day(P204, "2027-03-04"),
        )
        assertEquals(listOf("14:00-17:50 메타크래프트 (001분반) 대단풍잎", "18:20-21:20 PYTHON응용 (001분반) 길반딧불"), day(P203, "2027-03-08"))
        assertEquals(listOf("12:00-14:50 한국의정치와외교 (001분반) 기기러기"), day(M105, "2027-03-04").drop(1))
    }

    @Test
    fun usageWorkbookDoesNotMarkWeeklyClassesAsRestDayUse() {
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
                    listOf("2026-12-18", "정규수업", "3/2~6/17(화, 목)\n9:00~10:15", "명신관 104", "객체지향프로그래밍 (001분반)", "", "1", "", "", "미눈사람",
                        "학정번호 21002103-001 · 인원 미기재", "X", "진행중"),
                    values("객체지향프로그래밍 (001분반)"),
                )
                // 주말·공휴일은 일자 지정 신청만 판정한다. 매주 반복인 정규수업은 평일 공휴일(5/3·5/5·5/13)이나 토요일에 걸쳐도 X
                assertEquals(0, rows.count { cellText(it.getCell(12)) == "O" })
                assertEquals("X", values("기초통계학 (001분반)")[11], "토요일 정규수업")
                assertEquals("X", values("AI INNOVATOR 양성과정 (001분반)")[11])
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
        state.go(View.Week, room(M104).id)
        render("t01-week-m104")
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
