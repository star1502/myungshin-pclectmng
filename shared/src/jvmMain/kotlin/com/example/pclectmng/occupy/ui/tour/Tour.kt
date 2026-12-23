package com.example.pclectmng.occupy.ui.tour

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.TimetableMode
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.*
import java.util.prefs.Preferences
import kotlin.math.roundToInt

/**
 * 화면 안내(스포트라이트). 단계마다 앱 화면을 그 단계의 화면으로 옮기고([TourStep.setup]),
 * 강조할 요소([TourStep.target])만 밝게 남긴 채 나머지를 어둡게 덮은 뒤 그 옆에 설명 카드를 띄운다.
 * 강조할 요소는 화면 쪽에서 [tourTarget]으로 위치를 알린다. 요소가 보이지 않으면(창이 좁아 사이드바가 접혔을 때 등) 카드만 가운데에 띄운다.
 *
 * 하루 교육 기준에 맞춰 처음 실행할 때는 핵심 6단계([CoreTour])만 보여 준다.
 * 다른 화면은 처음 열 때 그 화면의 안내([ScreenTours], 1단계)가 짧게 나온다. ‘사용 안내 다시 보기’는 모두를 이어서 보여 준다([FullTour]).
 */
internal class TourStep(val target: String?, val title: String, val body: String, val setup: AppState.() -> Unit = {})

/** 안내 한 묶음. [id]로 본 적이 있는지 기록한다. */
internal class Tour(val id: String, val steps: List<TourStep>)

/** 시간표를 주 보기로 되돌린다. 핵심 안내의 단계들이 이 화면에서 시작한다. */
private fun AppState.weekView() {
    if (view != View.Week) go(View.Week)
    timetableMode = TimetableMode.WEEK
    peekWhat = null
}

/** [to] 화면이 아니면 그 화면으로 옮긴다(이미 그 화면이면 그대로 둔다). */
private fun AppState.show(vararg to: View) {
    if (view !in to) go(to.first())
}

private val Semester = TourStep("semester", "학기 선택", "시간표와 목록은 여기서 고른 학기만 보여 줍니다. 학기 범위 밖의 날짜는 흐리게 표시되고 누를 수 없습니다.") { weekView() }
private val EmptyCells = TourStep(
    "week-grid", "빈 칸을 끌어 등록하기",
    "빈 칸을 한 번 누르면 1시간짜리, 위아래로 끌면 끈 시간만큼 사용 등록 창이 열립니다. 오른쪽 위 ‘사용 등록’(Ctrl+N)으로도 등록합니다. 블록을 누르면 오른쪽에 상세가 열립니다.",
) { weekView() }
private val Legend = TourStep("legend", "범례 칩", "유형별 색입니다. 칩을 누르면 그 유형의 블록을 숨기고, 다시 누르면 보입니다. 파란 빗금은 확정 전 예약입니다.") { weekView() }
private val ViewUnit = TourStep(
    "view-unit", "주·월·학기 보기",
    "‘월’은 정규수업을 뺀 모든 사용을 한 달 달력으로, ‘학기’는 한 학기의 반복 일정을 요일 열에 모아 보여 줍니다. 지금 화면이 월 보기입니다.",
) {
    weekView()
    timetableMode = TimetableMode.MONTH
}
private val SaveAndUndo = TourStep("file", "저장과 되돌리기", "모든 변경은 누르는 즉시 이 파일에 저장됩니다. 잘못 저장했으면 Ctrl+Z나 알림의 ‘되돌리기’로 되돌립니다.") { weekView() }
private val Rooms = TourStep("rooms", "강의실별 시간표", "강의실을 누르면 그 강의실의 주간 시간표가 열립니다. 주황색 숫자는 그 강의실의 사유 없는 중복 수입니다.") { weekView() }
private val DateNav = TourStep("date-nav", "날짜 이동", "« ‹ 오늘 › »로 주를 넘깁니다. 키보드의 ←·→로 넘기고 T로 오늘로 갑니다. 달력 버튼(Ctrl+G)으로 날짜를 바로 고를 수 있습니다.") { weekView() }

private val OverviewStep = TourStep("overview", "전체 현황", "모든 강의실의 하루를 한눈에 봅니다. 시간이 겹친 사용은 줄을 나누어 그립니다. 강의실 이름을 누르면 그 강의실의 시간표로 갑니다.") { show(View.Overview) }
private val FindStep = TourStep("find-bar", "빈 강의실 찾기", "날짜(또는 요일)와 시간대를 넣으면 그 시간에 비어 있는 강의실을 찾습니다. 찾은 강의실의 ‘바로 등록’으로 곧바로 등록합니다.") { show(View.FindVacant) }
private val ListStep = TourStep("list-filters", "목록에서 찾기", "이름·사용자·강의실로 찾고, 칩으로 유형을 거릅니다. 정규수업은 ‘수업 목록’, 나머지는 ‘사용 목록’에 있습니다. 취소된 사용은 ‘취소된 사용만 보기’로 봅니다.") { show(View.List, View.Classes) }
private val ConflictsStep = TourStep("conflicts-tabs", "중복", "같은 강의실·같은 시간에 겹친 일정입니다. 한쪽을 옮기거나 휴강하거나, 사유를 입력해 ‘사유 있는 중복’으로 둡니다.") { show(View.Conflicts) }
private val SettingsStep = TourStep("settings-tabs", "설정", "강의실·프로그램·학기·공휴일을 관리합니다. 학기와 공휴일은 학기가 시작하기 전에 먼저 등록합니다.") { show(View.Rooms, View.Programs, View.Semesters, View.Holidays) }

/** 처음 실행할 때 저절로 뜨는 핵심 6단계 */
internal val CoreTour = Tour(
    "core",
    listOf(
        TourStep(
            null, "강의실 사용관리 시작하기",
            "가장 많이 쓰는 버튼 다섯 가지를 차례로 보여 드립니다. ‘다음’을 누르면 화면이 저절로 넘어갑니다. 다른 화면은 처음 열 때 그 화면의 안내가 짧게 나옵니다.",
        ) { weekView() },
        Semester, EmptyCells, Legend, ViewUnit, SaveAndUndo,
    ),
)

/** 화면을 처음 열 때 한 번 뜨는 그 화면의 안내 */
internal val ScreenTours: Map<View, Tour> = run {
    val list = Tour("list", listOf(ListStep))
    val settings = Tour("settings", listOf(SettingsStep))
    mapOf(
        View.Overview to Tour("overview", listOf(OverviewStep)),
        View.FindVacant to Tour("find", listOf(FindStep)),
        View.List to list, View.Classes to list,
        View.Conflicts to Tour("conflicts", listOf(ConflictsStep)),
        View.Rooms to settings, View.Programs to settings, View.Semesters to settings, View.Holidays to settings,
    )
}

/** ‘사용 안내 다시 보기’: 핵심 안내와 화면별 안내를 이어서. 끝나면 모든 안내를 본 것으로 기록한다. */
internal val FullTour = Tour(
    "all",
    listOf(
        TourStep(
            null, "강의실 사용관리 안내",
            "주요 화면과 버튼을 차례로 보여 드립니다. ‘다음’을 누르면 화면이 저절로 넘어갑니다. 언제든 ‘건너뛰기’(Esc)로 끝낼 수 있습니다.",
        ) { weekView() },
        Semester, Rooms, EmptyCells, Legend, DateNav, ViewUnit,
        OverviewStep, FindStep, ListStep, ConflictsStep, SettingsStep, SaveAndUndo,
    ),
)

/** 본 안내의 id. 처음 실행할 때와 화면을 처음 열 때 한 번만 저절로 띄운다. */
object TourSeen {
    private val prefs = Preferences.userRoot().node("pclectmng")
    fun get(): Set<String> =
        prefs.get("tours", "").split(",").filter { it.isNotBlank() }.toSet() + listOfNotNull("core".takeIf { prefs.getBoolean("tourSeen", false) })
    fun add(id: String) = prefs.put("tours", (get() + id).joinToString(","))
}

/** 화면 요소의 위치를 안내에 알린다. 안내가 떠 있지 않아도 위치만 기록하므로 화면은 그대로다. */
fun Modifier.tourTarget(appState: AppState, id: String): Modifier = composed {
    DisposableEffect(appState, id) { onDispose { appState.tourTargets.remove(id) } }
    onGloballyPositioned { coords ->
        val r = coords.boundsInRoot()
        if (appState.tourTargets[id] != r) appState.tourTargets[id] = r
    }
}

/**
 * 안내 화면. 강조할 요소 둘레만 남기고 어둡게 덮은 뒤(클릭은 막는다) 설명 카드를 그 아래(자리가 없으면 위)에 띄운다.
 * 카드: 제목, 설명, 단계 번호, 건너뛰기·이전·다음(마지막은 시작하기).
 */
@Composable
fun TourOverlay(appState: AppState) {
    val tour = appState.tour ?: return
    val index = appState.tourStep ?: return
    val step = tour.steps.getOrNull(index) ?: return
    val c = LocalPalette.current
    LaunchedEffect(index) { step.setup(appState) }
    val hole = step.target?.let { appState.tourTargets[it] }
    Box(Modifier.fillMaxSize()) {
        // 1. 어두운 막: 강조할 요소 둘레만 뚫는다. 막을 눌러도 아무 일도 일어나지 않는다.
        Canvas(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
            val pad = 6.dp.toPx()
            val radius = CornerRadius(10.dp.toPx())
            val cut = hole?.let { Rect(it.left - pad, it.top - pad, it.right + pad, it.bottom + pad) }
            val path = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                cut?.let { addRoundRect(RoundRect(it, radius)) }
            }
            drawPath(path, Color.Black.copy(alpha = 0.55f))
            cut?.let { drawRoundRect(c.accent, it.topLeft, it.size, radius, style = Stroke(2.dp.toPx())) }
        }
        // 2. 설명 카드: 강조한 요소 아래, 자리가 모자라면 위, 요소가 없으면 가운데
        Layout(content = { TourCard(appState, tour, index, step) }) { measurables, constraints ->
            val card = measurables.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
            val gap = 14.dp.roundToPx()
            val (x, y) = if (hole == null) {
                (constraints.maxWidth - card.width) / 2 to (constraints.maxHeight - card.height) / 2
            } else {
                val below = hole.bottom.roundToInt() + gap
                val above = hole.top.roundToInt() - gap - card.height
                val top = when {
                    below + card.height <= constraints.maxHeight -> below
                    above >= 0 -> above
                    else -> (constraints.maxHeight - card.height) / 2
                }
                // 요소가 화면을 거의 다 차지하면(시간표 격자) 카드를 요소 안쪽 오른쪽 아래에 둔다.
                val left = (hole.left.roundToInt()).coerceIn(gap, (constraints.maxWidth - card.width - gap).coerceAtLeast(gap))
                left to top.coerceIn(gap, (constraints.maxHeight - card.height - gap).coerceAtLeast(gap))
            }
            layout(constraints.maxWidth, constraints.maxHeight) { card.place(x, y) }
        }
    }
}

@Composable
private fun TourCard(appState: AppState, tour: Tour, index: Int, step: TourStep) {
    val c = LocalPalette.current
    val last = index == tour.steps.lastIndex
    // 한 단계뿐인 화면 안내는 단계 번호와 이전·건너뛰기 없이 ‘확인’ 하나만 둔다.
    val single = tour.steps.size == 1
    Column(
        Modifier.width(380.dp).background(c.surface, MSShape.xl).border(MSStroke.thin, c.line, MSShape.xl).padding(MSSpace.xl),
        verticalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        Txt(step.title, MSType.title3)
        Txt(step.body, MSType.body, c.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            Txt(if (single) "" else "${index + 1} / ${tour.steps.size}", MSType.caption.tnum(), c.textSecondary, Modifier.weight(1f))
            if (!single && !last) MSButton("건너뛰기", { appState.endTour() }, kind = Btn.Plain, size = BtnSize.Sm)
            if (!single) MSButton("이전", { appState.tourStep = index - 1 }, size = BtnSize.Sm, enabled = index > 0)
            MSButton(
                when {
                    !last -> "다음"
                    single -> "확인"
                    else -> "시작하기"
                },
                { if (last) appState.endTour() else appState.tourStep = index + 1 }, kind = Btn.Primary, size = BtnSize.Sm,
            )
        }
    }
}
