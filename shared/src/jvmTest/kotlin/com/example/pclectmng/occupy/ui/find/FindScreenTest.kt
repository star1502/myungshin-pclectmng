package com.example.pclectmng.occupy.ui.find

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.ReturnPoint
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.UiSmokeTest
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.week.TermPart
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 빈 강의실 찾기 화면을 창 없이 그려, 고른 날짜·요일의 사용이 모두 보이는지와 판정·등록 단추를 확인한다.
 * 자료는 [UiSmokeTest]의 2026-2 시험 자료(정규학기 9/1~12/16)를 쓴다.
 */
@OptIn(ExperimentalComposeUiApi::class)
class FindScreenTest {
    @get:Rule val ui = OnUiThread()

    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }
    private lateinit var file: Path
    private lateinit var service: OccupyService
    private lateinit var state: AppState

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-find", ".sqlite")
        Files.delete(file)
        SqliteConnector.open(file).use { UiSmokeTest().seed(it) }
        service = OccupyService.openInteractive(file)
        state = AppState(LocalOccupyApi(service), file, onClose = service::close)
        state.day = d("2026-12-16")
    }

    @AfterTest
    fun tearDown() {
        state.close()
        Files.deleteIfExists(file)
    }

    /** 그린 화면의 글자 칸들. [name]을 주고 UI_SNAPSHOT_DIR가 있으면 PNG도 남긴다. */
    private fun texts(name: String? = null): List<String> {
        val scene = ImageComposeScene(1600, 1400, Density(1f)) { App(state, {}) }
        try {
            repeat(3) { scene.render() }
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
            if (name != null && png != null) out?.let { Files.write(it.resolve("$name.png"), png) }
            return nodes(scene).mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } }
        } finally {
            scene.close()
        }
    }

    private fun nodes(scene: ImageComposeScene): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return scene.semanticsOwners.flatMap { all(it.rootSemanticsNode) }
    }

    /** 글자가 [label]인 칸을 감싼 누를 수 있는 칸을 누른다. */
    private fun click(label: String) {
        val scene = ImageComposeScene(1600, 1400, Density(1f)) { App(state, {}) }
        try {
            repeat(3) { scene.render() }
            val node = nodes(scene).first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
            val target = generateSequence(node) { it.parent }.first { it.config.getOrNull(SemanticsActions.OnClick) != null }
            target.config[SemanticsActions.OnClick].action?.invoke()
        } finally {
            scene.close()
        }
    }

    @Test
    fun byDateShowsEveryUseOfEachChosenDayOnItsOwnLine() {
        state.go(View.FindVacant)
        assertEquals(listOf(d("2026-12-16")), state.find.dates)
        state.find.addDate(d("2026-12-15"))
        val shown = texts("40-find-dates")
        // 찾는 시간을 적기 전에도 고른 날의 사용이 모두 보인다. 12/15의 파이썬은 그날만 302로 옮겨졌다.
        listOf("교직원 엑셀 실무 교육", "(일시적으로 변경됨) 파이썬 프로그래밍", "통계학", "TOEIC Speaking 모의시험", "웹프로그래밍 기말고사", "데이터베이스설계 (01분반)")
            .forEach { name -> assertTrue(shown.any { name in it }, "$name 사용이 보이지 않아요: $shown") }
        assertTrue("15 화" in shown && "16 수" in shown, "날짜마다 한 줄씩 나뉘지 않았어요: $shown")
        // 고르지 않은 날(12/14, 12/17)의 사용은 나오지 않는다.
        assertFalse(shown.any { "컴퓨터활용 기말고사 (교양)" in it || "동아리연합회 송년 행사" in it }, "$shown")
        // 두 날 모두 사용이 없는 강의실은 한 줄로 접는다.
        assertTrue("2일 모두 사용 없음" in shown)
    }

    @Test
    fun byDateJudgesEveryRoomForAllChosenDays() {
        state.go(View.FindVacant)
        state.find.addDate(d("2026-12-14"))
        state.find.from = "10:00"
        state.find.to = "12:00"
        state.find.people = "30"
        val shown = texts("41-find-dates-search")
        assertTrue(shown.any { it.startsWith("명신관 301 PC실") && it.endsWith("14일·16일 사용 중") }, "명신관 301은 월·수 10:30에 자료구조가 있어요: $shown")
        // 정원이 모자란 곳은 접힌 ‘조건 안 맞음’ 묶음에 까닭과 함께 한 줄로 적힌다.
        assertTrue(shown.any { "과학관 B101 GIS실 정원 24석" in it }, "과학관 B101(24석)에는 30명이 들어가지 않아요: $shown")
        assertFalse(shown.any { it.startsWith("과학관 B101 GIS실 24석") }, "접힌 묶음의 강의실은 줄로 그리지 않는다: $shown")
        // 이틀 모두 비어 있는 곳이 맨 위 묶음이다.
        assertTrue("2일 모두 비어 있음" in shown && "7곳" in shown, "$shown")
        assertTrue(shown.any { it.startsWith("명신관 302 PC실") }, "$shown")

        click("2일 모두 이 시간으로 등록")
        val sheet = state.sheet as Sheet.NewBookingAt
        assertEquals(d("2026-12-14"), sheet.date)
        assertEquals(setOf(d("2026-12-16")), sheet.extraDates)
        assertEquals(LocalTime(10, 0) to LocalTime(12, 0), sheet.start to sheet.end)
        assertEquals(30, sheet.headcount)
        assertTrue(sheet.weekdays.isEmpty())
    }

    @Test
    fun byDateNamesRoomsTakenOnOnlyOneOfTheDays() {
        state.go(View.FindVacant)
        state.find.addDate(d("2026-12-17"))
        state.find.from = "10:00"
        state.find.to = "12:00"
        val shown = texts()
        // 수업은 12/16에 끝나서 12/17의 301은 10~12시가 비어 있다.
        assertTrue(shown.any { it.startsWith("명신관 301 PC실") && it.endsWith("16일 사용 중") }, "$shown")
    }

    @Test
    fun byWeekdayShowsEveryUseOfTheWeekdayInThePeriod() {
        state.go(View.FindVacant)
        state.find.byWeekday = true
        assertEquals(setOf(DayOfWeek.WEDNESDAY), state.find.weekdays)
        assertEquals(TermPart.Regular, state.find.part)
        state.find.toggleWeekday(DayOfWeek.MONDAY)
        val shown = texts("42-find-weekdays")
        // 정규학기 9/1~12/16의 월요일 15번(10/5 대체공휴일 포함), 수요일 16번
        assertTrue("월 15일" in shown && "수 16일" in shown, "요일마다 한 줄씩, 공휴일도 세야 해요: $shown")
        assertTrue(shown.any { it.startsWith("날짜 매주 월·수") }, "날짜 칩에 고른 요일이 보여야 해요: $shown")
        // 매주 있는 수업은 날짜 없이, 하루만 있는 사용은 그날 날짜를 붙여 모두 보인다.
        assertTrue("데이터베이스설계 (01분반)" in shown)
        assertTrue(shown.any { it.startsWith("12/16 시험 · TOEIC Speaking 모의시험") }, "$shown")
        assertTrue(shown.any { it.startsWith("12/14 시험 · 컴퓨터활용 기말고사 (교양)") }, "$shown")
        // 화·목에만 있는 수업은 나오지 않는다.
        assertFalse(shown.any { "파이썬 프로그래밍" in it || "인공지능개론" in it })
    }

    @Test
    fun byWeekdayCountsOverlapsAndRegistersAWeeklyRule() {
        state.go(View.FindVacant)
        state.find.byWeekday = true
        state.find.toggleWeekday(DayOfWeek.MONDAY)
        state.find.from = "09:00"
        state.find.to = "10:00"
        val shown = texts("43-find-weekdays-search")
        // 겹친 날을 늘어놓는다. 31일이라 앞의 넷만 적고 나머지는 ‘외 27’로 줄인다.
        assertTrue(shown.any { it.startsWith("명신관 301 PC실") && it.endsWith("9/2·7·9·14 외 27 사용 중") }, "명신관 301은 월·수 9시마다 데이터베이스설계가 있어요: $shown")
        assertTrue("매주" in shown && "겹치는 날" in shown)

        click("매주 월·수 31회 등록")
        val sheet = state.sheet as Sheet.NewBookingAt
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), sheet.weekdays)
        assertEquals(d("2026-09-01") to d("2026-12-16"), sheet.date to sheet.until)
        assertEquals(LocalTime(9, 0), sheet.start)
    }

    @Test
    fun switchingModesChangesOnlyTheContentOfOneView() {
        state.go(View.FindVacant)
        state.find.from = "15:00"
        state.find.to = "17:00"
        assertFalse(state.find.byWeekday)
        // 펼친 칩은 한 장면 안에서만 남으므로 한 장면에서 누르며 본다.
        val scene = ImageComposeScene(1600, 1400, Density(1f)) { App(state, {}) }
        fun shown() = nodes(scene).mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } }
        fun tap(label: String) {
            val node = nodes(scene).first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
            generateSequence(node) { it.parent }.first { it.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action?.invoke()
            repeat(2) { scene.render() }
        }
        try {
            repeat(3) { scene.render() }
            assertTrue("날짜 추가" !in shown(), "날짜 칩을 누르기 전에는 펼쳐지지 않는다")
            // 날짜 칩을 누르면 그 아래에 날짜로|요일로와 고른 날짜가 펼쳐진다.
            tap("날짜")
            assertTrue("날짜 추가" in shown(), "${shown()}")
            // ‘요일로’를 눌러도 같은 화면이고, 내용만 요일로 찾기로 바뀐다. 조건은 그대로 남는다.
            tap("요일로")
            assertEquals(View.FindVacant, state.view)
            assertTrue(state.find.byWeekday)
            val weekday = shown()
            assertTrue("기간" in weekday && "날짜 추가" !in weekday, "$weekday")
            assertEquals("15:00" to "17:00", state.find.from to state.find.to)
            tap("날짜로")
            assertEquals(View.FindVacant, state.view)
            assertFalse(state.find.byWeekday)
        } finally {
            scene.close()
        }
    }

    @Test
    fun conditionsStayWhenComingBackFromATimetable() {
        state.go(View.FindVacant)
        state.find.byWeekday = true
        state.find.to = "17:00"
        val room = state.api.classrooms().first()
        state.go(View.Week, room.id)
        assertEquals(ReturnPoint(View.FindVacant, d("2026-12-16")), state.returnTo)
        state.go(View.FindVacant)
        assertTrue(state.find.byWeekday)
        assertEquals("17:00", state.find.to)
        assertEquals(setOf(DayOfWeek.WEDNESDAY), state.find.weekdays)
    }

    @Test
    fun findConditionsStartOnlyWhenTheFindScreenOpens() {
        state.go(View.List)
        assertFalse(state.find.started)
        state.day = d("2026-12-17")
        state.go(View.FindVacant)
        assertEquals(listOf(d("2026-12-17")), state.find.dates)
    }
}
