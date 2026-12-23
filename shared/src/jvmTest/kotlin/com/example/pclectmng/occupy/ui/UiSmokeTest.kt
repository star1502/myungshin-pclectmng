package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.service.LocalOccupyApi

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.db.SaveResult
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.HolidayEntity
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.OccupyService
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.ui.common.DatePickerPopup
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.NavUnit
import com.example.pclectmng.occupy.ui.common.PrintPalette
import com.example.pclectmng.occupy.ui.common.ScreenPalette
import com.example.pclectmng.occupy.ui.export.PrintSheet
import com.example.pclectmng.occupy.ui.export.printPeriods
import com.example.pclectmng.occupy.ui.export.savePdf
import org.apache.pdfbox.Loader
import com.example.pclectmng.occupy.export.cellText
import com.example.pclectmng.occupy.export.writeUsageWorkbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import com.example.pclectmng.occupy.ui.export.renderPng
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

/**
 * 모든 화면을 창 없이 그려 보는 연기 시험. 그리다가 예외가 나면 실패한다.
 * UI_SNAPSHOT_DIR 환경 변수를 주면 화면마다 PNG를 그 폴더에 남긴다.
 */
class UiSmokeTest {
    private lateinit var file: Path
    private lateinit var state: AppState
    private lateinit var service: OccupyService
    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-ui", ".sqlite")
        Files.delete(file)
        SqliteConnector.open(file).use { seed(it) }
        service = OccupyService.openInteractive(file)
        state = AppState(LocalOccupyApi(service), file, onClose = service::close) // AppState.open을 쓰면 최근 파일 목록(사용자 설정)에 기록이 남으므로 쓰지 않는다.
    }

    @AfterTest
    fun tearDown() {
        state.close()
        Files.deleteIfExists(file)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun render(name: String, width: Int = 1600, height: Int = 900) {
        val scene = ImageComposeScene(width, height, Density(1f)) { App(state, {}) }
        try {
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty(), "$name 화면이 그려지지 않았어요")
            out?.let { Files.write(it.resolve("$name.png"), png) }
        } finally {
            scene.close()
        }
    }

    private val room301 get() = state.api.classrooms().first { it.name == "명신관 301 PC실" }

    @Test
    fun listCalendarAndOverviewNavigateIndependently() {
        state.go(View.List)
        state.jumpTo(d("2026-12-15"))
        assertEquals(View.List, state.view)
        assertTrue(state.monthlyList)
        assertEquals(d("2026-12-01")..d("2026-12-31"), state.viewRange)
        render("22-month-list")
        state.go(View.Classes)
        render("23-class-list")
        state.go(View.Overview)
        state.jumpTo(d("2026-12-20"))
        state.step(forward = true)
        assertEquals(d("2026-12-21"), state.day)
        assertEquals(state.day..state.day, state.viewRange)
        state.go(View.Week, room301.id)
        assertEquals(ReturnPoint(View.Overview, state.day), state.returnTo)
    }

    @Test
    fun pdfIncludesSundayAndFinalPartialPageInBothOrientations() {
        val periods = printPeriods(d("2026-12-15"), d("2026-12-22"))
        assertEquals(listOf(d("2026-12-15")..d("2026-12-21"), d("2026-12-22")..d("2026-12-22")), periods)
        for (portrait in listOf(true, false)) {
            val target = Files.createTempFile("print-test", ".pdf")
            try {
                savePdf(target, periods.size, portrait) { i ->
                    val range = periods[i]
                    val room = room301
                    val list = state.api.effectiveOccupancies(room.id, range.start, range.endInclusive)
                    renderPng(portrait) {
                        PrintSheet(room, range.start, list, emptySet(), "", "", PrintPalette, range.endInclusive, portrait)
                    }.also { bytes ->
                        if (i == 0 && portrait) out?.let { Files.write(it.resolve("24-portrait.png"), bytes) }
                    }
                }
                Loader.loadPDF(target.toFile()).use { doc ->
                    assertEquals(2, doc.numberOfPages)
                    doc.pages.forEach { page ->
                        assertEquals(portrait, page.mediaBox.height > page.mediaBox.width)
                        assertTrue(page.resources.xObjectNames.any())
                    }
                }
            } finally {
                Files.deleteIfExists(target)
            }
        }
    }

    @Test
    fun xlsxShowsOnlySelectedMonthAndEffectiveClassroom() {
        val selected = state.api.allUsages().filter { it.usageName == "파이썬 프로그래밍" }
        val target = Files.createTempFile("usage-test", ".xlsx")
        try {
            writeUsageWorkbook(target, selected, state.api.classrooms(), state.api.semesters(), d("2026-12-01"), state.api.holidays().map { it.date }.toSet(), asOf = d("2026-12-18"))
            XSSFWorkbook(target.toFile()).use { book ->
                // 신청서 목록: 2행 제목, 3~4행 머리글, 5행부터 신청(A열 번호)
                val form = book.getSheetAt(0)
                assertEquals("2026학년도 2학기 신청서 목록", form.sheetName)
                assertEquals("< 2026학년도 2학기 실습실 사용신청서 목록 > 2026년 12월", form.getRow(1).getCell(1).stringCellValue)
                assertEquals("신청서\n받은 날짜", form.getRow(2).getCell(1).stringCellValue)
                assertEquals(4, form.lastRowNum)
                val row = form.getRow(4)
                assertEquals(1.0, row.getCell(0).numericCellValue)
                assertEquals(
                    listOf(
                        "2026-08-12", "정규수업", "9/1~12/15(화, 목)\n9:00~11:50", "명신관 301 PC실", "파이썬 프로그래밍", "데이터사이언스전공",
                        "40", "", "027109312", "정하늘", "", "X", "완료",
                    ),
                    (1..13).map { cellText(row.getCell(it)) },
                    "정규수업은 9/24(목) 추석 연휴에 걸쳐도 주말·공휴일 사용이 아니다",
                )
                // 날짜별 일정: 고른 달의 실제 날짜만, 일시 변경은 바뀐 강의실로
                val rows = book.getSheetAt(1).drop(1)
                assertEquals(5, rows.size)
                assertTrue(rows.all { cellText(it.getCell(2)).startsWith("2026-12-") })
                val moved = rows.single { cellText(it.getCell(2)) == "2026-12-15" }
                assertEquals("1", cellText(moved.getCell(0)))
                assertTrue("302" in moved.getCell(6).stringCellValue)
                assertEquals("일시적으로 변경됨", moved.getCell(7).stringCellValue)
            }
        } finally {
            Files.deleteIfExists(target)
        }
    }

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun lockedFileDoesNotCloseTheWindowWhenSwitchingViewsOrOpeningDialogs() {
        state.day = d("2026-12-16")
        state.go(View.Week, room301.id)
        val usage = state.api.allUsages().first { it.usageName == "자료구조 (02분반)" }
        val rule = usage.roomOccupancies.first { DayOfWeek.WEDNESDAY in it.days }
        val target = PeekTarget(usage.id, rule.id, state.day)
        val scene = ImageComposeScene(1440, 900, Density(1f)) { App(state, {}) }
        try {
            scene.render().close()
            DriverManager.getConnection("jdbc:sqlite:$file").use { other ->
                other.createStatement().use { sql ->
                    sql.execute("BEGIN EXCLUSIVE")
                    try {
                        // 처음 여는 창과 이미 열린 창에서 새로 읽는 화면을 모두 확인한다.
                        render("locked-main")
                        for (view in View.entries) {
                            state.go(view)
                            scene.render().close()
                        }
                        state.go(View.List)
                        state.peekWhat = target
                        scene.render().close()
                        for (sheet in listOf(Sheet.Edit(target), Sheet.EditInfo(usage.id), Sheet.Cancel(target),
                            Sheet.BulkCancel(listOf(usage.id)), Sheet.NewBooking, Sheet.Export)) {
                            state.sheet = sheet
                            scene.render().close()
                            assertEquals(sheet, state.sheet)
                        }
                        assertEquals(0, state.revision)
                    } finally {
                        sql.execute("ROLLBACK")
                    }
                }
            }
            state.sheet = null
            state.go(View.Week)
            scene.render().close()
            assertEquals(usage, state.api.findUsage(usage.id))
        } finally {
            scene.close()
        }
    }

    @Test
    fun everyScreenRenders() {
        state.day = d("2026-12-16")
        state.go(View.Week, room301.id)
        val dataStructure = state.api.semesters().first().let { sem -> state.api.usagesOf(sem.id).first { it.usageName == "자료구조 (02분반)" } }
        val wed = dataStructure.roomOccupancies.first { DayOfWeek.WEDNESDAY in it.days }
        state.peekWhat = PeekTarget(dataStructure.id, wed.id, d("2026-12-16"))
        render("01-week-peek")
        // 하루만 시간을 바꾸면 상세에 일시 변경과 ‘원래대로’ 버튼이 나온다. 되돌리면 그 날짜의 변경이 없어진다.
        // 12/16은 원래 시간이 시험 대여와 겹쳐 되돌릴 때 막히므로, 같은 일정의 12/14를 바꾼다.
        val early = ScheduleEditRequest(wed.id, d("2026-12-14"), EditRange.ONLY, LocalTime(7, 0), LocalTime(8, 0), wed.classroomId, reason = "보강", seen = wed)
        assertEquals(emptyList(), state.saveNow("일정 변경 완료") { saveScheduleEdit(early) })
        render("24-peek-day-change")
        state.sheet = Sheet.Changes(listOf(dataStructure.id))
        render("25-change-history")
        state.sheet = null
        assertEquals(emptyList(), state.saveNow("원래대로 복원됨") { restoreOccurrence(wed.id, d("2026-12-14")) })
        assertEquals(emptyList(), state.api.findUsage(dataStructure.id)!!.roomOccupancies.first { it.id == wed.id }.deltas)
        // 월 보기: 정규수업은 빼고 대여만
        state.timetableMode = TimetableMode.MONTH
        render("18-month")
        state.timetableMode = TimetableMode.WEEK
        // 학기 보기: 한 학기 사용을 요일 열에 모아 보고, 기간 네 가지를 모두 그려 본다.
        state.timetableMode = TimetableMode.SEMESTER
        com.example.pclectmng.occupy.ui.week.TermPart.entries.forEach { part ->
            state.termPart = part
            render("27-term-${part.name.lowercase()}")
        }
        state.termPart = com.example.pclectmng.occupy.ui.week.TermPart.Regular
        state.timetableMode = TimetableMode.WEEK
        // 달력 버튼 팝업(Ctrl+G)
        state.datePicker = true
        render("19-date-picker")
        state.datePicker = false
        // 창이 낮으면 사이드바의 미니 달력을 숨긴다.
        render("20-week-short", 1600, 640)
        render("02-week-narrow", 1024, 720)
        state.peekWhat = null
        render("03-day-compact", 720, 720)
        state.sheet = Sheet.Edit(PeekTarget(dataStructure.id, wed.id, d("2026-12-16")))
        render("04-edit-scope")
        state.sheet = Sheet.Cancel(PeekTarget(dataStructure.id, wed.id, d("2026-12-16")))
        render("05-cancel-scope")
        state.sheet = Sheet.NewBooking
        render("06-booking")
        // 창이 좁으면 확인 칸이 입력란 아래로 내려간다.
        render("06-booking-medium", 1024, 720)
        render("06-booking-compact", 720, 560)
        // 시간표의 빈 칸에서 열면 그 날짜와 시간이 날짜 지정으로 채워져 있다.
        state.sheet = Sheet.NewBookingAt(d("2026-12-17"), LocalTime(14, 0), LocalTime(15, 0))
        render("26-booking-slot")
        render("26-booking-slot-compact", 720, 560)
        state.sheet = Sheet.Export
        render("07-export")
        // 월 보기·학기 보기에서 열면 내보내기도 월간·학기별로 시작한다.
        state.timetableMode = TimetableMode.MONTH
        render("07-export-month")
        state.timetableMode = TimetableMode.SEMESTER
        render("07-export-term")
        state.timetableMode = TimetableMode.WEEK
        state.sheet = null
        // 인쇄용 월간·학기별 시간표 한 장
        val monthSheet = renderPng { com.example.pclectmng.occupy.ui.export.PrintMonthSheet(state, room301, com.example.pclectmng.occupy.ui.week.loadMonth(state.api, room301, d("2026-12-16")), ScreenPalette) }
        out?.let { Files.write(it.resolve("15-print-month.png"), monthSheet) }
        val regular = d("2026-09-01")..d("2026-12-16")
        val termSheet = renderPng { com.example.pclectmng.occupy.ui.export.PrintTermSheet(state, room301, com.example.pclectmng.occupy.ui.week.loadTerm(state.api, room301, regular), regular, "2026학년도 2학기 · 정규학기", ScreenPalette) }
        out?.let { Files.write(it.resolve("15-print-term.png"), termSheet) }
        val week = state.api.effectiveOccupanciesBetween(d("2026-12-14"), d("2026-12-19")).filter { it.classroomId == room301.id }
        val suppressed = state.api.suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet()
        val print = renderPng { PrintSheet(room301, d("2026-12-14"), week, suppressed, "2026학년도 2학기 · 16주차", "", PrintPalette) }
        out?.let { Files.write(it.resolve("15-print.png"), print) }
        // 컬러로 내보내면 화면과 같은 Apple 캘린더 모양 블록
        val color = renderPng { PrintSheet(room301, d("2026-12-14"), week, suppressed, "2026학년도 2학기 · 16주차", "", ScreenPalette) }
        out?.let { Files.write(it.resolve("15-print-color.png"), color) }
        listOf(View.Overview, View.List, View.Conflicts, View.Rooms, View.Programs, View.Semesters, View.About, View.Holidays).forEachIndexed { i, v ->
            state.go(v)
            render("%02d-%s".format(i + 8, v.name.lowercase()))
        }
        // 확정 전 예약을 목록에서 열면 ‘확정’·‘정보 수정’ 버튼이 보인다.
        val pending = state.api.semesters().first().let { sem -> state.api.usagesOf(sem.id).first { it.isPending } }
        state.go(View.List)
        state.peekWhat = PeekTarget(pending.id)
        render("16-list-pending-peek")
        state.sheet = Sheet.EditInfo(pending.id)
        render("17-usage-info")
    }

    /** 팝업은 창 없는 장면에 그려지지 않아서 달력 팝업 내용만 따로 그려 본다. */
    @Test
    fun datePickerPopupRenders() {
        val semesters = state.api.semesters()
        @OptIn(ExperimentalComposeUiApi::class)
        val scene = ImageComposeScene(340, 440, Density(1f)) {
            CompositionLocalProvider(LocalPalette provides ScreenPalette) {
                Box(Modifier.padding(14.dp)) {
                    DatePickerPopup(d("2026-12-16"), d("2026-12-14")..d("2026-12-19"), semesters, NavUnit.Week, hoverRows = true, onPick = {}, onClose = {})
                }
            }
        }
        try {
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty(), "달력 팝업이 그려지지 않았어요")
            out?.let { Files.write(it.resolve("21-date-picker-popup.png"), png) }
        } finally {
            scene.close()
        }
    }

    @Test
    fun startScreenRenders() {
        @OptIn(ExperimentalComposeUiApi::class)
        val scene = ImageComposeScene(1600, 900, Density(1f)) { App(null, {}) }
        try {
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
            out?.let { if (png != null) Files.write(it.resolve("00-start.png"), png) }
        } finally {
            scene.close()
        }
    }

    // ---- 화면 설계와 비슷한 예시 데이터 ----

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    internal fun seed(db: SqliteConnector) {
        val sem = db.insertSemester(
            SemesterEntity(
                name = "2026학년도 2학기", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-16"),
                seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
            ),
        )
        db.insertSemester(
            SemesterEntity(
                name = "2026학년도 1학기", regularStartDate = d("2026-03-02"), regularEndDate = d("2026-06-19"),
                seasonalStartDate = d("2026-06-25"), seasonalEndDate = d("2026-07-15"),
                vacationStartDate = d("2026-07-16"), vacationEndDate = d("2026-08-31"),
            ),
        )
        listOf("2026-09-24" to "추석 연휴", "2026-09-25" to "추석", "2026-09-26" to "추석 연휴", "2026-10-03" to "개천절", "2026-10-05" to "대체공휴일(개천절)")
            .forEach { (date, name) -> db.insertHoliday(HolidayEntity(d(date), name)) }
        val rooms = listOf(
            Campus.CAMPUS_1 to ("명신관 301 PC실" to 45), Campus.CAMPUS_1 to ("명신관 302 PC실" to 40),
            Campus.CAMPUS_1 to ("순헌관 B104 멀티미디어실" to 30), Campus.CAMPUS_1 to ("진리관 210 실습실" to 36),
            Campus.CAMPUS_1 to ("새힘관 401 PC실" to 50), Campus.CAMPUS_2 to ("프라임관 205" to 30),
            Campus.CAMPUS_2 to ("프라임관 206" to 30), Campus.CAMPUS_2 to ("백주년기념관 601 PC실" to 60),
            Campus.CAMPUS_2 to ("과학관 B101 GIS실" to 24),
        ).map { (campus, nc) -> db.insertClassroom(ClassroomEntity(campus = campus, name = nc.first, capacity = nc.second)) }
        val r = rooms.associateBy { it.name }
        val p = listOf("Visual Studio Code", "Python 3.12", "SPSS 29", "Microsoft Office 2021", "Eclipse", "Power BI Desktop")
            .map { db.insertProgram(ProgramEntity(name = it)) }.associateBy { it.name }
        listOf("Visual Studio Code", "Python 3.12", "Microsoft Office 2021").forEach {
            db.installProgram(ClassroomProgramEntity(r.getValue("명신관 301 PC실").id, p.getValue(it).id, InstallType.DEFAULT, d("2026-02-20")))
        }
        db.installProgram(ClassroomProgramEntity(r.getValue("명신관 301 PC실").id, p.getValue("SPSS 29").id, InstallType.USER_INSTALLED, d("2026-03-02"), "정보전산팀"))
        rooms.drop(1).forEach { room -> db.installProgram(ClassroomProgramEntity(room.id, p.getValue("Microsoft Office 2021").id, InstallType.DEFAULT, d("2026-02-20"))) }

        fun usage(name: String, user: String, dept: String?, people: Int, type: UsageType = UsageType.REGULAR_CLASS, pending: Boolean = false, from: String = "2026-09-01", to: String = "2026-12-16") =
            RoomUsageEntity(usageType = type, isPending = pending, semesterId = sem.id, appliedOn = d("2026-08-12"), headcount = people, usageName = name, userName = user, department = dept, userContact = "027109312", startDate = d(from), endDate = d(to))

        fun weekly(room: String, from: String, to: String, vararg days: DayOfWeek) =
            listOf(RoomOccupancyEntity(usageId = RoomUsageId(0), days = days.toSet(), startDate = d("2026-09-01"), endDate = d("2026-12-16"), classroomId = r.getValue(room).id, startTime = t(from), endTime = t(to)))

        fun once(room: String, date: String, from: String, to: String) =
            listOf(RoomOccupancyEntity(usageId = RoomUsageId(0), days = setOf(d(date).dayOfWeek), startDate = d(date), endDate = d(date), classroomId = r.getValue(room).id, startTime = t(from), endTime = t(to)))

        fun add(u: RoomUsageEntity, o: List<RoomOccupancyEntity>, programs: Set<ProgramId> = emptySet(), reason: String? = null) =
            (db.createUsage(u, o, programs, reason) as SaveResult.Saved).value

        val mon = DayOfWeek.MONDAY
        val wed = DayOfWeek.WEDNESDAY
        add(usage("데이터베이스설계 (01분반)", "박지현", "컴퓨터과학전공", 42), weekly("명신관 301 PC실", "09:00", "10:15", mon, wed))
        add(usage("자료구조 (02분반)", "김숙명", "컴퓨터과학전공", 40), weekly("명신관 301 PC실", "10:30", "11:45", mon, wed), setOf(p.getValue("Visual Studio Code").id, p.getValue("Python 3.12").id, p.getValue("Eclipse").id))
        val web = add(usage("웹프로그래밍", "최수진", "소프트웨어융합전공", 38), weekly("명신관 301 PC실", "13:00", "14:15", mon, wed))
        val python = add(usage("파이썬 프로그래밍", "정하늘", "데이터사이언스전공", 40), weekly("명신관 301 PC실", "09:00", "11:50", DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))
        add(usage("인공지능개론", "이지은", "인공지능공학부", 36), weekly("명신관 301 PC실", "14:00", "15:15", DayOfWeek.THURSDAY))
        add(usage("통계학", "문하린", "통계학과", 36), weekly("명신관 302 PC실", "12:00", "13:15", DayOfWeek.TUESDAY))
        add(usage("회계원리", "배서연", "경영학부", 28), weekly("프라임관 205", "15:00", "16:15", mon))
        add(usage("TOEIC Speaking 모의시험", "이수민", "외국어교육원", 45, UsageType.EXAM_RENTAL, from = "2026-12-16", to = "2026-12-16"), once("명신관 301 PC실", "2026-12-16", "10:30", "12:00"), reason = "시험 준비")
        val webExam = add(usage("웹프로그래밍 기말고사", "최수진", "소프트웨어융합전공", 38, UsageType.EXAM_RENTAL, from = "2026-12-16", to = "2026-12-16"), once("명신관 301 PC실", "2026-12-16", "13:00", "15:00"), reason = "기말고사 대체")
        add(usage("컴퓨터활용 기말고사 (교양)", "윤가은", "교양교육원", 45, UsageType.EXAM_RENTAL, from = "2026-12-14", to = "2026-12-14"), once("명신관 301 PC실", "2026-12-14", "15:00", "16:50"))
        add(usage("교직원 엑셀 실무 교육", "오민지", "총무팀", 20, UsageType.NON_REGULAR_CLASS, from = "2026-12-15", to = "2026-12-15"), once("명신관 301 PC실", "2026-12-15", "13:30", "15:00"))
        add(usage("서울시 디지털 직무교육", "강도윤", "서울시인재개발원", 60, UsageType.EXTERNAL_RENTAL, from = "2026-12-14", to = "2026-12-19"), once("명신관 301 PC실", "2026-12-14", "18:00", "20:00") + once("명신관 301 PC실", "2026-12-19", "09:00", "17:00"))
        add(usage("동아리연합회 송년 행사", "유채원", "동아리연합회", 40, UsageType.EXTERNAL_RENTAL, pending = true, from = "2026-12-17", to = "2026-12-17"), once("명신관 301 PC실", "2026-12-17", "18:00", "20:00"))
        add(
            usage("고교생 코딩 캠프", "서지민", "서울시교육청", 40, UsageType.EXTERNAL_RENTAL, from = "2026-12-22", to = "2026-12-24"),
            listOf("2026-12-22", "2026-12-23", "2026-12-24").flatMap { once("명신관 301 PC실", it, "09:00", "17:00") },
        )
        add(usage("ITQ 자격시험 대비반", "한지수", "한국생산성본부", 30, UsageType.EXTERNAL_RENTAL, from = "2026-12-14", to = "2026-12-14"), once("프라임관 205", "2026-12-14", "15:30", "17:00"), reason = "시험 일정 확인 중")

        // 날짜별 변경 1건, 무시한 중복 1건은 남기고, 중복 2건은 처리할 것으로 둔다.
        db.editOccupancy(db.occupanciesOf(python).first { DayOfWeek.TUESDAY in it.days }.id, EditScope.OnlyDate(d("2026-12-15")), ScheduleChange(classroomId = r.getValue("명신관 302 PC실").id))
        db.suppressDuplicateOccupancies().filter { suppression -> db.occupanciesOf(webExam).none { it.id == suppression.occupancyId1 || it.id == suppression.occupancyId2 } }
            .forEach { db.unsuppressDuplicate(it.occupancyId1, it.occupancyId2) }
        check(db.suppressDuplicateOccupancies().size == 1 && db.occupanciesOf(web).isNotEmpty())
    }
}
