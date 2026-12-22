package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.service.LocalOccupyApi

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2.APPLICATIONS
import com.example.pclectmng.occupy.seed.Semester2026_2.BLOCKS
import com.example.pclectmng.occupy.seed.Semester2026_2.B504
import com.example.pclectmng.occupy.seed.Semester2026_2.C112
import com.example.pclectmng.occupy.seed.Semester2026_2.J201
import com.example.pclectmng.occupy.seed.Semester2026_2.M103
import com.example.pclectmng.occupy.seed.Semester2026_2.M104
import com.example.pclectmng.occupy.seed.Semester2026_2.M105
import com.example.pclectmng.occupy.seed.Semester2026_2.REGULAR
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.key
import com.example.pclectmng.occupy.seed.Semester2026_2.time
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.ui.common.PrintPalette
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.common.termLabel
import com.example.pclectmng.occupy.ui.export.PrintSheet
import com.example.pclectmng.occupy.export.cellText
import com.example.pclectmng.occupy.ui.export.renderPng
import com.example.pclectmng.occupy.export.writeUsageWorkbook
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import org.apache.poi.xssf.usermodel.XSSFCellStyle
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
 * 2026-2학기 예시 데이터([Semester2026_2])를 넣고 앱이 문제없이 동작하는지 본다.
 *
 * 환경 변수
 *  - SEED_DB_OUT: 이 경로에 예시 데이터와 업무일지의 예약·변경([Semester2026_2WorkLog])을 넣은 DB 파일을 만든다(이미 있으면 덮어쓰지 않고 실패).
 *  - UI_SNAPSHOT_DIR: 화면마다 PNG를 이 폴더에 남긴다.
 * 넣은 결과(남긴 중복·무시한 중복·뺀 자료)는 build/seed-2026-2-report.txt, 사용 목록 Excel은 build/seed-2026-2-usages.xlsx에 쓴다.
 */
class Semester2026_2SeedTest {
    @get:Rule val ui = OnUiThread()

    private lateinit var file: Path
    private lateinit var db: OccupyService
    private lateinit var report: SeedReport
    private val seeds = REGULAR + APPLICATIONS + BLOCKS

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-2026-2", ".db").also(Files::delete)
        db = OccupyService.open(file)
        report = Semester2026_2.load(db)
    }

    @AfterTest
    fun tearDown() {
        db.close()
        Files.deleteIfExists(file)
    }

    private fun usage(key: String): RoomUsageDTO = db.findUsage(report.created.getValue(key))!!
    private fun room(name: String) = db.classrooms().first { it.name == name }
    private fun on(roomName: String, day: String) = db.effectiveOccupancies(room(roomName).id, date(day), date(day))

    // ---------------------------------------------------------------------
    //  투입 결과
    // ---------------------------------------------------------------------

    @Test
    fun everythingIsLoadedWithoutUnexpectedConflicts() {
        assertEquals(emptyList(), report.unexpected.map { (s, c) -> "${key(s)}: ${c.size}건" }, "사유 없이 새 중복이 생긴 사용")

        val all = db.allUsages()
        assertEquals(seeds.size, all.size)
        assertEquals(seeds.groupingBy { it.type }.eachCount(), all.groupingBy { it.usageType }.eachCount())
        assertEquals(listOf("#21 사회복지조사론"), seeds.filter { it.canceled }.map(::key))
        assertEquals(1, all.count { it.isCanceled })
        assertEquals(seeds.sumOf { it.slots.size }, db.allOccupancies().size, "날짜별 변경은 세부내역을 늘리지 않는다")

        assertEquals(11, db.classrooms().size)
        assertEquals(Semester2026_2.ALL_PROGRAMS.toSet(), db.programs().map { it.name }.toSet())
        assertEquals(listOf("2026-2"), db.semesters().map { it.name })
        assertEquals(mapOf(2026 to 22, 2027 to 24), db.holidays().groupingBy { it.date.year }.eachCount())
        // 사용 기간은 세부내역의 처음~끝이다(화면의 사용 등록과 같다).
        all.forEach { u ->
            assertEquals(u.roomOccupancies.minOf { it.startDate } to u.roomOccupancies.maxOf { it.endDate }, u.startDate to u.endDate, u.usageName)
        }
        writeReport()
    }

    @Test
    fun conflictsLeftOnScreenAreExactlyTheKnownOnes() {
        val byId = db.allUsages().associateBy { it.id }
        val conflicts = db.conflicts()
        assertEquals(report.kept.sumOf { it.second.size }, conflicts.size)

        fun names(c: ConflictDTO) = setOf(byId.getValue(c.usageId1), byId.getValue(c.usageId2))
        val withBlock = conflicts.filter { c -> names(c).any { it.usageType == UsageType.BLOCK } }
        val others = conflicts - withBlock.toSet()

        // 입학시험 블록 × 정규수업 56회, × 대여 12회
        assertEquals(68, withBlock.size)
        assertEquals(56, withBlock.count { c -> names(c).any { it.usageType == UsageType.REGULAR_CLASS } })
        assertEquals(
            mapOf(
                "AI 바이브코딩 입문과정" to 2, "AI 바이브코딩 심화과정" to 1, "청년취업사관학교 AI 핵심과정" to 2,
                "청년취업사관학교 대학특성화분야 과정" to 2, "화학공장설계 보충수업" to 2, "기후환경연구및조사방법론" to 1,
                "통계와 융합연구2" to 1, "음악치료개별주제연구" to 1,
            ),
            withBlock.mapNotNull { c -> names(c).firstOrNull { it.usageType != UsageType.BLOCK && it.usageType != UsageType.REGULAR_CLASS } }
                .groupingBy { it.usageName }.eachCount(),
        )
        // 블록이 아닌 실제 겹침: 504 논사소 × 청년취업 6일, 105 첨단공학인의 밤 × 기초통계 1일
        assertEquals(
            mapOf(
                setOf("청년취업사관학교 대학특성화분야 과정", "논리적사고와소프트웨어 중간/기말고사") to 6,
                setOf("기초통계방법및연구 (001분반)", "첨단공학인의 밤") to 1,
            ),
            others.groupingBy { c -> names(c).map { it.usageName }.toSet() }.eachCount(),
        )
        // 무시한 것은 504 토요일 수업 2쌍뿐
        val suppressions = db.suppressDuplicateOccupancies()
        assertEquals(2, suppressions.size)
        assertTrue(suppressions.all { "토요일에 수업 2개씩" in it.reason })
    }

    // ---------------------------------------------------------------------
    //  예외(날짜별 변경·하루 취소)와 사용 취소
    // ---------------------------------------------------------------------

    @Test
    fun regularClassChangesAreApplied() {
        // #73 모바일로배우는영상제작: 11/25~12/14 월·수 11:00~14:00, 그 밖은 12:00~13:15
        fun mobile(day: String) = on(M103, day).filter { it.usageName == Semester2026_2.MOBILE }
        listOf("2026-11-25", "2026-11-30", "2026-12-02", "2026-12-07", "2026-12-09", "2026-12-14").forEach { d ->
            val o = mobile(d).single()
            assertEquals(time("11:00") to time("14:00"), o.startTime to o.endTime, d)
            assertTrue(o.exceptionId != null, d)
        }
        listOf("2026-11-23", "2026-12-16").forEach { d -> assertEquals(time("12:00") to time("13:15"), mobile(d).single().let { it.startTime to it.endTime }, d) }
        assertEquals(6, usage(Semester2026_2.MOBILE).roomOccupancies.sumOf { o -> o.deltas.count { it.type.name == "MODIFY" } })

        // #63: 12/21(16주차) 정규수업 대신 논사소 기말 풀타임
        assertEquals(listOf("논리적사고와소프트웨어 기말고사"), on(M103, "2026-12-21").map { it.usageName })
        // 12/14 명신관 103: 논사소 09~11, 모바일 11~14, 논사소 14~21이 맞물린다.
        assertEquals(
            listOf("09:00-11:00", "11:00-14:00", "14:00-21:00"),
            on(M103, "2026-12-14").map { "${it.startTime}-${it.endTime}" },
        )
        assertTrue(db.conflicts(room(M103).id, date("2026-12-07"), date("2026-12-21")).isEmpty())

        // 재무빅데이터분석: 12/10 종강 → 12/15·12/17 없음
        fun finance(day: String) = on(M105, day).filter { it.usageName == Semester2026_2.FINANCE }
        assertEquals(1, finance("2026-12-10").size)
        assertTrue(finance("2026-12-15").isEmpty() && finance("2026-12-17").isEmpty())

        // #48 행정행태론 중간고사: 09:30~14:00으로 연장(모든 건 변경)
        val exam = on(J201, "2026-10-20").single { it.usageName == "행정행태론 중간고사" }
        assertEquals(time("09:30") to time("14:00"), exam.startTime to exam.endTime)
        assertEquals(null, exam.exceptionId)

        // #21은 취소된 사용: 목록에는 '취소 포함'일 때만, 시간표에는 없다.
        val sem = db.semesters().single().id
        assertTrue(on(J201, "2026-10-24").isEmpty())
        assertTrue(db.usagesOf(sem).none { it.isCanceled })
        assertEquals(1, db.usagesOf(sem, includeCanceled = true).count { it.isCanceled })
        assertEquals(listOf("사회복지조사론"), on(J201, "2026-10-18").map { it.usageName })
    }

    @Test
    fun blockIsStoredAndShownAsItsOwnKind() {
        val day = on(M103, "2026-11-19")
        val block = day.single { it.usageType == UsageType.BLOCK }
        assertEquals("전체시간 대여불가 (입학시험)", block.usageName)
        assertEquals(time("08:00") to time("22:00"), block.startTime to block.endTime)
        assertEquals(Kind.Block, kindOf(block.usageType, block.isPending))
        assertEquals(Kind.External, kindOf(UsageType.EXTERNAL_RENTAL, false))
        // 창학 실습실은 블록 대상이 아니다.
        assertTrue(on(C112, "2026-11-19").none { it.usageType == UsageType.BLOCK })
        // TOPCIT(분홍 칸)도 블록, 504 블록 날의 토요일 수업은 그대로 보인다.
        assertEquals(3, db.effectiveOccupanciesBetween(date("2026-10-10"), date("2026-10-10")).count { it.usageName == "제26회 TOPCIT 정기평가" })
        assertEquals(5, on(B504, "2026-11-21").size)
    }

    @Test
    fun reassignedApplicationWouldHaveConflictedInItsRequestedRoom() {
        // #18 약학실습 4는 명신관 104로 신청했다가 창학 B112로 옮겼다. 104였다면 목요일 수업과 겹친다.
        val pharm = usage("#18 약학실습 4")
        val before = db.allUsages().size
        val inM104 = pharm.copy(id = com.example.pclectmng.occupy.model.RoomUsageId(0), roomOccupancies = pharm.roomOccupancies.map { it.copy(classroomId = room(M104).id, deltas = emptyList()) })
        val conflicts = db.previewUsageConflicts(inM104)
        val names = conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.mapNotNull { db.findUsage(it)?.usageName }.toSet()
        assertEquals(setOf("시스템보안 (001분반)", "기초해킹실습 (001분반)"), names)
        assertEquals(before, db.allUsages().size, "미리보기는 아무것도 저장하지 않는다")
    }

    @Test
    fun dataTheBookingScreenWouldWarnAbout() {
        val rooms = db.classrooms().associateBy { it.id }
        val active = db.allUsages().filterNot { it.isCanceled }
        // 정원보다 많은 인원: #11(진리관 201 41석에 50명), #45(창학 B112 41석·B113-B 42석에 50명, 절반씩)
        val over = active.filter { u -> u.roomOccupancies.any { (u.headcount ?: 0) > rooms.getValue(it.classroomId).capacity } }.map { it.usageName }.toSet()
        assertEquals(setOf("교직이수자 교직 적성 및 인성 검사", "신흥안보와국제개발 중간고사"), over)
        // 필요한 프로그램이 없는 실습실: #54 AMOS, #56 R(둘 다 진리관 201)
        val missing = active.flatMap { u ->
            u.roomOccupancies.map { rooms.getValue(it.classroomId) }.distinct().flatMap { r ->
                u.usingPrograms.filter { p -> r.programs.none { it.id == p.id } }.map { "${u.usageName} · ${r.name} · ${it.name}" }
            }
        }.toSet()
        assertEquals(setOf("통계와 융합연구2 · 진리관 201 · AMOS", "기후환경연구및조사방법론 · 진리관 201 · R"), missing)
    }

    // ---------------------------------------------------------------------
    //  화면: 창 없이 그려 본다.
    // ---------------------------------------------------------------------

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun everyScreenRendersWithSemesterData() {
        val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }
        val state = AppState(LocalOccupyApi(db), file)
        fun render(name: String, width: Int = 1600, height: Int = 900) {
            val scene = ImageComposeScene(width, height, Density(1f)) { App(state, {}) }
            try {
                val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
                assertTrue(png != null && png.isNotEmpty(), "$name 화면이 그려지지 않았어요")
                assertEquals(null, state.error, "$name 화면에서 오류: ${state.error}")
                out?.let { Files.write(it.resolve("$name.png"), png) }
            } finally {
                scene.close()
            }
        }

        // 입학시험 블록 주간(명신관 103) + 블록 상세
        state.day = date("2026-11-19")
        state.go(View.Week, room(M103).id)
        render("s01-week-m103-block")
        val block = on(M103, "2026-11-19").single { it.usageType == UsageType.BLOCK }
        state.peekWhat = PeekTarget(block.usageId, block.occupancyId, date("2026-11-19"))
        render("s02-week-m103-block-peek")
        state.peekWhat = null
        // 기말고사 주간(명신관 103): 날짜별 변경 + 논사소
        state.day = date("2026-12-14")
        state.go(View.Week, room(M103).id)
        render("s03-week-m103-finals")
        val mobile = on(M103, "2026-12-14").single { it.usageName == Semester2026_2.MOBILE }
        state.peekWhat = PeekTarget(mobile.usageId, mobile.occupancyId, date("2026-12-14"))
        render("s04-week-m103-modified-peek")
        state.peekWhat = null
        // 504: 토요일 겹침 + 논사소 × 청년취업 중복
        state.day = date("2026-12-09")
        state.go(View.Week, room(B504).id)
        render("s05-week-b504-conflicts")
        // 일요일 대여가 있는 주(진리관 201, 10/18)
        state.day = date("2026-10-18")
        state.go(View.Week, room(J201).id)
        render("s06-week-j201-sunday")
        // 좁은 창
        state.day = date("2026-11-19")
        state.go(View.Week, room(M105).id)
        render("s07-week-m105-narrow", 1024, 720)
        render("s08-day-m105-compact", 720, 720)

        state.day = date("2026-11-19")
        listOf(View.Overview, View.List, View.Conflicts, View.Rooms, View.Programs, View.Semesters, View.Holidays).forEachIndexed { i, v ->
            state.go(v)
            render("s%02d-%s".format(i + 10, v.name.lowercase()))
        }
        // 취소된 사용과 블록의 목록 상세·정보 수정
        state.go(View.List)
        state.peekWhat = PeekTarget(usage("#21 사회복지조사론").id)
        render("s20-list-canceled-peek")
        state.peekWhat = PeekTarget(block.usageId)
        state.sheet = Sheet.EditInfo(block.usageId)
        render("s21-block-usage-info")
        state.sheet = Sheet.NewBooking
        render("s22-booking")
        state.sheet = Sheet.Export
        render("s23-export")
        state.sheet = null

        // 인쇄용 주간표(흑백): 블록 주간
        val monday = date("2026-11-16")
        val week = db.effectiveOccupancies(room(M103).id, monday, date("2026-11-21"))
        val suppressed = db.suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet()
        val term = termLabel(db.semesters(), (0..5).map { monday.plus(it, DateTimeUnit.DAY) })
        assertEquals("2026-2 · 11–12주차", term)
        val print = renderPng { PrintSheet(room(M103), monday, week, suppressed, term, "", PrintPalette) }
        assertTrue(print.isNotEmpty())
        out?.let { Files.write(it.resolve("s24-print-m103-block.png"), print) }
    }

    // ---------------------------------------------------------------------
    //  사용 목록 Excel: 원본 사용신청서 목록과 같은 양식
    // ---------------------------------------------------------------------

    @Test
    fun usageWorkbookFollowsTheApplicationListForm() {
        val target = Path.of("build/seed-2026-2-usages.xlsx")
        val all = db.allUsages()
        writeUsageWorkbook(target, all, db.classrooms(), db.semesters(), null, db.holidays().map { it.date }.toSet(), asOf = date("2026-12-18"))
        XSSFWorkbook(target.toFile()).use { book ->
            val form = book.getSheetAt(0)
            assertEquals(listOf("2026-2학기 신청서 목록", "날짜별 일정"), book.map { it.sheetName })
            assertEquals("< 2026-2학기 실습실 사용신청서 목록 >", form.getRow(1).getCell(1).stringCellValue)
            assertEquals(
                listOf("신청서\n받은 날짜", "수업 구분", "사용 기간", "배정 실습실", "교과목명/행사명", "학과/부서", "사용인원수",
                    "작성자", "연락처", "담당 교수", "비고", "주말·공휴일\n사용 포함", "진행상황"),
                (1..13).map { form.getRow(2).getCell(it).stringCellValue },
            )
            val rows = (4..form.lastRowNum).map { r -> form.getRow(r) }
            assertEquals(all.size, rows.size)
            assertEquals((1..all.size).map { "$it" }, rows.map { cellText(it.getCell(0)) })
            val applied = rows.map { cellText(it.getCell(1)) }
            assertEquals(applied.sorted(), applied, "신청서 받은 날짜 순")
            fun row(name: String) = rows.single { it.getCell(5).stringCellValue == name }
            fun values(name: String) = (1..13).map { cellText(row(name).getCell(it)) }

            // 원본 신청서 목록 5행(#1)과 같은 값: 작성자는 신청서 작성자, 담당 교수는 사용자
            assertEquals(
                listOf("2026-07-30", "정규수업 외", "9/2~12/30(수)\n13:00~18:00", "창학 B113-A", "AI활용 비즈니스 마스터 클래스(8,9,10,11기)",
                    "미래교육원 교학팀", "28", "배딸기", "7101234", "길병아리", "신청서 #1", "X", "진행중"),
                values("AI활용 비즈니스 마스터 클래스(8,9,10,11기)"),
            )
            // 토요일 매주 반복: 두 강의실을 줄바꿈으로. 일자 지정 신청이 아니므로 주말·공휴일 사용은 X이고 칠하지 않는다.
            val english = "2026 서울 초/중등 영어교사 연수"
            assertEquals(
                listOf("10/17~11/14(토)\n8:30~16:00", "프라임관 B203\n프라임관 B204", "X", "완료"),
                values(english).let { listOf(it[2], it[3], it[11], it[12]) },
            )
            for (col in listOf(3, 4)) assertEquals(null, (row(english).getCell(col).cellStyle as XSSFCellStyle).fillForegroundXSSFColor)
            assertEquals(null, (row("AI활용 비즈니스 마스터 클래스(8,9,10,11기)").getCell(3).cellStyle as XSSFCellStyle).fillForegroundXSSFColor)
            // 날짜 지정(원본 신청서 목록과 같은 표기)
            assertEquals("10/22(목), 10/23(금)\n17:00~20:30", values("교직 적성 및 인성 검사")[2])
            assertEquals(listOf("11/14(토), 12/29(화)\n10:00~18:00", "O", "진행중"), values("실무 AI TOOL 특강").let { listOf(it[2], it[11], it[12]) })
            // 요일마다 강의실이 다른 같은 기간의 매주 반복은 한 줄로 합친다.
            assertEquals(
                listOf("11/3~2/25(화, 수, 목)\n9:00~18:00", "창학 B113-A\n창학 B112"),
                values("청년취업사관학교 AI 융합과정").let { listOf(it[2], it[3]) },
            )
            // 학기가 시작한 해가 아니면 연도를 붙인다.
            assertEquals("2027년 1/4~1/15(월~금)\n13:00~17:00", values("자격취득단기특강_SQLD")[2])
            // 정규수업: 신청서가 없으니 작성자는 비우고, 사용자(교수)를 담당 교수로
            val regular = values("AI와융합비즈니스 (001분반)")
            assertEquals(listOf("정규수업", "", "라돋보기"), listOf(regular[1], regular[7], regular[9]))
            assertTrue(rows.any { it.getCell(2).stringCellValue == "대여불가" })
            // 주말·공휴일: 일자 지정 신청만 판정하므로 매주 반복 신청은 토요일이나 평일 공휴일(9/24 추석 연휴)에 걸쳐도 X
            assertEquals("X", regular[11], "화·목 정규수업은 9/24(목)에 걸쳐도 X")
            assertEquals("X", values("사례연구 (001분반)")[11], "토요일 정규수업도 매주 반복이라 X")
            assertEquals(listOf("9/10~11/19(목)\n16:00~21:00", "X"), values("AI ART 뇌건강지도사과정").let { listOf(it[2], it[11]) })
        }
    }

    // ---------------------------------------------------------------------
    //  앱에서 열어 볼 DB 파일
    // ---------------------------------------------------------------------

    @Test
    fun writesDatabaseFileWhenAsked() {
        val target = System.getenv("SEED_DB_OUT")?.let { Path.of(it).toAbsolutePath() } ?: return
        check(!Files.exists(target)) { "$target 이(가) 이미 있어 덮어쓰지 않았어요. 지운 뒤 다시 실행해 주세요." }
        target.parent?.let(Files::createDirectories)
        OccupyService.open(target).use { Semester2026_2WorkLog.load(it, Semester2026_2.load(it)) }
    }

    /** 사람이 읽는 투입 결과. */
    private fun writeReport() {
        val rooms = db.classrooms().associate { it.id to it.name }
        val usages = db.allUsages().associateBy { it.id }
        fun line(c: ConflictDTO) = "  ${c.date} ${rooms[c.classroomId]}  " +
            "${usages[c.usageId1]?.usageName} ${c.startTime1}-${c.endTime1}  ×  ${usages[c.usageId2]?.usageName} ${c.startTime2}-${c.endTime2}"
        val text = buildString {
            val all = db.allUsages()
            appendLine("2026-2 예시 데이터: 사용 ${all.size}건 (취소 ${all.count { it.isCanceled }}), 세부내역 ${db.allOccupancies().size}개, 날짜별 예외 ${all.sumOf { u -> u.roomOccupancies.sumOf { it.deltas.size } }}개")
            appendLine("유형별: " + all.groupingBy { it.usageType.label }.eachCount())
            appendLine()
            appendLine("== '중복' 화면에 남긴 중복 (${report.kept.sumOf { it.second.size }})")
            report.kept.forEach { (s, cs) -> appendLine("* ${key(s)} — ${cs.size}"); cs.forEach { appendLine(line(it)) } }
            appendLine()
            appendLine("== 사유로 무시한 중복 (${report.suppressed.sumOf { it.second.size }})")
            report.suppressed.forEach { (s, cs) -> appendLine("* ${key(s)} — ${cs.size} [${s.suppressReason}]") }
            appendLine()
            appendLine("== 넣지 않은 자료")
            Semester2026_2.EXCLUDED.forEach { appendLine("* $it") }
        }
        Files.createDirectories(Path.of("build"))
        Files.writeString(Path.of("build/seed-2026-2-report.txt"), text)
    }
}
