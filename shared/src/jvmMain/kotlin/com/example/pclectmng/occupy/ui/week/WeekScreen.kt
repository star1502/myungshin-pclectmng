package com.example.pclectmng.occupy.ui.week

import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import com.example.pclectmng.occupy.ui.Sheet
import kotlinx.datetime.LocalTime
import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.format.short

import com.example.pclectmng.occupy.ui.common.of

import com.example.pclectmng.occupy.ui.common.mondayOfWeek

import com.example.pclectmng.occupy.format.label

import com.example.pclectmng.occupy.ui.common.interactive

import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.markOf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import com.example.pclectmng.occupy.ui.TimetableNav
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.monthTitle
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSTag
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.common.timeRange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape

/** 강의실 주간 시간표(창이 좁으면 하루 보기) */
@Composable
fun WeekScreen(appState: AppState, rooms: List<ClassroomDTO>, compact: Boolean) {
    val c = LocalPalette.current
    val room = rooms.firstOrNull { it.id == appState.roomId }
    if (room == null) {
        MSEmpty(
            "강의실이 없어요",
            "설정의 ‘강의실’에서 강의실을 먼저 추가해 주세요.",
            Modifier.fillMaxSize(),
            icon = Lucide.building,
            actionLabel = "강의실 추가하러 가기",
            onAction = { appState.go(com.example.pclectmng.occupy.ui.View.Rooms) },
        )
        return
    }
    val monday = appState.day.mondayOfWeek()
    val data = appState.screenData(room.id, monday) {
        WeekData(
            occurrences = effectiveOccupancies(room.id, monday, monday.plus(6, DateTimeUnit.DAY)),
            suppressed = suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet(),
            semesters = semesters(),
            programCount = room.programs.size,
            moved = movedAway(this, room, rooms, monday, monday.plus(6, DateTimeUnit.DAY)),
        )
    } ?: return
    val term = data.semesters.firstOrNull { it.id == appState.semesterId }.takeIf { appState.termView }
    val month = if (appState.monthView && !appState.termView) {
        appState.screenData(room.id, appState.day.year, appState.day.month) { loadMonth(this, room, appState.day) } ?: return
    } else null
    var hidden by remember { mutableStateOf(setOf<Kind>()) }
    val hasSunday = data.occurrences.any { it.date.dayOfWeek == DayOfWeek.SUNDAY && kindOf(it.usageType, it.isPending) !in hidden }
    val days = (0 until if (hasSunday) 7 else 6).map { monday.plus(it, DateTimeUnit.DAY) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        // 머리: 제목 · 날짜 이동 · 보고 있는 범위 · 주|월 · 범례
        // 창이 좁거나 사이드 피크가 열려 자리가 모자라면 주|월·범례가 다음 줄로 내려간다(cr-toolbar의 flex-wrap).
        FlowRow(
            Modifier.fillMaxWidth().padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.xs, bottom = MSSpace.lg),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(MSSpace.md),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Txt(room.name, MSType.title1, maxLines = 1)
                Txt("${room.seatsLabel} · 프로그램 ${data.programCount}개", MSType.caption, c.textSecondary, maxLines = 1)
            }
            Spacer(Modifier.width(MSSpace.xs))
            if (appState.termView) MSSegmented(TermPart.entries.map { it.label }, appState.termPart.ordinal, { appState.termPart = TermPart.entries[it]; appState.peekWhat = null })
            else TimetableNav(appState)
            when {
                term != null -> Column {
                    val range = appState.termPart.of(term)
                    Txt(period(range.start, range.endInclusive), MSType.title3.tnum(), maxLines = 1)
                    Txt(termSubtitle(term, appState.termPart), MSType.caption, c.textSecondary, maxLines = 1)
                }
                appState.termView -> Unit
                month != null -> Column {
                    Txt(monthTitle(month.first), MSType.title3.tnum(), maxLines = 1)
                    Txt("대여 ${month.countInMonth}회 · 정규수업 제외", MSType.caption, c.textSecondary, maxLines = 1)
                }
                !compact -> Column {
                    Txt("${days.first().short()} – ${days.last().day}일", MSType.title3.tnum(), maxLines = 1)
                    Txt(days.first().year.toString() + "년", MSType.caption, c.textSecondary, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.CenterVertically) {
                MSSegmented(listOf("주", "월", "학기"), if (appState.termView) 2 else if (appState.monthView) 1 else 0, {
                    appState.monthView = it == 1
                    appState.termView = it == 2
                    appState.peekWhat = null
                })
                if (!compact) {
                    if (month != null) {
                        MonthLegend()
                        MSCheckbox(appState.monthEndTime, { appState.monthEndTime = !appState.monthEndTime }, "종료 시간 표시")
                    } else {
                        Legend(hidden) { k -> hidden = if (k in hidden) hidden - k else hidden + k }
                        if (term == null && data.moved.isNotEmpty()) MSCheckbox(appState.hideMoved, { appState.hideMoved = !appState.hideMoved }, "이동한 수업 숨기기")
                    }
                }
            }
        }
        MSDivider(color = c.line)
        when {
            term != null -> TermView(appState, room, term, appState.termPart, hidden, Modifier.weight(1f))
            appState.termView -> MSEmpty("학기를 먼저 골라 주세요", "사이드바 위의 학기 선택에서 학기를 고르면 그 학기의 사용이 모두 보여요.", Modifier.fillMaxSize())
            month != null -> MonthGrid(appState, month, Modifier.weight(1f))
            compact -> DayList(appState, days, data, hidden)
            else -> WeekGrid(
                days = days,
                occurrences = data.occurrences,
                hidden = hidden,
                suppressed = data.suppressed,
                moved = if (appState.hideMoved) emptyList() else data.moved,
                selected = appState.peekWhat,
                onSelect = { appState.peekWhat = PeekTarget(it.usageId, it.occupancyId, it.date) },
                onDoubleSelect = { appState.sheet = Sheet.Edit(PeekTarget(it.usageId, it.occupancyId, it.date)) },
                // 상세가 열려 있으면 빈 칸을 눌러 닫고, 닫혀 있으면 그 날짜와 시간(한 시간)으로 사용 등록을 연다.
                onEmpty = { date, start ->
                    if (appState.peekWhat != null) appState.peekWhat = null
                    else appState.sheet = Sheet.NewBookingAt(date, start, LocalTime.fromSecondOfDay(minOf(start.toSecondOfDay() + 3600, 24 * 3600 - 60)), roomId = room.id)
                },
                onDragRange = { date, start, end ->
                    appState.peekWhat = null
                    appState.sheet = Sheet.NewBookingAt(date, start, end, roomId = room.id)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private class WeekData(
    val occurrences: List<EffectiveOccupancyDTO>,
    val suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    val semesters: List<com.example.pclectmng.occupy.DTO.SemesterDTO>,
    val programCount: Int,
    val moved: List<MovedSlot>,
)

// ---------------------------------------------------------------------------
//  하루 보기(창 폭 720~959): 요일 탭 + 시간순 목록
// ---------------------------------------------------------------------------

@Composable
private fun DayList(appState: AppState, days: List<LocalDate>, data: WeekData, hidden: Set<Kind>) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    val day = appState.day
    val items = layoutDay(data.occurrences.filter { it.date == day }, data.suppressed, hidden).sortedBy { it.o.startTime }
    Column(Modifier.fillMaxSize().fadingVerticalScroll().padding(horizontal = MSSpace.xl, vertical = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        Row(
            Modifier.fillMaxWidth().background(c.surfaceWindow, MSShape.md).border(MSStroke.thin, c.line, MSShape.md).padding(MSSpace.xxs),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs),
        ) {
            days.forEach { d ->
                val on = d == day
                val isRed = d in holidays || d.dayOfWeek == DayOfWeek.SUNDAY
                Column(
                    Modifier.weight(1f).interactive({ appState.day = d }, MSShape.sm, if (on) c.surface else Color.Transparent)
                        .border(MSStroke.thin, if (on) c.lineStrong else Color.Transparent, MSShape.sm).padding(vertical = MSSpace.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Txt("${d.day}", MSType.bodyStrong.tnum(), if (isRed) c.danger else if (on) c.text else c.textSecondary)
                    Txt(dayName(d.dayOfWeek), MSType.caption, if (isRed) c.danger else c.textSecondary)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("${day.label()} · ${items.size}건", MSType.title3)
            holidays[day]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
            Spacer(Modifier.weight(1f))
            Txt("창을 넓히면 화면이 주간 시간표로 바뀌어요", MSType.caption, c.textSecondary)
        }
        if (items.isEmpty()) MSEmpty(
            "이 날에는 사용이 없어요",
            "다른 날짜를 고르거나 ‘사용 등록’으로 새 사용을 넣어 주세요.",
            Modifier.fillMaxWidth(),
            icon = Lucide.calendarDays,
            actionLabel = "사용 등록",
            onAction = { appState.sheet = Sheet.NewBooking },
        )
        items.forEach { p ->
            val o = p.o
            val kind = kindOf(o.usageType, o.isPending)
            val k = c.of(kind)
            val mark = appState.peekWhat.markOf(o)
            val fg = tileText(k, mark)
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                Txt(timeRange(o.startTime, o.endTime), MSType.bodyStrong.tnum(), modifier = Modifier.width(110.dp).padding(top = MSSpace.md))
                Column(
                    Modifier.weight(1f)
                        .drawWithContent {
                            drawContent()
                            if (p.conflict) drawRoundRect(c.conflictLine, Offset(-2.dp.toPx(), -2.dp.toPx()), Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(6.dp.toPx()), style = Stroke(2.dp.toPx()))
                        }
                        .kindTile(k, mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) })
                        .padding(start = tilePaddingStart(13.dp, MSSpace.ml), end = MSSpace.ml, top = MSSpace.md, bottom = MSSpace.md),
                    verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                        MSTag(kind)
                        if (p.conflict) MSBadge("중복", Badge.Warning, Lucide.triangleAlert)
                        if (p.suppressed) MSBadge("무시한 중복", Badge.Muted)
                        if (o.isModified) MSBadge("(일시적으로 변경됨)", Badge.Neutral)
                    }
                    Txt(o.usageName, MSType.bodyStrong.copy(fontWeight = FontWeight.Bold), fg)
                    Txt(listOfNotNull(who(o), o.headcount?.let { "${it}명" }).joinToString(" · "), MSType.caption, fg)
                }
            }
        }
    }
}

/**
 * [from]~[to]에 [room]에서 다른 강의실이나 다른 시간으로 옮겨 간 일정의 원래 자리.
 * 일시 변경된 발생분 가운데 원래 일정의 강의실이 [room]이고, 지금 강의실이나 시간이 원래와 다른 것을 고른다.
 */
internal fun movedAway(api: com.example.pclectmng.occupy.api.OccupyApi, room: ClassroomDTO, rooms: List<ClassroomDTO>, from: LocalDate, to: LocalDate): List<MovedSlot> {
    val usages = mutableMapOf<com.example.pclectmng.occupy.model.RoomUsageId, com.example.pclectmng.occupy.DTO.RoomUsageDTO?>()
    return api.effectiveOccupanciesBetween(from, to).filter { it.isModified }.mapNotNull { o ->
        val rule = usages.getOrPut(o.usageId) { api.findUsage(o.usageId) }?.roomOccupancies?.firstOrNull { it.id == o.occupancyId } ?: return@mapNotNull null
        if (rule.classroomId != room.id) return@mapNotNull null
        val elsewhere = o.classroomId != room.id
        if (!elsewhere && o.startTime == rule.startTime && o.endTime == rule.endTime) return@mapNotNull null
        val where = if (elsewhere) rooms.firstOrNull { it.id == o.classroomId }?.name.orEmpty() + " · " else ""
        MovedSlot(o.copy(classroomId = room.id, startTime = rule.startTime, endTime = rule.endTime), where + timeRange(o.startTime, o.endTime))
    }
}
