package com.example.pclectmng.occupy.ui


import com.example.pclectmng.occupy.DTO.allowedPeriod
import com.example.pclectmng.occupy.DTO.AiSwitchState
import com.example.pclectmng.occupy.api.AiBreaker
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
import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiConnections
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.AiRequests
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.ui.common.NavUnit
import com.example.pclectmng.occupy.ui.find.FindState
import com.example.pclectmng.occupy.ui.mcp.AiApproval
import com.example.pclectmng.occupy.ui.common.TileMark
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.ui.common.nowTime
import com.example.pclectmng.occupy.DTO.semesterOf
import com.example.pclectmng.occupy.DTO.wholePeriod
import com.example.pclectmng.occupy.format.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import java.nio.file.Path
import com.example.pclectmng.occupy.ui.tour.CoreTour
import com.example.pclectmng.occupy.ui.tour.FullTour
import com.example.pclectmng.occupy.ui.tour.ScreenTours
import com.example.pclectmng.occupy.ui.tour.Tour
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.mutableStateMapOf
import java.nio.file.Files
import com.example.pclectmng.occupy.api.UndoSupport
import com.example.pclectmng.occupy.api.ApiError
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

enum class TimetableMode(val label: String) { WEEK("주"), MONTH("월"), SEMESTER("학기") }

enum class View(val title: String) {
    Overview("전체 현황"),
    List("사용 목록"),
    Classes("수업 목록"),
    Conflicts("중복"),
    FindVacant("빈 강의실 찾기"),
    Week("강의실별 시간표"),
    Rooms("강의실"),
    Programs("프로그램"),
    Semesters("학기"),
    Holidays("공휴일"),
    About("프로그램 정보"),
    Mcp("AI 사용 등록"),
    ;
}

/** 시간표 머리 줄의 돌아가기 버튼으로 돌아갈 화면과 그때 보던 날 */
data class ReturnPoint(val view: View, val day: LocalDate)

/** 사이드 피크로 여는 대상: 사용 1건. 시간표에서 골랐다면 그 일정과 날짜도 함께. */
data class PeekTarget(val usageId: RoomUsageId, val occupancyId: RoomOccupancyId? = null, val date: LocalDate? = null)

/**
 * 신청 [usageId]의 일정을 그린 타일의 강조 단계. 누른 그 일정(같은 발생분·같은 날짜)이면 [TileMark.Picked],
 * 같은 신청의 다른 일정이면 [TileMark.Related]. 목록에서 신청만 고른 경우처럼 누른 일정이 없으면 모두 [TileMark.Related]다.
 * [shows]는 이 타일에 그 발생분·날짜가 들어 있으면 true다. 여러 날을 한 띠로 그리는 타일이 있어서 함수로 받는다.
 */
fun PeekTarget?.markOf(usageId: RoomUsageId, shows: (RoomOccupancyId, LocalDate) -> Boolean): TileMark {
    if (this == null || this.usageId != usageId) return TileMark.None
    val id = occupancyId
    val day = date
    return if (id != null && day != null && shows(id, day)) TileMark.Picked else TileMark.Related
}

/** 하루 일정 하나를 그린 타일의 강조 단계 */
fun PeekTarget?.markOf(o: EffectiveOccupancyDTO): TileMark = markOf(o.usageId) { id, day -> id == o.occupancyId && day == o.date }

/** 창 가운데에 뜨는 시트·대화상자. 한 번에 하나만 뜬다. */
sealed interface Sheet {
    data class Confirm(val title: String, val detail: String, val action: () -> Unit) : Sheet
    data object NewBooking : Sheet
    /**
     * 시간표의 빈 칸이나 빈 강의실 검색 결과에서 여는 사용 등록. 그 날짜·시간·조건이 채워진 채 열린다.
     * [weekdays]가 있으면 매주 반복으로 열리고, 기간은 [date]~[until]이다(요일로 찾기).
     */
    data class NewBookingAt(
        val date: LocalDate,
        val start: LocalTime,
        val end: LocalTime,
        val roomId: ClassroomId? = null,
        val extraDates: Set<LocalDate> = emptySet(),
        val headcount: Int? = null,
        val programs: Set<ProgramId> = emptySet(),
        val weekdays: Set<DayOfWeek> = emptySet(),
        val until: LocalDate? = null,
    ) : Sheet
    data object Export : Sheet
    /** AI의 등록 요청을 확인하는 창 */
    data class AiRequests(val approval: AiApproval) : Sheet

    /** AI에서 요청한 사용을 등록한 결과. [declined]는 사용자가 등록하지 않은 건수, [blocked]는 입력 오류 등으로 등록할 수 없던 건수이다. */
    data class AiRegistered(val ids: List<RoomUsageId>, val declined: Int = 0, val blocked: Int = 0) : Sheet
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
 *
 * [worker]가 있으면 조회·저장·내보내기가 모두 거기서(화면 스레드 밖에서) 실행되고, 결과는 [post]로 화면 스레드에 전달된다.
 * [api] 뒤가 느린 저장소나 서버여도 창이 멈추지 않는다. [worker]는 작업을 하나씩 차례로 실행해야 한다.
 * [worker]가 없으면 부른 자리에서 바로 실행하고 결과도 그 자리에서 전달된다(테스트).
 *
 * [readMcpActivities]로 MCP 동작 기록 전체를 읽는다. 앞서 읽은 뒤로 바뀐 것이 없으면 null이다.
 * [aiRequests]로 AI에서 보낸 등록 요청을 받고, 사용자가 처리한 결과를 알린다.
 * [aiSwitch]는 AI 요청 차단 스위치이다. 꺼져 있는 동안에는 등록 요청을 받지 않는다.
 */
/** 되돌릴 수 있는 저장 단계 수 */
private const val UndoLimit = 20

class AppState(
    val api: OccupyApi,
    val file: Path,
    private val worker: Executor? = null,
    private val post: (() -> Unit) -> Unit = { SwingUtilities.invokeLater(it) },
    private val readMcpActivities: () -> List<McpActivityDTO>? = { null },
    val aiConnections: AiConnections? = null,
    private val aiRequests: AiRequests? = null,
    private val aiSwitch: AiBreaker? = null,
    private val onClose: () -> Unit = {},
    /**
     * 이미 본 화면 안내의 id. null이면 화면을 처음 열 때의 안내를 띄우지 않는다(테스트).
     * 안내를 끝내면 [onTourEnd]로 그 id를 알려 다음 실행에도 띄우지 않게 기록한다.
     */
    private val seenTours: MutableSet<String>? = null,
    private val onTourEnd: (String) -> Unit = {},
) {
    var revision by mutableIntStateOf(0)
        private set
    var view by mutableStateOf(View.Week)
    var roomId by mutableStateOf<ClassroomId?>(null)

    /** 주·월·학기 중 하나만 선택한다. 좁은 창에서는 주 보기가 하루 단위로 표시된다. */
    var timetableMode by mutableStateOf(TimetableMode.WEEK)
    /** 월 보기의 하루짜리 대여에 시작 시간뿐 아니라 종료 시간도 적는지 */
    var monthEndTime by mutableStateOf(true)
    /** 주간 시간표에서 다른 곳으로 옮겨 간 일정의 원래 자리(‘이동됨’)를 숨기는지 */
    var hideMoved by mutableStateOf(false)
    /** 학기 보기에서 고른 기간 */
    var termPart by mutableStateOf(com.example.pclectmng.occupy.ui.week.TermPart.Regular)

    /** 창 폭 720~959에서 강의실 시간표가 하루 보기인지. 창 크기에 따라 MainWindow가 맞춘다. */
    var compact by mutableStateOf(false)

    /** 툴바 달력 버튼으로 여는 미니 달력 팝업(Ctrl+G) */
    var datePicker by mutableStateOf(false)

    /**
     * 사이드바에서 고른 학기. 화면의 날짜 이동은 이 학기 안에서만 된다([dayLimit]). 사용 목록의 월별 조회처럼 제한이 없는 곳이나
     * 저장한 일정의 날짜로 바로 갈 때([day]) 다른 학기 기간에 들어가면 그 학기로 따라 바뀐다.
     */
    var semesterId by mutableStateOf<SemesterId?>(null)

    private var shownDay by mutableStateOf(today())

    /**
     * 시간표·전체 현황이 보여 주는 날. 주간 보기는 이 날이 속한 주, 월 보기는 이 날이 속한 달.
     * 값을 바로 넣으면 학기 밖으로도 옮겨진다. 단추·달력·날짜 칸을 눌러 옮길 때는 [moveTo]나 [step]을 쓴다.
     */
    var day: LocalDate
        get() = shownDay
        set(value) { changeDay(value) }

    /** 날짜가 속한 학기를 찾을 때 쓰는 학기 목록. 작업 스레드를 쓸 때만 채우고, 저장할 때마다 다시 읽는다. */
    private var knownSemesters: List<SemesterDTO> = emptyList()

    /** 작업 스레드를 쓸 때는 날짜를 옮길 때마다 저장소를 기다리지 않고 읽어 둔 학기 목록을 쓴다. 조회에 실패하면 null */
    private fun semestersNow(): List<SemesterDTO>? = if (worker != null) knownSemesters else readNow { semesters() }

    private fun changeDay(value: LocalDate, semesters: List<SemesterDTO>? = semestersNow()): Boolean {
        if (semesters == null) return false
        shownDay = value
        // 학기끼리 기간이 겹쳐도, 고른 학기 안의 날짜면 학기를 바꾸지 않는다.
        // 목록은 고른 학기의 목록이라, 달을 넘겨도 학기를 바꾸지 않는다(바꾸면 검색어·필터가 처음으로 돌아간다).
        val current = semesters.firstOrNull { it.id == semesterId }
        val listing = view == View.List || view == View.Classes
        if (current == null || (!listing && value !in current.wholePeriod)) semesterOf(semesters, value)?.let { semesterId = it.id }
        return true
    }

    /**
     * 화면에서 날짜를 옮길 수 있는 범위. 학기 밖으로는 넘어가지 않는다. 학기가 없으면 제한이 없다(null).
     *  - 시간표·전체 현황: 선택된 학기의 개강일~방학 종료일
     *  - 수업 목록·사용 목록: 그 학기로 저장할 수 있는 기간(직전 방학 시작일~방학 종료일, [SemesterDTO.allowedPeriod])
     */
    fun dayLimit(semesters: List<SemesterDTO>): ClosedRange<LocalDate>? {
        val current = semesters.firstOrNull { it.id == semesterId } ?: return null
        return if (view == View.List || view == View.Classes) current.allowedPeriod(semesters) else current.wholePeriod
    }

    /** 화면에서 고른 날짜로 옮긴다. [dayLimit] 밖이면 옮기지 않고 false다. */
    fun moveTo(date: LocalDate): Boolean {
        val semesters = semestersNow() ?: return false
        val limit = dayLimit(semesters)
        if (limit != null && date !in limit) return false
        return changeDay(date, semesters)
    }
    var peekWhat by mutableStateOf<PeekTarget?>(null)
    var sheet by mutableStateOf<Sheet?>(null)

    /** 열린 창에 입력한 내용이 있는지. 창이 [com.example.pclectmng.occupy.ui.common.ReportUnsaved]로 알린다. */
    var sheetDirty by mutableStateOf(false)

    /** 설정 화면에서 고치던 양식에 저장하지 않은 변경이 있는지. 양식이 [com.example.pclectmng.occupy.ui.common.ReportUnsaved]로 알린다. */
    var formDirty by mutableStateOf(false)

    /** ‘입력하던 내용이 삭제됩니다’ 확인 창: 물을 문장과 ‘예’를 누르면 실행할 동작. 기본 단추는 ‘아니요’다. */
    var discardPrompt by mutableStateOf<Pair<String, () -> Unit>?>(null)

    /** [dirty]면 입력하던 내용을 버릴지 먼저 묻고(문장은 [question]), 아니면 바로 [action]을 실행한다. */
    fun guardDiscard(dirty: Boolean, question: String = "창을 닫으시겠습니까?", action: () -> Unit) {
        if (dirty) discardPrompt = question to action else action()
    }

    /** 열린 창을 닫는다. 입력한 내용이 있으면 버릴지 먼저 묻는다(Esc와 창의 ‘닫기’). */
    fun closeSheet() = guardDiscard(sheetDirty) {
        sheetDirty = false
        sheet = null
    }

    /** 설정 화면의 다른 줄·탭·화면으로 옮긴다. 저장하지 않은 변경이 있으면 버릴지 먼저 묻는다. */
    fun leaveForm(action: () -> Unit) = guardDiscard(formDirty, "다른 곳으로 이동하시겠습니까?") {
        formDirty = false
        action()
    }
    var sidebarCollapsed by mutableStateOf(false)
    var sidebarOverlay by mutableStateOf(false)
    /** 전체 현황이나 빈 강의실 찾기에서 강의실 시간표로 넘어왔으면 돌아갈 곳 */
    var returnTo by mutableStateOf<ReturnPoint?>(null)

    /** 빈 강의실 찾기의 조건. 다른 화면에 다녀와도 남는다. */
    val find = FindState()
    var monthlyList by mutableStateOf(false)
    /** 다른 목록으로 넘어가면서 가져갈 검색어. 목록 화면에서 한 번 읽고 지운다. */
    var listSearch = ""

    /** 머리 줄 ‘내보내기’를 누르면 실행할 사용·수업 목록의 Excel 저장(필터로 보이는 행 전체). 목록 화면이 아니면 비어 있다. */
    var listExport: (() -> Unit)? = null
    var conflictPair by mutableStateOf<Pair<RoomOccupancyId, RoomOccupancyId>?>(null)
    // ---- 첫 실행 안내 ----

    /** 안내에서 강조할 화면 요소의 위치(화면 쪽에서 tourTarget으로 알린다) */
    val tourTargets = mutableStateMapOf<String, Rect>()

    /** 지금 보여 주는 안내와 그 단계(없으면 null) */
    internal var tour by mutableStateOf<Tour?>(null)
        private set
    var tourStep by mutableStateOf<Int?>(null)

    /** [which] 안내를 처음부터 보여 준다(기본은 전체 안내). 열린 창과 상세는 닫는다. */
    internal fun startTour(which: Tour = FullTour) {
        sheet = null
        peekWhat = null
        datePicker = false
        tour = which
        tourStep = 0
    }

    /** 안내를 끝낸다. 핵심·전체 안내였으면 주 보기로 돌아간다. 본 안내는 기록되어 다시 저절로 뜨지 않는다. */
    fun endTour() {
        val ended = tour ?: return
        tour = null
        tourStep = null
        if (ended === CoreTour || ended === FullTour) {
            timetableMode = TimetableMode.WEEK
        }
        val ids = if (ended === FullTour) listOf(CoreTour.id, FullTour.id) + ScreenTours.values.map { it.id }.distinct() else listOf(ended.id)
        ids.forEach {
            seenTours?.add(it)
            onTourEnd(it)
        }
    }

    /** 화면을 처음 열었으면 그 화면의 안내를 띄운다. 다른 안내나 창이 떠 있으면 띄우지 않는다. */
    private fun screenTourFor(to: View) {
        val seen = seenTours ?: return
        if (tour != null || sheet != null) return
        ScreenTours[to]?.takeIf { it.id !in seen }?.let { startTour(it) }
    }

    private var toastText by mutableStateOf<String?>(null)

    /** 화면 아래에 잠깐 뜨는 알림. 새로 넣으면 [toastUndoable]이 꺼진다. */
    var toast: String?
        get() = toastText
        set(value) {
            toastText = value
            toastUndoable = false
        }

    /** 지금 알림이 방금 저장한 작업의 완료 알림이라 ‘되돌리기’ 단추를 붙이는지 */
    var toastUndoable by mutableStateOf(false)
        private set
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
        knownSemesters = semesters
        // 오늘이 어느 학기에도 들지 않으면 마지막 학기의 개강일에서 시작한다.
        (semesterOf(semesters, shownDay) ?: semesters.maxByOrNull { it.regularStartDate })?.let(::selectSemester)
    }

    /** 학기를 고르면 모든 화면이 그 학기 기준으로 바뀐다: 오늘이 그 학기 안이면 오늘, 아니면 개강일로 옮긴다. */
    fun selectSemester(s: SemesterDTO) {
        shownDay = if (today() in s.wholePeriod) today() else s.regularStartDate
        semesterId = s.id
    }

    /** 날짜 이동 단위: 주 보기는 주(큰 단위 달), 월 보기는 달(큰 단위 해), 하루 보기는 하루(큰 단위 주) */
    val navUnit: NavUnit
        get() = when {
            view == View.List || view == View.Classes || view == View.Week && timetableMode == TimetableMode.MONTH -> NavUnit.Month
            view == View.Overview -> NavUnit.Day
            view == View.Week && compact -> NavUnit.Day
            else -> NavUnit.Week
        }

    /** ‹ ›는 화면 단위 하나, « »([big])는 한 단계 큰 단위만큼 옮긴다. 더 갈 곳이 없으면 그대로 둔다. */
    fun step(forward: Boolean, big: Boolean = false) {
        val semesters = semestersNow() ?: return
        stepTarget(forward, big, dayLimit(semesters))?.let { changeDay(it, semesters) }
    }

    /** [step]으로 옮겨 갈 날. [limit]을 넘으면 그 끝 날에서 멈추고, 멈춘 날이 지금 보는 날·주·달과 같으면 null이다. */
    fun stepTarget(forward: Boolean, big: Boolean, limit: ClosedRange<LocalDate>?): LocalDate? {
        val n = if (forward) 1 else -1
        val target = when (navUnit) {
            NavUnit.Month -> day.plus(n, if (big) DateTimeUnit.YEAR else DateTimeUnit.MONTH)
            NavUnit.Day -> day.plus(n * if (big) 7 else 1, DateTimeUnit.DAY)
            NavUnit.Week -> if (big) day.plus(n, DateTimeUnit.MONTH) else day.plus(7 * n, DateTimeUnit.DAY)
        }
        if (limit == null) return target
        fun pageOf(d: LocalDate) = when (navUnit) {
            NavUnit.Month -> LocalDate(d.year, d.month, 1)
            NavUnit.Day -> d
            NavUnit.Week -> d.mondayOfWeek()
        }
        val stopped = target.coerceIn(limit)
        return stopped.takeIf { if (forward) pageOf(it) > pageOf(day) else pageOf(it) < pageOf(day) }
    }

    /** 미니 달력에 파란 띠로 보여 줄 ‘지금 보고 있는 범위’: 주 보기는 월~일, 하루 보기·전체 현황은 그 날, 월 보기는 없음 */
    val viewRange: ClosedRange<LocalDate>?
        get() = when {
            (view == View.List || view == View.Classes) && monthlyList -> LocalDate(day.year, day.month, 1).let {
                it..it.plus(1, DateTimeUnit.MONTH).plus(-1, DateTimeUnit.DAY)
            }
            view == View.Week && timetableMode != TimetableMode.WEEK -> null
            view == View.Week && !compact -> day.mondayOfWeek().let { it..it.plus(6, DateTimeUnit.DAY) }
            view == View.Week || view == View.Overview -> day..day
            else -> null
        }

    /** 미니 달력에서 날짜를 골랐을 때: 목록에서는 월별 조회, 전체 현황에서는 해당 날짜, 그 외에는 시간표. 선택된 학기 밖의 날짜면 그대로 둔다. */
    fun jumpTo(date: LocalDate) {
        if (!moveTo(date)) return
        datePicker = false
        peekWhat = null
        if (view == View.List || view == View.Classes) monthlyList = true
        else if (view != View.Week && view != View.Overview) go(View.Week)
    }

    /** 중복 화면에서 [conflict]의 쌍을 연다. 다른 학기의 중복이면 그 학기로 바뀐다. */
    fun openConflict(conflict: ConflictDTO) {
        val period = semestersNow().orEmpty().firstOrNull { it.id == semesterId }?.wholePeriod
        if (period == null || conflict.date !in period) day = conflict.date
        conflictPair = conflict.occupancyId1 to conflict.occupancyId2
        go(View.Conflicts)
    }

    /** 저장한 일정의 주간 시간표와 상세를 함께 연다. 기존 월·학기 보기와 무관하게 해당 날짜를 보여 준다. */
    internal fun showOccurrence(room: ClassroomId, date: LocalDate, usage: RoomUsageId, occupancy: RoomOccupancyId) {
        timetableMode = TimetableMode.WEEK
        day = date
        go(View.Week, room)
        peekWhat = PeekTarget(usage, occupancy, date)
    }

    fun go(to: View, room: ClassroomId? = roomId) {
        returnTo = if ((view == View.Overview || view == View.FindVacant) && to == View.Week) ReturnPoint(view, day) else null
        if (returnTo != null) {
            timetableMode = TimetableMode.WEEK
        }
        if (to == View.FindVacant && !find.started) {
            val semesters = semestersNow().orEmpty()
            find.start(day, semesters.firstOrNull { it.id == semesterId })
        }
        view = to
        // 사용 목록에서 학기 밖의 날짜로 옮긴 뒤 시간표 등으로 넘어오면 선택된 학기 안의 가까운 날에서 연다.
        if (to == View.Week || to == View.Overview || to == View.Classes) semestersNow()?.let(::dayLimit)?.let { shownDay = shownDay.coerceIn(it) }
        roomId = room
        peekWhat = null
        sidebarOverlay = false
        screenTourFor(to)
    }

    private fun <T : Any> readNow(call: OccupyApi.() -> T): T? = try {
        api.call()
    } catch (e: ApiException) {
        readError = e.message
        null
    }

    /** 클릭 등의 이벤트에서 읽는다. 읽은 값은 [then]에 전달되고, 실패하면 조회 실패를 알린다. 저장 상태와 화면의 변경 번호는 그대로 둔다. */
    internal fun <T : Any> read(call: OccupyApi.() -> T, then: (T) -> Unit) {
        val executor = worker
        if (executor == null) {
            readNow(call)?.let(then)
            return
        }
        executor.execute {
            val result = runCatching { api.call() }
            post {
                result.onSuccess(then).onFailure { if (it is ApiException) readError = it.message else throw it }
            }
        }
    }

    // ---- 화면의 조회(작업 스레드를 쓸 때) ----

    /** 조회를 작업 스레드에서 실행하는지. 아니면 화면을 그리는 자리에서 바로 읽는다. */
    internal val loadsInBackground: Boolean get() = worker != null

    private var loading = 0
    private val loaded = mutableListOf<() -> Unit>()

    /**
     * [work]를 작업 스레드에서 실행하고 결과를 화면 스레드에서 [apply]에 전달한다. 돌려받은 함수를 부르면 결과를 버린다.
     * 같은 때에 시작한 조회의 결과는 모두 끝난 뒤 한꺼번에 반영된다. 한 화면의 일부만 새 값이고 나머지는 옛 값인 순간이 없게 한다.
     */
    internal fun <T> load(work: () -> T, apply: (T) -> Unit): () -> Unit {
        val executor = checkNotNull(worker)
        val dropped = AtomicBoolean(false)
        loading++
        executor.execute {
            val result = if (dropped.get()) null else runCatching(work)
            post {
                if (result != null && !dropped.get()) loaded += { apply(result.getOrThrow()) }
                if (--loading == 0) {
                    val batch = loaded.toList()
                    loaded.clear()
                    Snapshot.withMutableSnapshot { batch.forEach { it() } }
                }
            }
        }
        return { dropped.set(true) }
    }

    // ---- 저장 ----

    /** 저장 요청을 보내고 결과를 기다리는 중인지. 그동안 새 저장은 시작하지 않는다(버튼을 거듭 눌러도 한 번만 저장된다). */
    var saving by mutableStateOf(false)
        private set

    private fun <T> submit(call: OccupyApi.() -> T, record: Boolean = true, finish: (Result<T>, UndoStep?) -> Unit) {
        val executor = worker
        if (executor == null) {
            val before = if (record) takePoint() else null
            val result = runCatching { api.call() }
            finish(result, before?.let { stepAfter(it) })
            return
        }
        if (saving) return
        saving = true
        executor.execute {
            val before = if (record) takePoint() else null
            val result = runCatching { api.call() }
            val step = before?.let { stepAfter(it) }
            post {
                saving = false
                finish(result, step)
            }
        }
    }

    // ---- 되돌리기 ----

    /** 되돌리기 한 단계: 저장하기 직전 내용을 복사한 파일과, 저장한 뒤의 다른 곳 변경 번호([UndoSupport.dataVersion]) */
    class UndoStep(val label: String, val file: Path, val version: Long)

    private val undoSupport = api as? UndoSupport
    private val undoDir: Path? by lazy { undoSupport?.let { runCatching { Files.createTempDirectory("pclectmng-undo") }.getOrNull() } }
    private var undoCount = 0
    private val undoStack = ArrayDeque<UndoStep>()
    private val redoStack = ArrayDeque<UndoStep>()

    /** 되돌릴 수 있는 작업과 다시 할 수 있는 작업의 이름(없으면 null). 화면의 단추 도움말에 쓴다. */
    var undoLabel by mutableStateOf<String?>(null)
        private set
    var redoLabel by mutableStateOf<String?>(null)
        private set

    /** 저장 직전 내용을 복사한다. 되돌리기를 지원하지 않거나 복사에 실패하면 null(그 저장은 되돌릴 수 없다). */
    private fun takePoint(): Path? {
        val dir = undoDir ?: return null
        val file = dir.resolve("step-${undoCount++}.sqlite")
        return runCatching { undoSupport!!.point(file) }.map { file }.getOrNull()
    }

    private fun stepAfter(file: Path) = UndoStep("", file, runCatching { undoSupport!!.dataVersion() }.getOrDefault(-1))

    /** 저장한 작업을 되돌리기 목록에 넣는다. 새로 저장하면 다시 하기 목록은 비운다. 최근 [UndoLimit]단계만 남긴다. 넣었으면 true */
    private fun remember(step: UndoStep?, label: String?): Boolean {
        if (step == null) return false
        if (label == null) {
            Files.deleteIfExists(step.file)
            return false
        }
        undoStack.addLast(UndoStep(label, step.file, step.version))
        while (undoStack.size > UndoLimit) Files.deleteIfExists(undoStack.removeFirst().file)
        redoStack.forEach { Files.deleteIfExists(it.file) }
        redoStack.clear()
        refreshUndoLabels()
        return true
    }

    private fun refreshUndoLabels() {
        undoLabel = undoStack.lastOrNull()?.label
        redoLabel = redoStack.lastOrNull()?.label
    }

    /** 다른 곳에서 파일을 바꿔 쌓인 단계가 맞지 않게 되면 모두 버린다. */
    private fun forgetSteps() {
        (undoStack + redoStack).forEach { Files.deleteIfExists(it.file) }
        undoStack.clear()
        redoStack.clear()
        refreshUndoLabels()
    }

    /** 마지막 저장을 되돌린다(Ctrl+Z). 그사이 다른 곳에서 파일을 바꿨으면 되돌리지 않고 알린다. */
    fun undo() = moveStep(undoStack, redoStack, "되돌림")

    /** 되돌린 것을 다시 한다(Ctrl+Shift+Z, Ctrl+Y). */
    fun redo() = moveStep(redoStack, undoStack, "다시 함")

    private fun moveStep(from: ArrayDeque<UndoStep>, to: ArrayDeque<UndoStep>, verb: String) {
        val support = undoSupport ?: return
        val step = from.lastOrNull() ?: run {
            toast = if (verb == "되돌림") "되돌릴 작업 없음" else "다시 할 작업 없음"
            return
        }
        val dir = undoDir ?: return
        // 지금 내용을 복사해 둔 뒤 그 단계의 내용으로 바꾼다. 복사해 둔 것은 반대쪽 목록에 들어간다.
        submit({
            if (support.dataVersion() != step.version) throw ApiException(ApiError.INVALID, "다른 창이나 AI 연결에서 파일이 바뀌어 되돌릴 수 없습니다. 바뀐 내용을 확인하세요.")
            val now = dir.resolve("step-${undoCount++}.sqlite")
            support.point(now)
            support.restore(step.file)
            UndoStep(step.label, now, support.dataVersion())
        }, finish = { result, unused ->
            unused?.let { Files.deleteIfExists(it.file) }
            result.onSuccess { back ->
                from.removeLast()
                Files.deleteIfExists(step.file)
                to.addLast(back)
                refreshUndoLabels()
                saved()
                toast = "$verb: ${step.label}"
            }.onFailure {
                forgetSteps()
                error = sentenceOf(it)
            }
        }, record = false)
    }

    private fun saved() {
        revision++
        savedAt = nowTime()
        if (worker != null) read({ semesters() }) { knownSemesters = it }
    }

    /**
     * 사용자 동작 1개 = [api] 호출 1개. [call] 안에서는 호출을 하나만 한다. 호출마다 따로 저장되므로 둘을 묶어 되돌릴 수 없다.
     * 성공하면 화면을 다시 읽고 [done]을 토스트로 보여 준 뒤 [then]에 결과가 전달된다.
     * 실패하면 [api]에서 받은 문장을 오류 창에 그대로 보여 주고 [failed]가 불린다. 화면에서는 오류 문장을 만들지 않는다.
     * 결과는 저장이 끝난 뒤에 전달되므로, 저장한 뒤에 할 일은 [then]에 적는다.
     */
    fun <T> write(done: String? = null, then: (T) -> Unit = {}, failed: () -> Unit = {}, call: OccupyApi.() -> T) = submit(call) { result, step ->
        result.onSuccess {
            val undoable = remember(step, done)
            saved()
            if (done != null) {
                toast = done
                toastUndoable = undoable
            }
            then(it)
        }.onFailure {
            remember(step, null)
            error = sentenceOf(it)
            failed()
        }
    }

    /**
     * 중복 경고가 있을 수 있는 저장. 새 중복이 생기면 아무것도 저장하지 않고 그 중복 목록이 [then]에 전달된다(사유를 받아 다시 부르면 된다).
     * 저장되면 빈 목록이 전달된다. 오류면 [then]은 불리지 않고, 오류 문장은 [write]와 같이 [api]에서 받은 것을 보여 준다.
     */
    fun save(done: String, then: (List<ConflictDTO>) -> Unit = {}, call: OccupyApi.() -> SaveResult<*>) = submit(call) { result, step ->
        result.onSuccess {
            when (it) {
                is SaveResult.Conflicted -> {
                    remember(step, null)
                    then(it.conflicts)
                }
                is SaveResult.Saved -> {
                    val undoable = remember(step, done)
                    saved()
                    toast = done
                    toastUndoable = undoable
                    then(emptyList())
                }
            }
        }.onFailure {
            remember(step, null)
            error = sentenceOf(it)
        }
    }

    /**
     * 오래 걸리는 작업(시간표 그림 만들기, 파일 쓰기)을 화면 스레드 밖에서 실행해, 그동안 창이 멈추지 않게 한다.
     * 시간표 한 장을 그리는 순간만은 화면 스레드에서 실행된다(export.renderSheet). 장과 장 사이에는 화면 스레드가 비어 창이 계속 반응한다.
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
            post {
                busy = null
                done(result)
            }
        }
    }

    // ---- MCP ----

    /** MCP로 수행된 동작(오래된 것부터) */
    var mcpActivities by mutableStateOf(runCatching(readMcpActivities).getOrNull().orEmpty())
        private set

    /** 새로 등록됐지만 아직 결과 창으로 알리지 않은 신청 */
    private var aiPending = emptyList<RoomUsageId>()

    /** 이 창에서 저장한 신청. 기록에서 다시 읽어도 한 번만 알린다. */
    private var aiSaved = emptySet<RoomUsageId>()

    /** 아직 처리하지 않은 등록 요청과, 이미 처리한 요청의 번호 */
    private var aiWaiting = emptyList<AiRequest>()
    private var aiAnswered = emptySet<String>()

    /**
     * AI 요청 차단 스위치의 상태. 스위치가 없는 화면(테스트 등)에서는 null이다.
     * 켜는 것은 [switchAi]로만 한다. 스위치의 파일이 화면 밖에서 지워져도 켜진 것으로 보지 않는다.
     */
    var aiSwitchState by mutableStateOf(aiSwitch?.let { runCatching(it::state).getOrDefault(AiSwitchState(on = false)) })
        private set

    internal class McpNews(val activities: List<McpActivityDTO>?, val requests: List<AiRequest>?, val switch: AiSwitchState? = null, val abnormal: String? = null)

    /** 등록 요청과 MCP 동작 기록을 읽는다. 파일을 읽으므로 화면 스레드 밖에서 부른다. 읽지 못하면 다음 차례에 다시 읽는다. */
    internal fun pollMcp() = McpNews(
        runCatching(readMcpActivities).getOrNull(), runCatching { aiRequests?.waiting() }.getOrNull(),
        runCatching { aiSwitch?.state() }.getOrNull(), runCatching { aiRequests?.abnormal() }.getOrNull(),
    )

    /** 스위치를 사용자가 직접 켜거나 끈다. 끄면 기다리던 등록 요청을 버린다. */
    fun switchAi(on: Boolean) {
        val switch = aiSwitch ?: return
        try {
            if (on) switch.turnOn() else switch.turnOff(null)
            aiSwitchState = switch.state()
        } catch (e: java.io.IOException) {
            error = "AI 요청 차단 스위치의 상태를 저장하지 못했습니다. 다시 시도하세요. (${e.message})"
            return
        }
        if (!on) dropAiRequests()
    }

    /** 자동 차단 정책에 해당해 스위치가 꺼졌다. [state]는 꺼진 뒤의 상태이다. */
    private fun aiTripped(state: AiSwitchState) {
        aiSwitchState = state
        dropAiRequests()
        error = "비정상적인 AI 요청이 들어와 AI 요청 차단 스위치가 자동으로 꺼졌습니다. 까닭: ${state.reason ?: "확인할 수 없음"}. ‘AI 사용 등록’ 화면에서 내역을 확인한 뒤 스위치를 켜세요."
    }

    /** 기다리던 등록 요청을 버리고 확인하는 창을 닫는다. 저장하는 중인 한 건은 끝까지 저장된다. */
    private fun dropAiRequests() {
        aiWaiting = emptyList()
        (sheet as? Sheet.AiRequests)?.let { if (!it.approval.running) sheet = null }
        worker?.execute { runCatching { aiRequests?.discardAll() } } ?: runCatching { aiRequests?.discardAll() }
    }

    /** 스위치의 파일과 들어온 요청을 보고 스위치의 상태를 맞춘다. 꺼져 있으면 true */
    private fun aiIsOff(news: McpNews): Boolean {
        val switch = aiSwitch ?: return false
        val mine = aiSwitchState ?: return false
        val file = news.switch
        if (mine.on && file != null && !file.on) aiTripped(file)
        else if (mine.on && news.abnormal != null) {
            runCatching { switch.turnOff(news.abnormal) }
            aiTripped(runCatching(switch::state).getOrNull()?.takeIf { !it.on } ?: AiSwitchState(on = false, reason = news.abnormal))
        } else if (!mine.on) {
            // 화면에서 켜지 않았는데 파일이 지워졌으면 다시 적는다. 들어온 요청은 받지 않고 버린다.
            if (file?.on == true) runCatching { switch.turnOff(mine.reason) }
            if (news.requests?.isNotEmpty() == true) dropAiRequests()
        }
        return aiSwitchState?.on == false
    }

    /**
     * [pollMcp]의 결과를 반영한다. 등록 요청이 있으면 확인하는 창([Sheet.AiRequests])을, 새로 등록된 것이 있으면 결과 창([Sheet.AiRegistered])을 띄운다.
     * 다른 창이 열려 있거나 저장하는 중이면 끝난 뒤로 미룬다. 입력하던 내용이나 수정 창에서 견줄 원래 값이 바뀌지 않게 한다.
     */
    internal fun receiveMcp(news: McpNews) {
        val off = aiIsOff(news)
        val before = aiWaiting
        if (news.requests != null && !off) aiWaiting = news.requests.filter { it.id !in aiAnswered }
        if (news.activities != null) {
            // 기록 파일을 지워 새로 시작했으면 지금 있는 것이 모두 새 기록이다.
            val known = mcpActivities.size.takeIf { news.activities.take(it) == mcpActivities } ?: 0
            aiPending += news.activities.drop(known).filter { it.outcome == McpOutcome.REGISTERED }.mapNotNull { it.usageId }.filter { it !in aiSaved }
            mcpActivities = news.activities
        }
        val open = sheet
        if (saving || busy != null) return
        if (open is Sheet.AiRequests) return open.approval.offer(aiWaiting)
        if (open == null && aiWaiting.isNotEmpty()) {
            // 여러 건이 들어오는 중이면 다 들어온 뒤에 한 창으로 띄운다.
            if (aiWaiting == before) sheet = Sheet.AiRequests(AiApproval(this, aiWaiting))
            return
        }
        showAiRegistered()
    }

    private fun showAiRegistered(declined: Int = 0, blocked: Int = 0) {
        val open = sheet
        if (aiPending.isEmpty() || open != null && open !is Sheet.AiRegistered) return
        val before = open ?: Sheet.AiRegistered(emptyList(), declined, blocked)
        sheet = before.copy(ids = before.ids + aiPending)
        aiPending = emptyList()
        revision++
    }

    /** 요청 하나를 저장하고 AI에 알린다. 저장된 뒤에 알리지 못한 것은 저장 실패가 아니다. 결과는 [then]에 전달되며, 저장하지 않았으면 null이다. */
    internal fun saveAiRequest(request: AiRequest, save: OccupyApi.() -> AiAnswer.Registered?, then: (Result<RoomUsageId?>) -> Unit) = submit(
        { save()?.also { tellAi(request, it) } },
    ) { result, step ->
        val saved = result.getOrNull()
        // AI 요청을 등록한 것도 되돌릴 수 있다.
        remember(step, saved?.let { "AI 사용 등록" })
        if (saved != null) aiAnswered += request.id
        then(result.map { it?.usageId })
    }

    /** 요청들을 저장하고 난 뒤 화면을 다시 읽는다. [close]면 창을 닫고 결과 창을 띄운다. */
    internal fun aiRequestsSaved(ids: List<RoomUsageId>, close: Boolean) {
        aiSaved += ids
        aiPending += ids
        // 저장하지 못한 것도 그사이 달라진 내용으로 다시 확인한다.
        if (ids.isEmpty()) revision++ else saved()
        if (close) closeAiRequests()
    }

    internal fun answerAiRequest(request: AiRequest, answer: AiAnswer) {
        aiAnswered += request.id
        worker?.execute { tellAi(request, answer) } ?: tellAi(request, answer)
    }

    /** 확인하는 창을 닫는다. 등록한 것이 있으면 등록하지 않은 건수와 함께 결과 창을 띄운다. */
    internal fun closeAiRequests(declined: Int = 0, blocked: Int = 0) {
        sheet = null
        showAiRegistered(declined, blocked)
    }

    private fun tellAi(request: AiRequest, answer: AiAnswer) {
        runCatching { aiRequests?.answer(request, answer) }.onFailure { System.err.println("등록 요청의 결과를 AI에 알리지 못함: $it") }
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
        // 안내 중에는 ←·→(또는 Enter)로 단계를 넘기고 Esc로 끝낸다. 다른 단축키는 막는다.
        tourStep?.let { step ->
            when (e.key) {
                Key.Escape -> endTour()
                Key.DirectionRight, Key.Enter -> if (step == (tour?.steps?.lastIndex ?: 0)) endTour() else tourStep = step + 1
                Key.DirectionLeft -> if (step > 0) tourStep = step - 1
            }
            return true
        }
        when {
            // 긴 작업이 끝나기 전에는 Esc로 그 창을 닫지 않는다.
            e.key == Key.Escape && busy != null -> Unit
            // 버릴지 묻는 창에서 Esc는 ‘아니요’다.
            e.key == Key.Escape && discardPrompt != null -> discardPrompt = null
            e.key == Key.Escape && datePicker -> datePicker = false
            // 여러 건을 Esc 한 번에 물리치지 않게, 한 건일 때만 ‘등록 안 함’으로 본다.
            // 입력한 사용자가 있으면 버릴지 먼저 묻는다.
            e.key == Key.Escape && sheet is Sheet.AiRequests -> (sheet as Sheet.AiRequests).approval.let { if (!it.several) guardDiscard(sheetDirty) { it.decline() } }
            e.key == Key.Escape && sheet != null -> closeSheet()
            e.key == Key.Escape && peekWhat != null -> peekWhat = null
            sheet != null || discardPrompt != null -> return false
            // 되돌리기·다시 하기: 열린 창이 없을 때만. 입력란의 글자 되돌리기는 입력란이 먼저 처리한다.
            ctrl && e.key == Key.Z && !e.isShiftPressed -> undo()
            ctrl && (e.key == Key.Z && e.isShiftPressed || e.key == Key.Y) -> redo()
            ctrl && e.key == Key.N -> sheet = Sheet.NewBooking
            ctrl && e.key == Key.P -> sheet = Sheet.Export
            ctrl && e.key == Key.Backslash -> toggleSidebar(wide)
            ctrl && e.key == Key.F -> go(View.List)
            ctrl && e.key == Key.G && (onList || onTimetable) -> { if (onList) monthlyList = true; datePicker = true }
            ctrl || e.isAltPressed -> return false
            // 시간표·전체 현황과 월별 목록에서 ←·→로 넘기고 T로 오늘로 간다(날짜 이동 단추의 도움말과 같다).
            (onTimetable || onList && monthlyList) && e.key == Key.DirectionLeft -> step(forward = false, big = e.isShiftPressed)
            (onTimetable || onList && monthlyList) && e.key == Key.DirectionRight -> step(forward = true, big = e.isShiftPressed)
            (onTimetable || onList && monthlyList) && e.key == Key.T && !e.isShiftPressed -> moveTo(today())
            else -> return false
        }
        return true
    }

    fun close() {
        forgetSteps()
        undoDir?.let { dir -> runCatching { Files.deleteIfExists(dir) } }
        onClose()
    }
}

/** [OccupyApi]에서 받은 문장. 그 밖에서 난 예외(화면 쪽 실수)만 여기서 알린다. */
internal fun sentenceOf(e: Throwable): String = when (e) {
    is ApiException -> e.message
    is Exception -> "변경 내용이 저장되지 않았습니다. (${e.message})"
    else -> throw e
}
