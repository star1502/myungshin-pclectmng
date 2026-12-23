package com.example.pclectmng.occupy.ui.week

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

/** 강의실 주간 시간표(창이 좁으면 하루 보기) */
@Composable
fun WeekScreen(appState: AppState, rooms: List<ClassroomDTO>, compact: Boolean) {
    val c = LocalPalette.current
    val room = rooms.firstOrNull { it.id == appState.roomId }
    if (room == null) {
        MSEmpty("강의실이 없습니다", "설정의 ‘강의실’에서 강의실을 먼저 추가하세요.", Modifier.fillMaxSize(), Lucide.building, "강의실 추가하러 가기") { appState.go(View.Rooms) }
        return
    }
    val monday = appState.day.mondayOfWeek()
    val data = appState.screenData(room.id, monday) {
        WeekData(
            effectiveOccupancies(room.id, monday, monday.plus(6, DateTimeUnit.DAY)),
            suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet(),
            semesters(), room.programs.size, movedAway(this, room, rooms, monday, monday.plus(6, DateTimeUnit.DAY)),
        )
    } ?: return
    val term = data.semesters.firstOrNull { it.id == appState.semesterId }.takeIf { appState.timetableMode == TimetableMode.SEMESTER }
    val month = if (appState.timetableMode == TimetableMode.MONTH) {
        appState.screenData(room.id, appState.day.year, appState.day.month) { loadMonth(this, room, appState.day) } ?: return
    } else null
    var hidden by remember { mutableStateOf(setOf<Kind>()) }
    val hasSunday = data.occurrences.any { it.date.dayOfWeek == DayOfWeek.SUNDAY && kindOf(it.usageType, it.isPending) !in hidden }
    val days = (0 until if (hasSunday) 7 else 6).map { monday.plus(it, DateTimeUnit.DAY) }

    /**
     * 머리: 제목 · 날짜 이동 · 보고 있는 범위 · 주|월|학기 · 범례.
     * 창이 좁거나 사이드 피크가 열려 자리가 모자라면 주|월·범례가 다음 줄로 내려간다(cr-toolbar의 flex-wrap).
     */
    @Composable
    fun firstRow() {
        ScreenHeader(
            title = room.name, subtitle = "${room.seatsLabel} · 프로그램 ${data.programCount}개",
            leading = { BackButton(appState) },
            controls = {
                Spacer(Modifier.width(MSSpace.xs))
                if (appState.timetableMode == TimetableMode.SEMESTER) MSSegmented(TermPart.entries.map { it.label }, appState.termPart.ordinal, {
                    appState.termPart = TermPart.entries[it]
                    appState.peekWhat = null
                })
                else Box(Modifier.tourTarget(appState, "date-nav")) { TimetableNav(appState) }
                val rangeMeta = when {
                    term != null -> appState.termPart.of(term).let { period(it.start, it.endInclusive) to termSubtitle(term, appState.termPart) }
                    appState.timetableMode == TimetableMode.SEMESTER -> null
                    month != null -> monthTitle(month.first) to "사용 ${month.countInMonth}회 · 정규수업 제외"
                    !compact -> "${days.first().short()} – ${days.last().day}일" to "${days.first().year}년"
                    else -> null
                }
                rangeMeta?.let { (head, sub) ->
                    Column {
                        Txt(head, MSType.title3.tnum(), maxLines = 1)
                        Txt(sub, MSType.caption, c.textSecondary, maxLines = 1)
                    }
                }
            },
            trailing = {
                Box(Modifier.tourTarget(appState, "view-unit")) {
                    MSSegmented(TimetableMode.entries.map { it.label }, appState.timetableMode.ordinal, {
                        appState.timetableMode = TimetableMode.entries[it]
                        appState.peekWhat = null
                    })
                }
                if (!compact && month != null) {
                    MonthLegend()
                    MSCheckbox(appState.monthEndTime, { appState.monthEndTime = !appState.monthEndTime }, "종료 시간 표시")
                } else if (!compact) {
                    Box(Modifier.tourTarget(appState, "legend")) {
                        Legend(hidden) { k ->
                            // ‘정규 외 · 외부 대여’ 칩 하나가 두 유형을 함께 숨긴다.
                            val group = if (k == Kind.NonRegular) setOf(Kind.NonRegular, Kind.External) else setOf(k)
                            hidden = if (k in hidden) hidden - group else hidden + group
                        }
                    }
                    if (term == null && data.moved.isNotEmpty()) MSCheckbox(appState.hideMoved, { appState.hideMoved = !appState.hideMoved }, "이동한 수업 숨기기")
                }
                ScreenActions(appState)
            },
        )
    }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        firstRow()
        when {
            term != null -> TermView(appState, room, term, appState.termPart, hidden, Modifier.weight(1f))
            appState.timetableMode == TimetableMode.SEMESTER -> MSEmpty("학기를 먼저 선택하세요", "사이드바 위의 학기 선택에서 학기를 선택하면 그 학기의 사용이 모두 표시됩니다.", Modifier.fillMaxSize())
            month != null -> MonthGrid(appState, month, Modifier.weight(1f))
            compact -> DayList(appState, days, data, hidden)
            else -> WeekGrid(
                days, data.occurrences, data.suppressed, appState.peekWhat,
                onSelect = { appState.peekWhat = PeekTarget(it.usageId, it.occupancyId, it.date) },
                modifier = Modifier.weight(1f).tourTarget(appState, "week-grid"),
                // 상세가 열려 있으면 빈 칸을 눌러 닫고, 닫혀 있으면 그 날짜와 시간(한 시간)으로 사용 등록을 연다.
                onEmpty = { date, start ->
                    if (appState.peekWhat != null) appState.peekWhat = null
                    else appState.sheet = Sheet.NewBookingAt(date, start, LocalTime.fromSecondOfDay(minOf(start.toSecondOfDay() + 3600, 24 * 3600 - 60)), roomId = room.id)
                },
                onDragRange = { date, start, end ->
                    appState.peekWhat = null
                    appState.sheet = Sheet.NewBookingAt(date, start, end, roomId = room.id)
                },
                onDoubleSelect = { appState.sheet = Sheet.Edit(PeekTarget(it.usageId, it.occupancyId, it.date)) },
                hidden = hidden, moved = if (appState.hideMoved) emptyList() else data.moved,
            )
        }
    }
}

private class WeekData(
    val occurrences: List<EffectiveOccupancyDTO>, val suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    val semesters: List<SemesterDTO>, val programCount: Int, val moved: List<MovedSlot>,
)

// ---------------------------------------------------------------------------
//  하루 보기(창 폭 720~959): 요일 탭 + 시간순 목록
// ---------------------------------------------------------------------------

/**
 * 하루 보기 본문. 위에서부터:
 *  1. 요일 탭: 이번 주의 날짜들([DayTabs])
 *  2. 고른 날의 날짜·건수, 공휴일 배지, 오른쪽에 주간 시간표 안내
 *  3. 그날의 사용: 시작 시간순으로 한 줄에 하나씩([DayItem]). 없으면 빈 화면
 */
@Composable
private fun DayList(appState: AppState, days: List<LocalDate>, data: WeekData, hidden: Set<Kind>) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    val day = appState.day
    val items = layoutDay(data.occurrences.filter { it.date == day }, data.suppressed, hidden).sortedBy { it.o.startTime }
    Column(Modifier.fillMaxSize().fadingVerticalScroll().padding(horizontal = MSSpace.xl, vertical = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        // 1. 요일 탭
        DayTabs(appState, days, holidays)
        // 2. 고른 날
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("${day.label()} · ${items.size}건", MSType.title3)
            holidays[day]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
            Spacer(Modifier.weight(1f))
            Txt("창을 넓히면 주간 시간표가 표시됩니다", MSType.caption, c.textSecondary)
        }
        // 3. 그날의 사용
        if (items.isEmpty()) MSEmpty("이날에는 사용이 없습니다", "다른 날짜를 선택하거나 ‘사용 등록’으로 새 사용을 등록하세요.", Modifier.fillMaxWidth(), Lucide.calendarDays, "사용 등록") { appState.sheet = Sheet.NewBooking }
        items.forEach { p -> DayItem(appState, p) }
    }
}

/** 하루 보기의 요일 탭: 날짜 숫자와 요일. 고른 날은 바탕을 칠하고 테두리를 두르며, 일요일·공휴일은 빨간 글자다. 누르면 그날로 옮긴다. 선택된 학기 밖의 날은 흐리게 표시되고 눌리지 않는다. */
@Composable
private fun DayTabs(appState: AppState, days: List<LocalDate>, holidays: Map<LocalDate, String>) {
    val c = LocalPalette.current
    val day = appState.day
    val limit = LocalDayLimit.current
    Row(
        Modifier.fillMaxWidth().background(c.surfaceWindow, MSShape.md).border(MSStroke.thin, c.line, MSShape.md).padding(MSSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs),
    ) {
        days.forEach { d ->
            val selected = d == day
            val enabled = limit == null || d in limit
            val isRed = enabled && (d in holidays || d.dayOfWeek == DayOfWeek.SUNDAY)
            val muted = if (enabled) c.textSecondary else c.textDisabled
            val tab: @Composable () -> Unit = {
                Column(
                    Modifier.fillMaxWidth().interactive({ appState.moveTo(d) }, MSShape.sm, if (selected) c.surface else Color.Transparent, enabled = enabled)
                        .border(MSStroke.thin, if (selected) c.lineStrong else Color.Transparent, MSShape.sm).padding(vertical = MSSpace.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Txt("${d.day}", MSType.bodyStrong.tnum(), if (isRed) c.danger else if (selected) c.text else muted)
                    Txt(dayName(d.dayOfWeek), MSType.caption, if (isRed) c.danger else muted)
                }
            }
            // 학기 밖이라 꺼진 날은 마우스를 올리면 그 까닭을 알린다.
            if (enabled) Box(Modifier.weight(1f)) { tab() } else WithTooltip(OutOfTermTip, Modifier.weight(1f)) { tab() }
        }
    }
}

/**
 * 하루 보기의 사용 한 줄: 왼쪽에 시간 범위, 오른쪽에 타일. 타일은 위에서부터
 *  1. 유형 표기와 중복·무시한 중복·일시 변경 배지
 *  2. 사용 이름
 *  3. 사람(담당자나 부서)과 인원
 * 처리하지 않은 중복이면 타일 둘레에 외곽선을 두른다. 누르면 그 일정의 상세가 열린다.
 */
@Composable
private fun DayItem(appState: AppState, p: Placed) {
    val c = LocalPalette.current
    val o = p.o
    val tile = resolveTileStyle(o, appState.peekWhat)
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        Txt(timeRange(o.startTime, o.endTime), MSType.bodyStrong.tnum(), modifier = Modifier.width(110.dp).padding(top = MSSpace.md))
        Column(
            Modifier.weight(1f).thenIf(p.conflict) { conflictOutline(c.conflictLine) }
                .kindTile(tile.colors, tile.mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) })
                .padding(start = tilePaddingStart(13.dp, MSSpace.ml), end = MSSpace.ml, top = MSSpace.md, bottom = MSSpace.md),
            verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
        ) {
            // 1. 유형과 배지
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                MSTag(tile.kind)
                if (p.conflict) MSBadge("중복", Badge.Warning, Lucide.triangleAlert)
                if (p.suppressed) MSBadge("사유 있는 중복", Badge.Muted)
                if (o.isModified) MSBadge("(일시적으로 변경됨)", Badge.Neutral)
            }
            // 2. 사용 이름
            Txt(o.usageName, MSType.bodyStrong.copy(fontWeight = FontWeight.Bold), tile.textColor)
            // 3. 사람·인원
            Txt(listOfNotNull(who(o), o.headcount?.let { "${it}명" }).joinToString(" · "), MSType.caption, tile.textColor)
        }
    }
}

/**
 * [from]~[to]에 [room]에서 다른 강의실이나 다른 시간으로 옮겨 간 일정의 원래 자리.
 * 일시 변경된 발생분 가운데 원래 일정의 강의실이 [room]이고, 지금 강의실이나 시간이 원래와 다른 것을 고른다.
 */
internal fun movedAway(api: OccupyApi, room: ClassroomDTO, rooms: List<ClassroomDTO>, from: LocalDate, to: LocalDate): List<MovedSlot> {
    val usages = mutableMapOf<RoomUsageId, RoomUsageDTO?>()
    return api.effectiveOccupanciesBetween(from, to).filter { it.isModified }.mapNotNull { o ->
        val rule = usages.getOrPut(o.usageId) { api.findUsage(o.usageId) }?.roomOccupancies?.firstOrNull { it.id == o.occupancyId } ?: return@mapNotNull null
        if (rule.classroomId != room.id) return@mapNotNull null
        val elsewhere = o.classroomId != room.id
        if (!elsewhere && o.startTime == rule.startTime && o.endTime == rule.endTime) return@mapNotNull null
        val where = if (elsewhere) rooms.firstOrNull { it.id == o.classroomId }?.name.orEmpty() + " · " else ""
        MovedSlot(o.copy(classroomId = room.id, startTime = rule.startTime, endTime = rule.endTime), where + timeRange(o.startTime, o.endTime))
    }
}
