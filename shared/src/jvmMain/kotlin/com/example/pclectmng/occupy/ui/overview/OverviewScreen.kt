package com.example.pclectmng.occupy.ui.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import com.example.pclectmng.occupy.ui.TimetableNav
import com.example.pclectmng.occupy.ui.common.NowPill
import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.common.rememberNow
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.CrBadge
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrInput
import com.example.pclectmng.occupy.ui.common.CrSegmented
import com.example.pclectmng.occupy.ui.common.CrSelect
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.TimeInput
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dayName
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.mondayOfWeek
import com.example.pclectmng.occupy.ui.common.of
import com.example.pclectmng.occupy.ui.common.parseTime
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.week.Legend
import com.example.pclectmng.occupy.ui.week.hourRange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** 전체 현황 — 강의실 × 시간. 빈 강의실 찾기. */
@Composable
fun OverviewScreen(s: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val day = s.day
    val monday = day.mondayOfWeek()
    val data = remember(s.revision, day) {
        Triple(s.db.effectiveOccupanciesBetween(day, day), s.db.programs(), s.db.classroomPrograms())
    }
    val (occurrences, programs, installed) = data
    var campus by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var people by remember { mutableStateOf("") }
    var programIndex by remember { mutableStateOf(-1) }

    val f = parseTime(from)
    val t = parseTime(to)
    val searching = f != null && t != null && f < t
    val minPeople = people.toIntOrNull() ?: 0
    val program = programs.getOrNull(programIndex)
    val shown = rooms.filter { campus == 0 || it.campus == Campus.entries[campus - 1] }
    val byRoom = occurrences.groupBy { it.classroomId }

    fun why(room: ClassroomDTO): String? {
        if (!searching) return null
        return when {
            byRoom[room.id].orEmpty().any { it.startTime < t && f < it.endTime } -> "그 시간에 사용 중"
            room.capacity < minPeople -> "정원 ${room.capacity}석"
            program != null && installed.none { it.classroomId == room.id && it.programId == program.id } -> "${program.name} 없음"
            else -> null
        }
    }
    val free = if (searching) shown.filter { why(it) == null } else emptyList()
    val hours = hourRange(occurrences).let { minOf(it.first, 8)..maxOf(it.last, 22) }
    val span = (hours.last - hours.first).toFloat()
    // 오늘을 보고 있고 지금이 시간 축 안이면 빨간 세로 선이 모든 강의실 행을 가로지르고, 시간 머리 줄에 알약
    val now = rememberNow()
    val nowAt = (now.toSecondOfDay() / 3600f).takeIf { day == today() && it >= hours.first && it <= hours.last }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("전체 현황", CrType.title1)
            TimetableNav(s)
            val week = (0..5).map { monday.plus(it, DateTimeUnit.DAY) }
            CrSegmented(week.map { "${it.day} ${dayName(it.dayOfWeek)}" }, week.indexOf(day), { s.day = week[it] })
            CrSegmented(listOf("전체", "1캠퍼스", "2캠퍼스"), campus, { campus = it })
            Spacer(Modifier.weight(1f))
            Legend()
        }
        CrDivider(color = c.line)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Txt("빈 강의실 찾기", CrType.tableStrong)
            TimeInput(from, { from = it })
            Txt("–", CrType.table, c.textSecondary)
            TimeInput(to, { to = it }, invalid = f != null && t != null && f >= t)
            Txt("인원", CrType.table, c.textSecondary, Modifier.padding(start = 8.dp))
            CrInput(people, { people = it.filter(Char::isDigit) }, Modifier.width(64.dp), placeholder = "0", center = true)
            Txt("명 이상", CrType.table, c.textSecondary)
            Txt("프로그램", CrType.table, c.textSecondary, Modifier.padding(start = 8.dp))
            CrSelect(program?.name ?: "상관없음", listOf("상관없음") + programs.map { it.name }, { programIndex = it - 1 }, Modifier.width(180.dp))
            CrButton("조건 지우기", { from = ""; to = ""; people = ""; programIndex = -1 }, kind = Btn.Plain, size = BtnSize.Sm)
            Spacer(Modifier.weight(1f))
            if (searching) {
                Txt(
                    if (free.isEmpty()) "조건에 맞는 강의실이 없어요" else "${free.size}곳이 비어 있어요 · ${free.joinToString(", ") { it.name }}",
                    CrType.tableStrong,
                    maxLines = 1,
                )
            }
        }
        CrDivider(color = c.line)

        // 머리: 강의실 | 시간 축 | 사용 시간
        Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("강의실", CrType.caption, c.textSecondary, Modifier.width(220.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                if (searching) RangeBand(f, t, hours.first, span, maxWidth)
                for (h in hours.first until hours.last) {
                    if (nowAt != null && h - nowAt in -0.75f..0.5f) continue
                    Txt("%02d".format(h), CrType.caption.tnum(), c.textSecondary, Modifier.offset(x = maxWidth * ((h - hours.first) / span) + 2.dp, y = 8.dp))
                }
                if (nowAt != null) {
                    val x = maxWidth * ((nowAt - hours.first) / span)
                    Box(Modifier.offset(x = x - 1.dp, y = 25.dp).width(2.dp).height(7.dp).background(c.gridNow))
                    Box(Modifier.offset(x = x - 4.dp, y = 25.dp).size(8.dp).background(c.gridNow, CircleShape))
                    NowPill(now, Modifier.offset(x = x - 22.dp, y = 7.dp))
                }
            }
            Txt("사용 시간", CrType.caption, c.textSecondary, Modifier.width(90.dp).padding(start = 12.dp))
        }
        CrDivider(color = c.line)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Campus.entries.forEach { cp ->
                val inCampus = shown.filter { it.campus == cp }
                if (inCampus.isEmpty()) return@forEach
                Row(Modifier.fillMaxWidth().background(c.surfaceWindow).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("${cp.label} · ${inCampus.size}", CrType.caption, c.textSecondary, Modifier.width(220.dp).padding(vertical = 6.dp))
                    BoxWithConstraints(Modifier.weight(1f).height(28.dp)) { if (nowAt != null) NowLine(nowAt, hours.first, span, maxWidth) }
                    Spacer(Modifier.width(90.dp))
                }
                inCampus.forEach { room ->
                    val list = byRoom[room.id].orEmpty()
                    val reason = why(room)
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).drawBehind {
                            drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                        }.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.width(220.dp).padding(end = 12.dp).interactive({ s.day = day; s.go(View.Week, room.id) }).padding(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Txt(room.name, CrType.tableStrong, maxLines = 1)
                                Txt("${room.capacity}석", CrType.caption, c.textSecondary)
                            }
                            when {
                                !searching -> Unit
                                reason == null -> CrBadge("조건 맞음", Badge.Info, Lucide.check)
                                else -> Txt(reason, CrType.caption, c.warningText)
                            }
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                            if (searching) RangeBand(f, t, hours.first, span, maxWidth)
                            for (h in hours.first..hours.last) {
                                Box(Modifier.offset(x = maxWidth * ((h - hours.first) / span)).width(1.dp).fillMaxHeight().background(c.lineSubtle))
                            }
                            list.forEach { o ->
                                val x = maxWidth * ((o.startTime.toSecondOfDay() / 3600f - hours.first) / span)
                                val w = maxWidth * ((o.endTime.toSecondOfDay() - o.startTime.toSecondOfDay()) / 3600f / span)
                                val kind = kindOf(o.usageType, o.isPending)
                                val k = c.of(kind)
                                val selected = s.peek?.occupancyId == o.occupancyId && s.peek?.date == o.date
                                Box(
                                    Modifier.offset(x = x + 1.dp, y = 10.dp).size(w - 2.dp, 32.dp)
                                        .kindTile(k, selected, { s.peek = PeekTarget(o.usageId, o.occupancyId, o.date) })
                                        .padding(start = tilePaddingStart(8.dp, 6.dp), end = 6.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) { Txt(kind.prefix + o.usageName, CrType.blockTitle, tileText(k, selected), maxLines = 1) }
                            }
                            if (nowAt != null) NowLine(nowAt, hours.first, span, maxWidth)
                        }
                        val minutes = list.sumOf { (it.endTime.toSecondOfDay() - it.startTime.toSecondOfDay()) / 60 }
                        Txt(
                            if (minutes == 0) "없음" else "${minutes / 60}시간" + if (minutes % 60 > 0) " ${minutes % 60}분" else "",
                            CrType.table.tnum(),
                            if (minutes == 0) c.textSecondary else c.text,
                            Modifier.width(90.dp).padding(start = 12.dp),
                            align = androidx.compose.ui.text.style.TextAlign.End,
                        )
                    }
                }
            }
            Txt(
                "블록을 누르면 상세가, 강의실 이름을 누르면 그 강의실의 주간 시간표가 열려요.",
                CrType.caption,
                c.textSecondary,
                Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun RangeBand(from: LocalTime, to: LocalTime, firstHour: Int, span: Float, width: androidx.compose.ui.unit.Dp) {
    val c = LocalPalette.current
    val x = width * ((from.toSecondOfDay() / 3600f - firstHour) / span)
    val w = width * ((to.toSecondOfDay() - from.toSecondOfDay()) / 3600f / span)
    Box(Modifier.offset(x = x).width(w).fillMaxHeight().background(c.surfaceSelectedMuted))
}

/** 전체 현황의 현재 시각 세로 선 (cr-now--v). 행마다 같은 x 에 그려서 모든 강의실 행을 가로지른다. */
@Composable
private fun NowLine(at: Float, firstHour: Int, span: Float, width: androidx.compose.ui.unit.Dp) {
    val c = LocalPalette.current
    Box(Modifier.offset(x = width * ((at - firstHour) / span) - 1.dp).width(2.dp).fillMaxHeight().background(c.gridNow))
}
