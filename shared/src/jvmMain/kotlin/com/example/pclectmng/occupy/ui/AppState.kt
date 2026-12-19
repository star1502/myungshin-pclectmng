package com.example.pclectmng.occupy.ui


import com.example.pclectmng.occupy.ui.common.mondayOfWeek

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.ui.common.NavUnit
import com.example.pclectmng.occupy.ui.common.nowTime
import com.example.pclectmng.occupy.DTO.semesterOf
import com.example.pclectmng.occupy.format.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executor
import java.util.prefs.Preferences
import javax.swing.SwingUtilities

enum class View(val title: String) {
    Overview("전체 현황"),
    List("사용 목록"),
    Classes("수업 목록"),
    Conflicts("중복"),
    Week("주간 강의실 시간표"),
    Rooms("강의실"),
    Programs("프로그램"),
    Semesters("학기"),
    Holidays("공휴일"),
    About("프로그램 정보"),
}

/** 사이드 피크로 여는 대상: 사용 1건. 시간표에서 골랐다면 그 일정과 날짜도 함께. */
data class PeekTarget(val usageId: RoomUsageId, val occupancyId: RoomOccupancyId? = null, val date: LocalDate? = null)

/** 창 가운데에 뜨는 시트·대화상자. 한 번에 하나만 뜬다. */
sealed interface Sheet {
    data class Confirm(val title: String, val detail: String, val action: () -> Unit) : Sheet
    data object NewBooking : Sheet
    data object Export : Sheet
    data class Edit(val target: PeekTarget) : Sheet
    data class EditInfo(val usageId: RoomUsageId) : Sheet
    data class Changes(val ids: List<RoomUsageId>, val month: LocalDate? = null) : Sheet
    data class Cancel(val target: PeekTarget) : Sheet
    data class BulkCancel(val usageIds: List<RoomUsageId>) : Sheet
    data class RestoreUsage(val usageId: RoomUsageId) : Sheet
    data class RestoreCanceled(val usageId: RoomUsageId, val occupancyId: RoomOccupancyId, val from: LocalDate, val to: LocalDate) : Sheet
}

/**
 * 열린 파일 하나에 대한 화면 상태. [revision]이 바뀔 때마다 화면들의 내용을 [api]로 다시 읽어 온다.
 * 화면에서는 저장소에 직접 접근하지 않고 [api]만 쓴다. [onClose]는 화면을 닫을 때 그 뒤의 자원(파일 등)을 해제한다.
 * [worker]는 오래 걸리는 작업([runLong])을 화면 스레드 밖에서 실행할 곳이다. 없으면 그 자리에서 실행한다(테스트).
 */
class AppState(val api: OccupyApi, val file: Path, private val worker: Executor? = null, private val onClose: () -> Unit = {}) {
    var revision by mutableIntStateOf(0)
        private set
    var view by mutableStateOf(View.Week)
    var roomId by mutableStateOf<ClassroomId?>(null)

    /** 강의실 시간표를 월 단위로 보는지(월 보기는 정규수업을 빼고 대여 일정만) */
    var monthView by mutableStateOf(false)

    /** 창 폭 720~959에서 강의실 시간표가 하루 보기인지. 창 크기에 따라 MainWindow가 맞춘다. */
    var compact by mutableStateOf(false)

    /** 툴바 달력 버튼으로 여는 미니 달력 팝업(Ctrl+G) */
    var datePicker by mutableStateOf(false)

    /** 사이드바에서 고른 학기. 날짜를 옮겨 다른 학기 기간에 들어가면 그 학기로 따라 바뀐다. */
    var semesterId by mutableStateOf<SemesterId?>(null)

    private var shownDay by mutableStateOf(today())

    /** 시간표·전체 현황이 보여 주는 날. 주간 보기는 이 날이 속한 주, 월 보기는 이 날이 속한 달. */
    var day: LocalDate
        get() = shownDay
        set(value) { changeDay(value) }

    private fun changeDay(value: LocalDate): Boolean {
        val semesters = read { semesters() } ?: return false
        shownDay = value
        semesterOf(semesters, value)?.let { semesterId = it.id }
        return true
    }
    var peekWhat by mutableStateOf<PeekTarget?>(null)
    var sheet by mutableStateOf<Sheet?>(null)
    var sidebarCollapsed by mutableStateOf(false)
    var sidebarOverlay by mutableStateOf(false)
    var returnToOverview by mutableStateOf<LocalDate?>(null)
    var monthlyList by mutableStateOf(false)

    /** 위 막대 ‘내보내기’를 누르면 실행할 사용·수업 목록의 Excel 저장(필터로 보이는 행 전체). 목록 화면이 아니면 비어 있다. */
    var listExport: (() -> Unit)? = null
    var conflictPair by mutableStateOf<Pair<RoomOccupancyId, RoomOccupancyId>?>(null)
    var toast by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    internal var readError by mutableStateOf<String?>(null)
    var savedAt by mutableStateOf(nowTime())

    /** 화면 스레드 밖에서 실행 중인 작업의 이름(‘PDF 저장 중…’). 없으면 null. 실행 중에는 그 창을 닫거나 다른 긴 작업을 시작할 수 없다. */
    var busy by mutableStateOf<String?>(null)
        private set

    init {
        roomId = api.classrooms().firstOrNull()?.id
        if (roomId == null) view = View.Rooms
        val semesters = api.semesters()
        semesterId = (semesterOf(semesters, shownDay) ?: semesters.maxByOrNull { it.regularStartDate })?.id
    }

    /** 학기를 고르면 모든 화면이 그 학기 기준으로 바뀐다: 오늘이 그 학기 안이면 오늘, 아니면 개강일로 옮긴다. */
    fun selectSemester(s: SemesterDTO) {
        shownDay = if (today() in s.regularStartDate..s.vacationEndDate) today() else s.regularStartDate
        semesterId = s.id
    }

    /** 날짜 이동 단위: 주 보기는 주(큰 단위 달), 월 보기는 달(큰 단위 해), 하루 보기는 하루(큰 단위 주) */
    val navUnit: NavUnit
        get() = when {
            view == View.List || view == View.Classes || view == View.Week && monthView -> NavUnit.Month
            view == View.Overview -> NavUnit.Day
            view == View.Week && compact -> NavUnit.Day
            else -> NavUnit.Week
        }

    /** ‹ ›는 화면 단위 하나, « »([big])는 한 단계 큰 단위만큼 옮긴다. */
    fun step(forward: Boolean, big: Boolean = false) {
        val n = if (forward) 1 else -1
        day = when (navUnit) {
            NavUnit.Month -> day.plus(n, if (big) DateTimeUnit.YEAR else DateTimeUnit.MONTH)
            NavUnit.Day -> day.plus(n * if (big) 7 else 1, DateTimeUnit.DAY)
            NavUnit.Week -> if (big) day.plus(n, DateTimeUnit.MONTH) else day.plus(7 * n, DateTimeUnit.DAY)
        }
    }

    /** 미니 달력에 파란 띠로 보여 줄 ‘지금 보고 있는 범위’: 주 보기는 월~일, 하루 보기·전체 현황은 그 날, 월 보기는 없음 */
    val viewRange: ClosedRange<LocalDate>?
        get() = when {
            (view == View.List || view == View.Classes) && monthlyList -> LocalDate(day.year, day.month, 1).let {
                it..it.plus(1, DateTimeUnit.MONTH).plus(-1, DateTimeUnit.DAY)
            }
            view == View.Week && monthView -> null
            view == View.Week && !compact -> day.mondayOfWeek().let { it..it.plus(6, DateTimeUnit.DAY) }
            view == View.Week || view == View.Overview -> day..day
            else -> null
        }

    /** 미니 달력에서 날짜를 골랐을 때: 목록에서는 월별 조회, 전체 현황에서는 해당 날짜, 그 외에는 시간표 */
    fun jumpTo(date: LocalDate) {
        if (!changeDay(date)) return
        datePicker = false
        peekWhat = null
        if (view == View.List || view == View.Classes) monthlyList = true
        else if (view != View.Week && view != View.Overview) go(View.Week)
    }

    fun go(to: View, room: ClassroomId? = roomId) {
        returnToOverview = if (view == View.Overview && to == View.Week) day else null
        if (returnToOverview != null) monthView = false
        view = to
        roomId = room
        peekWhat = null
        sidebarOverlay = false
    }

    /** 클릭 등의 이벤트에서 조회 실패를 알린다. 저장 상태와 화면의 변경 번호는 그대로 둔다. */
    internal fun <T : Any> read(call: OccupyApi.() -> T): T? = try {
        api.call()
    } catch (e: ApiException) {
        readError = e.message
        null
    }

    /**
     * 사용자 동작 1개 = [api] 호출 1개. [call] 안에서는 호출을 하나만 한다. 호출마다 따로 저장되므로 둘을 묶어 되돌릴 수 없다.
     * 성공하면 화면을 다시 읽고 [done]을 토스트로 보여 준다.
     * 실패하면 [api]에서 받은 문장을 오류 창에 그대로 보여 준다. 화면에서는 오류 문장을 만들지 않는다.
     */
    fun <T> write(done: String? = null, call: OccupyApi.() -> T): T? = try {
        api.call().also {
            revision++
            savedAt = nowTime()
            if (done != null) toast = done
        }
    } catch (e: Exception) {
        error = sentenceOf(e)
        null
    }

    /**
     * 중복 경고가 있을 수 있는 저장. 새 중복이 생기면 아무것도 저장하지 않고 그 중복 목록을 돌려준다(사유를 받아 다시 부르면 된다).
     * 저장되면 빈 목록, 오류면 null. 오류 문장은 [write]와 같이 [api]에서 받은 것을 보여 준다.
     */
    fun save(done: String, call: OccupyApi.() -> SaveResult<*>): List<ConflictDTO>? = try {
        when (val result = api.call()) {
            is SaveResult.Conflicted -> result.conflicts
            is SaveResult.Saved -> {
                revision++
                savedAt = nowTime()
                toast = done
                emptyList()
            }
        }
    } catch (e: Exception) {
        error = sentenceOf(e)
        null
    }

    /**
     * 오래 걸리는 작업(시간표 그림 그리기, 파일 쓰기)을 화면 스레드 밖에서 실행해, 그동안 창이 멈추지 않게 한다.
     * 실행하는 동안 [busy]에 [label]이 들어 있고, 끝나면 화면 스레드에서 [done]에 결과가 전달된다.
     * 이미 실행 중인 작업이 있으면 시작하지 않는다. [work]에서는 화면 상태를 바꾸지 않는다.
     */
    fun <T> runLong(label: String, work: () -> T, done: (Result<T>) -> Unit) {
        if (busy != null) return
        val executor = worker
        if (executor == null) {
            done(runCatching(work))
            return
        }
        busy = label
        executor.execute {
            val result = runCatching(work)
            SwingUtilities.invokeLater {
                busy = null
                done(result)
            }
        }
    }

    fun toggleSidebar(wide: Boolean) {
        if (wide) sidebarCollapsed = !sidebarCollapsed else sidebarOverlay = !sidebarOverlay
    }

    /** 창 단축키. 처리했으면 true. */
    fun onKey(e: KeyEvent, wide: Boolean): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val ctrl = e.isCtrlPressed || e.isMetaPressed
        val onTimetable = sheet == null && (view == View.Week || view == View.Overview)
        val onList = sheet == null && (view == View.List || view == View.Classes)
        when {
            // 긴 작업이 끝나기 전에는 Esc로 그 창을 닫지 않는다.
            e.key == Key.Escape && busy != null -> Unit
            e.key == Key.Escape && datePicker -> datePicker = false
            e.key == Key.Escape && sheet != null -> sheet = null
            e.key == Key.Escape && peekWhat != null -> peekWhat = null
            sheet != null -> return false
            ctrl && e.key == Key.N -> sheet = Sheet.NewBooking
            ctrl && e.key == Key.P -> sheet = Sheet.Export
            ctrl && e.key == Key.Backslash -> toggleSidebar(wide)
            ctrl && e.key == Key.F -> go(View.List)
            ctrl && e.key == Key.G && (onList || onTimetable) -> { if (onList) monthlyList = true; datePicker = true }
            ctrl || e.isAltPressed -> return false
            onTimetable && e.key == Key.DirectionLeft -> step(forward = false, big = e.isShiftPressed)
            onTimetable && e.key == Key.DirectionRight -> step(forward = true, big = e.isShiftPressed)
            onTimetable && e.key == Key.T && !e.isShiftPressed -> day = today()
            else -> return false
        }
        return true
    }

    fun close() = onClose()
}

/** [OccupyApi]에서 받은 문장. 그 밖에서 난 예외(화면 쪽 실수)만 여기서 알린다. */
private fun sentenceOf(e: Exception): String = (e as? ApiException)?.message ?: "변경 내용 저장 안 됨. (${e.message})"

/** 최근에 연 파일(시작 화면) */
object Recent {
    private val prefs = Preferences.userRoot().node("pclectmng")

    fun list(): List<Path> = prefs.get("recent", "").lines().filter { it.isNotBlank() }.map { Path.of(it) }

    fun add(path: Path) = save(listOf(path.toAbsolutePath()) + list().filter { it != path.toAbsolutePath() })

    fun remove(path: Path) = save(list().filter { it != path })

    fun exists(path: Path) = Files.exists(path)

    private fun save(paths: List<Path>) = prefs.put("recent", paths.take(8).joinToString("\n"))
}
