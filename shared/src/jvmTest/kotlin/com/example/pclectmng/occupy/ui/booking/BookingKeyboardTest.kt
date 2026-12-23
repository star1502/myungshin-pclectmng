package com.example.pclectmng.occupy.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.common.LocalKeyboardNav
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 사용 등록 양식을 키보드로만 채울 때 Tab이 입력란 사이를 바로 옮겨 가는지 본다.
 * 복제·빼기·달력·칩 빼기 같은 보조 단추는 들르지 않고, 요일 일곱 칸은 한 칸으로 들른다.
 * 포커스가 있는 칸은 의미 정보(semantics)에서 찾는다: 입력란이면 적힌 글자, 단추면 단추의 글자다.
 * UI_SNAPSHOT_DIR을 주면 포커스 테두리가 그려진 모습을 PNG로 남긴다.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class BookingKeyboardTest {
    @get:Rule val ui = OnUiThread()

    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }
    private val day = LocalDate(2026, 11, 3)
    private val semester = SemesterDTO(
        SemesterId(1), "2026-2", LocalDate(2026, 9, 1), LocalDate(2026, 12, 21),
        LocalDate(2026, 12, 22), LocalDate(2027, 1, 13), LocalDate(2027, 1, 14), LocalDate(2027, 2, 28),
    )
    private val rooms = listOf(
        ClassroomDTO(ClassroomId(1), Campus.CAMPUS_1, "명신관 103", 40, emptyList()),
        ClassroomDTO(ClassroomId(2), Campus.CAMPUS_1, "명신관 105", 40, emptyList()),
    )
    private val review = BookingReview(
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
        movingClass = false, people = 0, start = null, end = null, total = 0, conflicts = emptyList(), conflictCheckFailed = false,
    )

    private fun scene(form: BookingFormState) = ImageComposeScene(1100, 1400, Density(1f)) {
        CompositionLocalProvider(LocalKeyboardNav provides true) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BookingFields(form, rooms, emptyList(), review)
            }
        }
    }.also { it.render() }

    private fun ImageComposeScene.press(key: Key, times: Int = 1) = repeat(times) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        render()
        render()
    }

    /** 포커스가 있는 칸: 입력란이면 ‘입력:적힌 글자’, 아니면 그 칸의 글자나 설명 */
    private fun ImageComposeScene.focused(): String {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        // 메뉴처럼 위에 뜬 층도 저마다 포커스를 가지므로 맨 위 층부터 찾는다.
        val node = semanticsOwners.reversed().flatMap { all(it.rootSemanticsNode) }.firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }
            ?: return "(없음)"
        node.config.getOrNull(SemanticsProperties.EditableText)?.let { return "입력:${it.text}" }
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { return it.joinToString() }
        // 메뉴 항목처럼 글자가 여럿이면 첫 글자(이름)만 본다.
        return node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: "?"
    }

    /** Tab을 [n]번 누르며 들른 칸 */
    private fun ImageComposeScene.tabs(n: Int): List<String> = (1..n).map { press(Key.Tab); focused() }

    private fun ImageComposeScene.snapshot(name: String) {
        val png = render().encodeToData(EncodedImageFormat.PNG)?.bytes ?: return
        out?.let { Files.write(it.resolve("$name.png"), png) }
    }

    @Test
    fun weeklyLinesAreFilledWithTheKeyboard() {
        val form = BookingFormState(listOf(semester), day, null, null, defaultType = UsageType.REGULAR_CLASS)
        form.name = "논리적사고와소프트웨어"
        form.headcount = "40"
        form.user = "담당 교수"
        form.applied = "2026. 3. 18."
        val scene = scene(form)
        try {
            scene.press(Key.Tab, 0)
            assertEquals("입력:논리적사고와소프트웨어", scene.focused(), "새로 등록하면 사용 이름에서 시작한다")
            assertEquals(
                listOf("2026-2", "입력:40", "입력:담당 교수", "입력:2026. 3. 18.", "추가 정보", "고급", "요일", "입력:09:00", "입력:10:15", "강의실", "일정 추가"),
                scene.tabs(11),
            )
            // 요일 칸에서 숫자로 요일을 고른다.
            scene.press(Key.Tab, 8)
            assertEquals("요일", scene.focused())
            scene.press(Key.Four)
            scene.press(Key.Five)
            assertEquals(setOf(DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), form.rules[0].days)
            scene.snapshot("k01-weekdays-focused")

            // 강의실 메뉴는 Enter로 열고 ↓·Enter로 고른다. 고르면 포커스가 단추로 돌아온다.
            scene.press(Key.Tab, 3)
            assertEquals("강의실", scene.focused())
            scene.press(Key.Enter)
            assertEquals("명신관 103", scene.focused())
            scene.press(Key.DirectionDown)
            scene.press(Key.Enter)
            assertEquals(listOf(ClassroomId(2)), form.rules[0].rooms)
            assertEquals("강의실", scene.focused())

            // ‘고급’을 펼치면 ‘기간 따로 지정’이 보이고, 누르면 그 줄의 시작일로 간다.
            form.advanced = true
            scene.render()
            scene.press(Key.Tab)
            assertEquals("기간 따로 지정", scene.focused())
            scene.press(Key.Enter)
            assertEquals("입력:2026. 9. 1.", scene.focused())
            assertEquals(listOf("입력:2026. 12. 21.", "일정 추가"), scene.tabs(2))

            // ‘일정 추가’를 누르면 새 줄의 요일 칸으로 간다. 새 줄은 앞 줄의 강의실을 이어받는다.
            scene.press(Key.Enter)
            assertEquals(2, form.rules.size)
            assertEquals("요일", scene.focused())
            assertEquals(listOf("입력:09:00", "입력:10:15", "강의실", "기간 따로 지정", "일정 추가"), scene.tabs(5))
            scene.snapshot("k02-second-line")
        } finally {
            scene.close()
        }
    }

    @Test
    fun scatteredDatesAreTypedAndTabbedThrough() {
        val form = BookingFormState(listOf(semester), day, ClassroomId(1), null, defaultType = UsageType.NON_REGULAR_CLASS)
        form.name = "독일어시험"
        form.user = "담당자"
        val scene = scene(form)
        try {
            // 사용 이름 → 학기 → 인원 → 사용자 → 신청일 → 추가 정보 → 고급 → 날짜 입력. 달력 칸과 달 넘김 단추는 들르지 않는다.
            assertEquals(listOf("2026-2", "입력:", "입력:담당자", "입력:", "추가 정보", "고급", "입력:"), scene.tabs(7))
            form.dateText = "9/22, 11/12 11/26, 12/10"
            scene.render()
            assertEquals("입력:9/22, 11/12 11/26, 12/10", scene.focused())
            // 글자가 있으면 Tab이 날짜를 더하고 입력란에 그대로 머문다.
            scene.press(Key.Tab)
            assertEquals("입력:", scene.focused())
            assertEquals(
                listOf(LocalDate(2026, 9, 22), LocalDate(2026, 11, 12), LocalDate(2026, 11, 26), LocalDate(2026, 12, 10)),
                form.picked.sorted(),
            )
            scene.snapshot("k03-dates-added")
            // 비어 있으면 Tab으로 기본 시간·강의실, 그다음 날짜마다 시작·종료·강의실로 간다(교시 추가·빼기는 건너뛴다).
            // 배정 인원은 ‘고급’을 펼쳐야 보인다.
            assertEquals(
                listOf("입력:10:00", "입력:12:00", "명신관 103", "입력:10:00", "입력:12:00", "명신관 103", "입력:10:00", "입력:12:00"),
                scene.tabs(8),
            )
            form.advanced = true
            scene.render()
            assertEquals(listOf("명신관 103", "입력:", "입력:10:00"), scene.tabs(3))
        } finally {
            scene.close()
        }
    }
}
