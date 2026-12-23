package com.example.pclectmng.occupy.ui.overview

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import com.example.pclectmng.occupy.ui.week.*
import kotlinx.datetime.*

/** 왼쪽 강의실 이름 열의 너비 */
private val RoomColumn = 220.dp

/** 전체 현황: 강의실 × 시간. 빈 강의실 찾기는 따로 있다(ui.find). */
@Composable
fun OverviewScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    val day = appState.day
    val monday = day.mondayOfWeek()
    val occurrences = appState.screenData(day) { effectiveOccupanciesBetween(day, day) } ?: return
    var campus by remember { mutableStateOf(0) }
    val shown = rooms.filter { campus == 0 || it.campus == Campus.entries[campus - 1] }
    val byRoom = occurrences.groupBy { it.classroomId }
    // 오늘을 보고 있고 지금이 시간 축 안이면 빨간 세로 선이 모든 강의실 행을 가로지르고, 시간 머리 줄에 알약
    val now = rememberNow()
    val todayHour = now.hour.takeIf { day == today() }
    val hours = hourRange(occurrences).let { minOf(it.first, 8, todayHour ?: 8)..maxOf(it.last, 22, (todayHour ?: 21) + 1) }
    val nowAt = (now.toSecondOfDay() / 3600f).takeIf { day == today() && it >= hours.first && it <= hours.last }

    /** 머리: 제목, 날짜 이동, 그 주의 날짜, 캠퍼스, 범례 */
    @Composable
    fun firstRow() {
        ScreenHeader(
            "전체 현황",
            controls = {
                TimetableNav(appState)
                holidays[day]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
                // 그 주의 날짜. 선택된 학기 밖의 날은 뺀다.
                val limit = LocalDayLimit.current
                val week = (0..6).map { monday.plus(it, DateTimeUnit.DAY) }.filter { limit == null || it in limit }
                MSSegmented(week.map { "${it.day} ${dayName(it.dayOfWeek)}" }, week.indexOf(day), { appState.moveTo(week[it]) })
                MSSegmented(listOf("전체", "1캠퍼스", "2캠퍼스"), campus, { campus = it })
            },
            trailing = {
                Legend()
                ScreenActions(appState)
            },
        )
    }

    /** 표 머리: 강의실 | 시간 축(오늘이면 지금 시각 알약) | 사용 시간 */
    @Composable
    fun secondRow() {
        Row(Modifier.fillMaxWidth().height(TableHeadHeight).padding(horizontal = MSSpace.xxxl), verticalAlignment = Alignment.CenterVertically) {
            Txt("강의실", MSType.caption, c.textSecondary, Modifier.width(RoomColumn))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val axis = HorizontalAxis(hours.first.toFloat(), hours.last.toFloat(), maxWidth)
                for (h in hours.first until hours.last) {
                    if (nowAt != null && h - nowAt in -0.75f..0.5f) continue
                    Txt("%02d".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = axis.x(h.toFloat()) + 2.dp, y = 8.dp))
                }
                if (nowAt != null) {
                    val x = axis.x(nowAt)
                    Box(Modifier.offset(x = x - 1.dp, y = 25.dp).width(2.dp).height(7.dp).background(c.gridNow))
                    Box(Modifier.offset(x = x - 4.dp, y = 25.dp).size(8.dp).background(c.gridNow, CircleShape))
                    NowPill(now, Modifier.offset(x = x - 22.dp, y = 7.dp))
                }
            }
            Txt("사용 시간", MSType.caption, c.textSecondary, Modifier.width(90.dp).padding(start = MSSpace.lg))
        }
    }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        firstRow()
        secondRow()
        MSDivider(color = c.line)
        Column(Modifier.weight(1f).tourTarget(appState, "overview").fadingVerticalScroll()) {
            Campus.entries.forEach { cp ->
                val inCampus = shown.filter { it.campus == cp }
                if (inCampus.isEmpty()) return@forEach
                Row(Modifier.fillMaxWidth().background(c.surfaceWindow).padding(horizontal = MSSpace.xxxl), verticalAlignment = Alignment.CenterVertically) {
                    GroupBand("${cp.label} · ${inCampus.size}", Modifier.width(RoomColumn), horizontalPadding = 0.dp, style = MSType.caption)
                    BoxWithConstraints(Modifier.weight(1f).height(28.dp)) {
                        if (nowAt != null) NowLine(nowAt, HorizontalAxis(hours.first.toFloat(), hours.last.toFloat(), maxWidth))
                    }
                    Spacer(Modifier.width(90.dp))
                }
                inCampus.forEach { room ->
                    RoomTimelineRow(appState, room, day, byRoom[room.id].orEmpty(), hours, nowAt)
                }
            }
            Txt("블록을 누르면 상세가, 강의실 이름을 누르면 그 강의실의 주간 시간표가 열립니다. 시간이 겹친 사용은 줄을 나누어 그립니다.", MSType.caption, c.textSecondary, Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg))
        }
    }
}

/** 블록 한 줄의 높이와 줄 사이 간격. 겹친 블록은 줄을 나누어 그리므로 행이 그만큼 높아진다. */
private val LaneHeight = 32.dp
private val LaneGap = 4.dp

/**
 * 같은 강의실에서 시간이 겹치는 사용을 줄(lane)로 나눈다. 시작이 이른 것부터, 이미 끝난 줄이 있으면 그 줄에, 없으면 새 줄에 둔다.
 * 겹치지 않으면 모두 첫 줄이다.
 */
private fun lanesOf(list: List<EffectiveOccupancyDTO>): Map<EffectiveOccupancyDTO, Int> {
    val ends = mutableListOf<kotlinx.datetime.LocalTime>()
    return list.sortedWith(compareBy({ it.startTime }, { it.endTime })).associateWith { o ->
        val free = ends.indexOfFirst { it <= o.startTime }
        if (free >= 0) {
            ends[free] = o.endTime
            free
        } else {
            ends += o.endTime
            ends.lastIndex
        }
    }
}

/** 겹친 시간을 한 번만 센 사용 시간(분) */
private fun usedMinutes(list: List<EffectiveOccupancyDTO>): Int {
    var total = 0
    var start = -1
    var end = -1
    list.map { it.startTime.toSecondOfDay() / 60 to it.endTime.toSecondOfDay() / 60 }.sortedBy { it.first }.forEach { (s, e) ->
        if (s > end) {
            if (end > start) total += end - start
            start = s
            end = e
        } else if (e > end) end = e
    }
    if (end > start) total += end - start
    return total
}

@Composable
private fun RoomTimelineRow(appState: AppState, room: ClassroomDTO, day: LocalDate, list: List<EffectiveOccupancyDTO>, hours: IntRange, nowAt: Float?) {
    val c = LocalPalette.current
    val lanes = lanesOf(list)
    val laneCount = (lanes.values.maxOrNull() ?: 0) + 1
    Row(
        Modifier.fillMaxWidth().height(52.dp + (LaneHeight + LaneGap) * (laneCount - 1)).drawBehind { drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = MSSpace.xxxl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.width(RoomColumn).padding(end = MSSpace.lg).interactive({
                appState.day = day
                appState.go(View.Week, room.id)
            }).padding(MSSpace.xs),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                Txt(room.name, MSType.tableStrong, maxLines = 1)
                Txt(room.seatsLabel, MSType.caption, c.textSecondary)
            }
        }
        HorizontalTimeAxis(hours, Modifier.weight(1f).fillMaxHeight(), showLabels = false, includeEndLine = true) { axis ->
            list.forEach { o ->
                val x = axis.x(o.startTime)
                val w = axis.widthOf(o.startTime, o.endTime)
                val tile = resolveTileStyle(o, appState.peekWhat)
                Box(
                    // 1분짜리처럼 아주 짧은 사용도 색 띠로는 보이게 최소 폭을 둔다. 겹친 사용은 아래 줄에 같은 높이로 그린다.
                    Modifier.offset(x = minOf(x + 1.dp, axis.width - 6.dp), y = 10.dp + (LaneHeight + LaneGap) * lanes.getValue(o)).size(maxOf(w - 2.dp, 6.dp), LaneHeight)
                        .kindTile(tile.colors, tile.mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) }, onDoubleClick = { appState.sheet = Sheet.Edit(PeekTarget(o.usageId, o.occupancyId, o.date)) })
                        .padding(start = tilePaddingStart(MSSpace.md, MSSpace.sm), end = MSSpace.sm),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt((if (o.isModified) "(일시적으로 변경됨) " else "") + tile.kind.prefix + o.usageName, MSType.blockTitle, tile.textColor, maxLines = 1) }
            }
            if (nowAt != null) NowLine(nowAt, axis)
        }
        val minutes = usedMinutes(list)
        Txt(
            if (minutes == 0) "없음" else "${minutes / 60}시간" + if (minutes % 60 > 0) " ${minutes % 60}분" else "",
            MSType.table.tnum(), if (minutes == 0) c.textSecondary else c.text, Modifier.width(90.dp).padding(start = MSSpace.lg), align = TextAlign.End,
        )
    }
}

/** 전체 현황의 현재 시각 세로 선(cr-now--v). 행마다 같은 x에 그려서 모든 강의실 행을 가로지른다. */
@Composable
private fun NowLine(at: Float, axis: HorizontalAxis) {
    Box(Modifier.offset(x = axis.x(at) - 1.dp).width(2.dp).fillMaxHeight().background(LocalPalette.current.gridNow))
}
