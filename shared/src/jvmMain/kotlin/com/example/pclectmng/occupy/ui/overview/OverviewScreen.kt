package com.example.pclectmng.occupy.ui.overview

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import com.example.pclectmng.occupy.format.short

import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.ui.common.of

import com.example.pclectmng.occupy.ui.common.mondayOfWeek

import com.example.pclectmng.occupy.ui.common.interactive

import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.markOf

import com.example.pclectmng.occupy.api.RoomSearchQuery

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import com.example.pclectmng.occupy.ui.TimetableNav
import com.example.pclectmng.occupy.ui.common.NowPill
import com.example.pclectmng.occupy.ui.common.rememberNow
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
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
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.TimeInput
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.ui.week.Legend
import com.example.pclectmng.occupy.ui.week.hourRange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.LocalDate
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.format.parseDate
import kotlinx.datetime.plus
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.TableHeadHeight

/** 왼쪽 강의실 이름 열의 너비 */
private val RoomColumn = 220.dp

/** 전체 현황: 강의실 × 시간. 빈 강의실 찾기. */
@Composable
fun OverviewScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    val day = appState.day
    val monday = day.mondayOfWeek()
    val (occurrences, programs) = appState.screenData(day) {
        effectiveOccupanciesBetween(day, day) to programs()
    } ?: return
    var campus by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var people by remember { mutableStateOf("") }
    var programIndex by remember { mutableStateOf(-1) }

    var extra by remember { mutableStateOf(emptySet<LocalDate>()) }
    var addDate by remember(day) { mutableStateOf(day.plus(1, DateTimeUnit.DAY).input()) }
    val days = extra + day
    val f = parseTime(from)
    val t = parseTime(to)
    val searching = f != null && t != null && f < t
    val minPeople = people.toIntOrNull() ?: 0
    val program = programs.getOrNull(programIndex)
    val shown = rooms.filter { campus == 0 || it.campus == Campus.entries[campus - 1] }
    val byRoom = occurrences.groupBy { it.classroomId }

    // 조건에 맞는지는 받는 쪽에서 강의실마다 판단하고, 어떤 까닭을 보여 줄지만 화면에서 고른다.
    val fits = appState.screenData(days, campus, f, t, minPeople, program?.id) {
        if (f == null || t == null || !searching) emptyMap()
        else findRooms(RoomSearchQuery(days.sorted(), f, t, minPeople, listOfNotNull(program?.id), Campus.entries.getOrNull(campus - 1)))
            .associateBy { it.room.id }
    } ?: return

    fun why(room: ClassroomDTO): String? {
        val fit = fits[room.id] ?: return null
        return when {
            !fit.isFree -> fit.busy.first().date.short() + " 사용 중"
            fit.tooSmall -> "정원 ${room.seatsLabel}"
            program != null && fit.missingPrograms.isNotEmpty() -> "${program.name} 없음"
            else -> null
        }
    }
    val free = if (searching) shown.filter { why(it) == null } else emptyList()
    // 오늘을 보고 있고 지금이 시간 축 안이면 빨간 세로 선이 모든 강의실 행을 가로지르고, 시간 머리 줄에 알약
    val now = rememberNow()
    val todayHour = now.hour.takeIf { day == today() }
    val hours = hourRange(occurrences).let {
        minOf(it.first, 8, f?.hour ?: 8, todayHour ?: 8)..maxOf(it.last, 22, (t?.hour ?: 21) + 1, (todayHour ?: 21) + 1)
    }
    val span = (hours.last - hours.first).toFloat()
    val nowAt = (now.toSecondOfDay() / 3600f).takeIf { day == today() && it >= hours.first && it <= hours.last }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.xs, bottom = MSSpace.lg),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(MSSpace.md),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("전체 현황", MSType.title1)
            TimetableNav(appState)
            holidays[day]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
            val week = (0..6).map { monday.plus(it, DateTimeUnit.DAY) }
            MSSegmented(week.map { "${it.day} ${dayName(it.dayOfWeek)}" }, week.indexOf(day), { appState.day = week[it] })
            MSSegmented(listOf("전체", "1캠퍼스", "2캠퍼스"), campus, { campus = it })
            Spacer(Modifier.weight(1f))
            Legend()
        }
        MSDivider(color = c.line)
        FlowRow(Modifier.fillMaxWidth().padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.ml),
            itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            Txt("검색 날짜", MSType.tableStrong, modifier = Modifier.width(84.dp))
            MSChip(day.short(), true, { appState.datePicker = true })
            (extra - day).sorted().forEach { date ->
                MSChip(date.short(), true, { appState.day = date; extra = days - date }, onRemove = { extra = extra - date })
            }
            DateField(addDate, { addDate = it })
            val candidate = parseDate(addDate)
            MSButton("날짜 추가", {
                candidate?.let {
                    extra = extra + it
                    addDate = it.plus(1, DateTimeUnit.DAY).input()
                }
            }, size = BtnSize.Sm, enabled = candidate != null && candidate !in days)
            if (days.size > 1) Txt("선택한 ${days.size}일 모두 비어 있는 강의실", MSType.caption, c.textSecondary)
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.ml),
            itemVerticalAlignment = Alignment.CenterVertically,
            verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
        ) {
            Txt("빈 강의실 찾기", MSType.tableStrong, modifier = Modifier.width(84.dp))
            TimeInput(from, { from = it })
            Txt("–", MSType.table, c.textSecondary)
            TimeInput(to, { to = it }, invalid = f != null && t != null && f >= t)
            Txt("인원", MSType.table, c.textSecondary, Modifier.padding(start = MSSpace.md))
            MSInput(people, { people = it.filter(Char::isDigit) }, Modifier.width(64.dp), placeholder = "0", center = true)
            Txt("명 이상", MSType.table, c.textSecondary)
            Txt("프로그램", MSType.table, c.textSecondary, Modifier.padding(start = MSSpace.md))
            MSSelect(program?.name ?: "상관없음", listOf("상관없음") + programs.map { it.name }, { programIndex = it - 1 }, Modifier.width(180.dp))
            MSButton("조건 지우기", { from = ""; to = ""; people = ""; programIndex = -1; extra = emptySet() }, kind = Btn.Plain, size = BtnSize.Sm)
            Spacer(Modifier.weight(1f))
            if (searching) {
                Txt(
                    if (free.isEmpty()) "조건에 맞는 강의실이 없어요" else "${free.size}곳이 비어 있어요 · ${free.joinToString(", ") { it.name }}",
                    MSType.tableStrong,
                    maxLines = 1,
                )
            }
        }
        MSDivider(color = c.line)

        // 머리: 강의실 | 시간 축 | 사용 시간
        Row(Modifier.fillMaxWidth().height(TableHeadHeight).padding(horizontal = MSSpace.xxxl), verticalAlignment = Alignment.CenterVertically) {
            Txt("강의실", MSType.caption, c.textSecondary, Modifier.width(RoomColumn))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                if (searching) RangeBand(f, t, hours.first, span, maxWidth)
                for (h in hours.first until hours.last) {
                    if (nowAt != null && h - nowAt in -0.75f..0.5f) continue
                    Txt("%02d".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = maxWidth * ((h - hours.first) / span) + 2.dp, y = 8.dp))
                }
                if (nowAt != null) {
                    val x = maxWidth * ((nowAt - hours.first) / span)
                    Box(Modifier.offset(x = x - 1.dp, y = 25.dp).width(2.dp).height(7.dp).background(c.gridNow))
                    Box(Modifier.offset(x = x - 4.dp, y = 25.dp).size(8.dp).background(c.gridNow, CircleShape))
                    NowPill(now, Modifier.offset(x = x - 22.dp, y = 7.dp))
                }
            }
            Txt("사용 시간", MSType.caption, c.textSecondary, Modifier.width(90.dp).padding(start = MSSpace.lg))
        }
        MSDivider(color = c.line)
        Column(Modifier.weight(1f).fadingVerticalScroll()) {
            Campus.entries.forEach { cp ->
                val inCampus = shown.filter { it.campus == cp }
                if (inCampus.isEmpty()) return@forEach
                Row(Modifier.fillMaxWidth().background(c.surfaceWindow).padding(horizontal = MSSpace.xxxl), verticalAlignment = Alignment.CenterVertically) {
                    Txt("${cp.label} · ${inCampus.size}", MSType.caption, c.textSecondary, Modifier.width(RoomColumn).padding(vertical = MSSpace.sm))
                    BoxWithConstraints(Modifier.weight(1f).height(28.dp)) { if (nowAt != null) NowLine(nowAt, hours.first, span, maxWidth) }
                    Spacer(Modifier.width(90.dp))
                }
                inCampus.forEach { room ->
                    val list = byRoom[room.id].orEmpty()
                    val reason = why(room)
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).drawBehind {
                            drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                        }.padding(horizontal = MSSpace.xxxl),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.width(RoomColumn).padding(end = MSSpace.lg).interactive({ appState.day = day; appState.go(View.Week, room.id) }).padding(MSSpace.xs)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                                Txt(room.name, MSType.tableStrong, maxLines = 1)
                                Txt(room.seatsLabel, MSType.caption, c.textSecondary)
                            }
                            when {
                                !searching -> Unit
                                reason == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
                                    MSBadge("조건 맞음", Badge.Info, Lucide.check)
                                    MSButton("바로 등록", {
                                        appState.sheet = Sheet.NewBookingAt(
                                            date = day,
                                            start = f,
                                            end = t,
                                            roomId = room.id,
                                            extraDates = extra - day,
                                            headcount = minPeople.takeIf { it > 0 },
                                            programs = setOfNotNull(program?.id),
                                        )
                                    }, kind = Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus)
                                }
                                else -> Txt(reason, MSType.caption, c.warningText)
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
                                val mark = appState.peekWhat.markOf(o)
                                Box(
                                    // 1분짜리처럼 아주 짧은 사용도 색 띠로는 보이게 최소 폭을 둔다
                                    Modifier.offset(x = minOf(x + 1.dp, maxWidth - 6.dp), y = 10.dp).size(maxOf(w - 2.dp, 6.dp), 32.dp)
                                        .kindTile(
                                            k,
                                            mark,
                                            onClick = { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) },
                                            onDoubleClick = { appState.sheet = Sheet.Edit(PeekTarget(o.usageId, o.occupancyId, o.date)) },
                                        )
                                        .padding(start = tilePaddingStart(MSSpace.md, MSSpace.sm), end = MSSpace.sm),
                                    contentAlignment = Alignment.CenterStart,
                                ) { Txt((if (o.isModified) "(일시적으로 변경됨) " else "") + kind.prefix + o.usageName, MSType.blockTitle, tileText(k, mark), maxLines = 1) }
                            }
                            if (nowAt != null) NowLine(nowAt, hours.first, span, maxWidth)
                        }
                        val minutes = list.sumOf { (it.endTime.toSecondOfDay() - it.startTime.toSecondOfDay()) / 60 }
                        Txt(
                            if (minutes == 0) "없음" else "${minutes / 60}시간" + if (minutes % 60 > 0) " ${minutes % 60}분" else "",
                            MSType.table.tnum(),
                            if (minutes == 0) c.textSecondary else c.text,
                            Modifier.width(90.dp).padding(start = MSSpace.lg),
                            align = androidx.compose.ui.text.style.TextAlign.End,
                        )
                    }
                }
            }
            Txt(
                "블록을 누르면 상세가, 강의실 이름을 누르면 그 강의실의 주간 시간표가 열려요.",
                MSType.caption,
                c.textSecondary,
                Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg),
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

/** 전체 현황의 현재 시각 세로 선(cr-now--v). 행마다 같은 x에 그려서 모든 강의실 행을 가로지른다. */
@Composable
private fun NowLine(at: Float, firstHour: Int, span: Float, width: androidx.compose.ui.unit.Dp) {
    val c = LocalPalette.current
    Box(Modifier.offset(x = width * ((at - firstHour) / span) - 1.dp).width(2.dp).fillMaxHeight().background(c.gridNow))
}
