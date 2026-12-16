package com.example.pclectmng.occupy.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import com.example.pclectmng.occupy.ui.TimetableNav
import com.example.pclectmng.occupy.ui.common.CrSegmented
import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.common.monthTitle
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.CrBadge
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrEmpty
import com.example.pclectmng.occupy.ui.common.CrTag
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.Kind
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dayName
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.label
import com.example.pclectmng.occupy.ui.common.mondayOfWeek
import com.example.pclectmng.occupy.ui.common.of
import com.example.pclectmng.occupy.ui.common.short
import com.example.pclectmng.occupy.ui.common.termLabel
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** 강의실 주간 시간표 (창이 좁으면 하루 보기) */
@Composable
fun WeekScreen(s: AppState, rooms: List<ClassroomDTO>, compact: Boolean) {
    val c = LocalPalette.current
    val room = rooms.firstOrNull { it.id == s.roomId }
    if (room == null) {
        CrEmpty("강의실이 없어요", "설정의 ‘강의실’에서 강의실을 먼저 추가해 주세요.", Modifier.fillMaxSize())
        return
    }
    val monday = s.day.mondayOfWeek()
    val data = remember(s.revision, room.id, monday) {
        WeekData(
            occurrences = s.db.effectiveOccupancies(room.id, monday, monday.plus(6, DateTimeUnit.DAY)),
            ignored = s.db.overlapIgnores().map { it.occupancyId1 to it.occupancyId2 }.toSet(),
            semesters = s.db.semesters(),
            programCount = room.programs.size,
        )
    }
    val month = if (s.monthView) remember(s.revision, room.id, s.day.year, s.day.month) { loadMonth(s, room, s.day) } else null
    var hidden by remember { mutableStateOf(setOf<Kind>()) }
    val visible = data.occurrences.filter { kindOf(it.usageType, it.isPending) !in hidden }
    val hasSunday = visible.any { it.date.dayOfWeek == DayOfWeek.SUNDAY }
    val days = (0 until if (hasSunday) 7 else 6).map { monday.plus(it, DateTimeUnit.DAY) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        // 머리: 제목 · 날짜 이동 · 보고 있는 범위 · 주|월 · 범례
        // 창이 좁거나 사이드 피크가 열려 자리가 모자라면 주|월·범례가 다음 줄로 내려간다 (cr-toolbar 의 flex-wrap)
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Txt(room.name, CrType.title1, maxLines = 1)
                Txt("${room.capacity}석 · 프로그램 ${data.programCount}개", CrType.caption, c.textSecondary, maxLines = 1)
            }
            Spacer(Modifier.width(4.dp))
            TimetableNav(s)
            when {
                month != null -> Column {
                    Txt(monthTitle(month.first), CrType.title3.tnum(), maxLines = 1)
                    Txt("대여 ${month.countInMonth}회 · 정규수업 제외", CrType.caption, c.textSecondary, maxLines = 1)
                }
                !compact -> Column {
                    Txt("${days.first().short()} – ${days.last().day}일", CrType.title3.tnum(), maxLines = 1)
                    Txt(termLabel(data.semesters, days), CrType.caption, c.textSecondary, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CrSegmented(listOf("주", "월"), if (s.monthView) 1 else 0, { s.monthView = it == 1; s.peek = null })
                if (!compact) {
                    if (month != null) MonthLegend() else Legend(hidden) { k -> hidden = if (k in hidden) hidden - k else hidden + k }
                }
            }
        }
        CrDivider(color = c.line)
        when {
            month != null -> MonthGrid(s, month, Modifier.weight(1f))
            compact -> DayList(s, days, visible, data.ignored)
            else -> WeekGrid(
                days = days,
                occurrences = visible,
                ignored = data.ignored,
                selected = s.peek,
                onSelect = { s.peek = PeekTarget(it.usageId, it.occupancyId, it.date) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private class WeekData(
    val occurrences: List<EffectiveOccupancyDTO>,
    val ignored: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    val semesters: List<com.example.pclectmng.occupy.DTO.SemesterDTO>,
    val programCount: Int,
)

// ---------------------------------------------------------------------------
//  하루 보기 (창 폭 720–959): 요일 탭 + 시간순 목록
// ---------------------------------------------------------------------------

@Composable
private fun DayList(s: AppState, days: List<LocalDate>, occurrences: List<EffectiveOccupancyDTO>, ignored: Set<Pair<RoomOccupancyId, RoomOccupancyId>>) {
    val c = LocalPalette.current
    val day = s.day
    val items = layoutDay(occurrences.filter { it.date == day }, ignored).sortedBy { it.o.startTime }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().background(c.surfaceWindow, RoundedCornerShape(6.dp)).border(1.dp, c.line, RoundedCornerShape(6.dp)).padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            days.forEach { d ->
                val on = d == day
                Column(
                    Modifier.weight(1f).interactive({ s.day = d }, RoundedCornerShape(4.dp), if (on) c.surface else Color.Transparent)
                        .border(1.dp, if (on) c.lineStrong else Color.Transparent, RoundedCornerShape(4.dp)).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Txt("${d.day}", CrType.bodyStrong.tnum(), if (on) c.text else c.textSecondary)
                    Txt(dayName(d.dayOfWeek), CrType.caption, c.textSecondary)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("${day.label()} · ${items.size}건", CrType.title3, modifier = Modifier.weight(1f))
            Txt("창을 넓히면 화면이 주간 시간표로 바뀌어요", CrType.caption, c.textSecondary)
        }
        if (items.isEmpty()) CrEmpty("이 날에는 사용이 없어요", "다른 날짜를 고르거나 ‘사용 등록’으로 새 사용을 넣어 주세요.", Modifier.fillMaxWidth())
        items.forEach { p ->
            val o = p.o
            val kind = kindOf(o.usageType, o.isPending)
            val k = c.of(kind)
            val selected = s.peek?.occupancyId == o.occupancyId && s.peek?.date == o.date
            val fg = tileText(k, selected)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Txt(timeRange(o.startTime, o.endTime), CrType.bodyStrong.tnum(), modifier = Modifier.width(110.dp).padding(top = 8.dp))
                Column(
                    Modifier.weight(1f)
                        .drawWithContent {
                            drawContent()
                            if (p.conflict) drawRoundRect(c.conflictLine, Offset(-2.dp.toPx(), -2.dp.toPx()), Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(6.dp.toPx()), style = Stroke(2.dp.toPx()))
                        }
                        .kindTile(k, selected, { s.peek = PeekTarget(o.usageId, o.occupancyId, o.date) })
                        .padding(start = tilePaddingStart(13.dp, 10.dp), end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CrTag(kind)
                        if (p.conflict) CrBadge("중복", Badge.Warning, Lucide.triangleAlert)
                        if (p.ignored) CrBadge("무시한 중복", Badge.Muted)
                        if (o.isModified) CrBadge("변경", Badge.Neutral)
                    }
                    Txt(o.usageName, CrType.bodyStrong.copy(fontWeight = FontWeight.Bold), fg)
                    Txt("${who(o)} · ${o.headcount}명", CrType.caption, fg)
                }
            }
        }
    }
}
