package com.example.pclectmng.occupy.ui.overview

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
        Column(Modifier.weight(1f).fadingVerticalScroll()) {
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
            Txt("블록을 누르면 상세가, 강의실 이름을 누르면 그 강의실의 주간 시간표가 열려요.", MSType.caption, c.textSecondary, Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg))
        }
    }
}

@Composable
private fun RoomTimelineRow(appState: AppState, room: ClassroomDTO, day: LocalDate, list: List<EffectiveOccupancyDTO>, hours: IntRange, nowAt: Float?) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(52.dp).drawBehind { drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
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
                    // 1분짜리처럼 아주 짧은 사용도 색 띠로는 보이게 최소 폭을 둔다
                    Modifier.offset(x = minOf(x + 1.dp, axis.width - 6.dp), y = 10.dp).size(maxOf(w - 2.dp, 6.dp), 32.dp)
                        .kindTile(tile.colors, tile.mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) }, onDoubleClick = { appState.sheet = Sheet.Edit(PeekTarget(o.usageId, o.occupancyId, o.date)) })
                        .padding(start = tilePaddingStart(MSSpace.md, MSSpace.sm), end = MSSpace.sm),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt((if (o.isModified) "(일시적으로 변경됨) " else "") + tile.kind.prefix + o.usageName, MSType.blockTitle, tile.textColor, maxLines = 1) }
            }
            if (nowAt != null) NowLine(nowAt, axis)
        }
        val minutes = list.sumOf { (it.endTime.toSecondOfDay() - it.startTime.toSecondOfDay()) / 60 }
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
