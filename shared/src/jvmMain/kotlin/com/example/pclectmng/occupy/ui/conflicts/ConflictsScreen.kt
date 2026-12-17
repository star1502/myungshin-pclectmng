package com.example.pclectmng.occupy.ui.conflicts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.EditScope
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSDialog
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.key
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSTag
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.DlRow
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.label
import com.example.pclectmng.occupy.ui.common.of
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.phone
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.ruleLabel
import com.example.pclectmng.occupy.ui.common.short
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.withRo
import com.example.pclectmng.occupy.ui.onForeignKey
import kotlinx.datetime.LocalTime

/** 일정 쌍 하나의 중복 (여러 날짜에 걸칠 수 있다) */
private class Pair2(val ids: Pair<RoomOccupancyId, RoomOccupancyId>, val dates: List<ConflictDTO>)

/** 겹친 두 일정 중 한쪽. [start]·[end] 는 겹친 날짜의 실제 시간 — 그 날짜에 변경이 걸려 있으면 규칙의 시간과 다르다. */
private class Side(val rule: RoomOccupancyDTO, val usage: RoomUsageDTO, val start: LocalTime, val end: LocalTime)

/** 중복 — 처리할 것 · 무시한 것 */
@Composable
fun ConflictsScreen(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>) {
    val c = LocalPalette.current
    val ignores = remember(appState.revision) { appState.db.overlapIgnores() }
    val rules = remember(appState.revision) { appState.db.allOccupancies().associateBy { it.id } }
    val usages = remember(appState.revision) { mutableMapOf<RoomUsageId, RoomUsageDTO?>() }
    fun usageOf(occupancyId: RoomOccupancyId) = rules[occupancyId]?.let { r -> usages.getOrPut(r.usageId) { appState.db.findUsage(r.usageId) } }
    var tab by remember { mutableStateOf(0) }

    val open = conflicts.groupBy { it.occupancyId1 to it.occupancyId2 }.map { (k, v) -> Pair2(k, v.sortedBy { it.date }) }
        .sortedBy { it.dates.first().date }
    val selected = appState.conflictPair
    val roomName = rooms.associate { it.id to it.name }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Txt("중복", MSType.title1)
            MSSegmented(listOf("처리할 중복 ${open.size}", "무시한 중복 ${ignores.size}"), tab, { tab = it; appState.conflictPair = null }, large = true)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            // 왼쪽: 쌍 목록
            Column(
                Modifier.width(320.dp).fillMaxHeight().background(c.surfaceWindow)
                    .drawBehind { drawLine(c.line, Offset(size.width, 0f), Offset(size.width, size.height), 1f) }
                    .verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tab == 0) {
                    Txt("목록은 가까운 날짜 순이에요. 정원 초과와 프로그램 없음 안내는 등록할 때 따로 나와요.", MSType.caption, c.textSecondary)
                    if (open.isEmpty()) MSEmpty("처리할 중복이 없어요", "겹치는 일정이 생기면 여기에 모여요.")
                    open.forEach { p ->
                        val first = p.dates.first()
                        PairCard(
                            on = selected == p.ids || (selected == null && p == open.first()),
                            room = roomName[first.classroomId].orEmpty(),
                            count = "${p.dates.size}회",
                            a = usageOf(p.ids.first)?.usageName.orEmpty(),
                            b = usageOf(p.ids.second)?.usageName.orEmpty(),
                            sub = "${p.dates.take(3).joinToString(", ") { it.date.short() }}${if (p.dates.size > 3) " 외" else ""} · ${timeRange(first.startTime1, first.endTime1)}",
                        ) { appState.conflictPair = p.ids }
                    }
                } else {
                    if (ignores.isEmpty()) MSEmpty("무시한 중복이 없어요", "사유를 쓰고 무시한 중복이 여기에 남아요.")
                    ignores.forEach { ig ->
                        val ids = ig.occupancyId1 to ig.occupancyId2
                        PairCard(
                            on = selected == ids || (selected == null && ig == ignores.first()),
                            room = rules[ig.occupancyId1]?.let { roomName[it.classroomId] }.orEmpty(),
                            count = null,
                            a = usageOf(ig.occupancyId1)?.usageName.orEmpty(),
                            b = usageOf(ig.occupancyId2)?.usageName.orEmpty(),
                            sub = "사유: ${ig.reason}",
                        ) { appState.conflictPair = ids }
                    }
                }
            }
            // 오른쪽: 상세
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (tab == 0) {
                    val p = open.firstOrNull { it.ids == selected } ?: open.firstOrNull()
                    val a = p?.let { rules[it.ids.first] }
                    val b = p?.let { rules[it.ids.second] }
                    val ua = p?.let { usageOf(it.ids.first) }
                    val ub = p?.let { usageOf(it.ids.second) }
                    if (p != null && a != null && b != null && ua != null && ub != null) {
                        OpenDetail(appState, rooms, p, a, b, ua, ub)
                    }
                } else {
                    val ig = ignores.firstOrNull { (it.occupancyId1 to it.occupancyId2) == selected } ?: ignores.firstOrNull()
                    if (ig != null) IgnoredDetail(appState, ig, usageOf(ig.occupancyId1), usageOf(ig.occupancyId2))
                }
            }
        }
    }
}

@Composable
private fun PairCard(on: Boolean, room: String, count: String?, a: String, b: String, sub: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier.fillMaxWidth().interactive(onClick, shape, if (on) c.surfaceSelectedMuted else c.surface)
            .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.line, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(room, MSType.caption, c.textSecondary, Modifier.weight(1f), 1)
            if (count != null) MSBadge(count, Badge.Warning)
        }
        Txt(a, MSType.bodyStrong, maxLines = 1)
        Txt("↔ $b", MSType.bodyStrong, maxLines = 1)
        Txt(sub, MSType.caption, c.textSecondary, maxLines = 2)
    }
}

@Composable
private fun OpenDetail(appState: AppState, rooms: List<ClassroomDTO>, p: Pair2, a: RoomOccupancyDTO, b: RoomOccupancyDTO, ua: RoomUsageDTO, ub: RoomUsageDTO) {
    val c = LocalPalette.current
    var index by remember(p.ids, p.dates) { mutableStateOf(0) }
    val first = p.dates[index]
    val date = first.date
    var reason by remember(p.ids) { mutableStateOf("") }
    val room = rooms.firstOrNull { it.id == first.classroomId }
    val busy = remember(appState.revision, date) { appState.db.effectiveOccupanciesBetween(date, date) }
    val overlapMinutes = (minOf(first.endTime1, first.endTime2).toSecondOfDay() - maxOf(first.startTime1, first.startTime2).toSecondOfDay()) / 60

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt("${room?.name.orEmpty()} · ${date.label()}", MSType.caption, c.textSecondary)
            Txt("${quoted(ua.usageName, "과", "와")} ${quoted(ub.usageName, "이", "가")} 겹침", MSType.title2)
            Txt("겹치는 날짜 및 시간 · ${p.dates.size}회", MSType.tableStrong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.dates.forEachIndexed { i, item ->
                    val overlap = timeRange(maxOf(item.startTime1, item.startTime2), minOf(item.endTime1, item.endTime2))
                    MSChip("${item.date.short()} $overlap · ${rooms.find { it.id == item.classroomId }?.name}", index == i, { index = i })
                }
            }
        }
        Timeline(first, ua, ub, overlapMinutes)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(Side(a, ua, first.startTime1, first.endTime1), Side(b, ub, first.startTime2, first.endTime2)).forEach { side ->
                val rule = side.rule
                val u = side.usage
                MSPanel(Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MSTag(kindOf(u.usageType, u.isPending))
                        Txt(u.usageName, MSType.title3)
                        DlRow("일정") {
                            Column {
                                Txt(rule.ruleLabel(), MSType.table.tnum())
                                Txt("${period(rule.startDate, rule.endDate)} · ${rule.occurrenceDates().count()}회", MSType.table.tnum(), c.textSecondary)
                            }
                        }
                        DlRow("사용자", listOfNotNull(u.userName, u.department).joinToString(" · "))
                        DlRow("연락처", phone(u.userContact))
                        DlRow("인원", "${u.headcount}명")
                        if (u.usageType != UsageType.BLOCK) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val free = rooms.filter { room ->
                                room.id != first.classroomId && busy.none {
                                    it.classroomId == room.id && it.startTime < side.end && side.start < it.endTime
                                }
                            }
                            val suitable = free.filter { r -> r.capacity >= u.headcount &&
                                u.usingPrograms.all { needed -> r.programs.any { it.id == needed.id } } }
                            val candidates = suitable + (free - suitable.toSet())
                            Txt("이 일정 시간에 빈 강의실 ${free.size}곳 · 정원과 프로그램 충족 ${suitable.size}곳", MSType.caption, c.textSecondary)
                            MSButton("이 날짜만 취소", {
                                appState.write("${date.label()} ‘${u.usageName}’ 사용이 취소됨") { cancelOccurrence(rule.id, date) }
                            }, size = BtnSize.Sm)
                            candidates.firstOrNull()?.let { r ->
                                MSButton("이 날짜만 ${withRo(r.name)} 옮기기", {
                                    appState.save("${date.label()} ‘${u.usageName}’ 사용을 ${withRo(r.name)} 이동함", onError = onForeignKey("다른 인스턴스에서 이 강의실을 삭제했으므로 이 강의실로 사용 변경할 수 없습니다.")) {
                                        // 하루치 변경은 그 날짜의 기존 변경을 대신하므로, 이미 바뀌어 있던 시간은 함께 넘겨 지킨다
                                        val change = ScheduleChange(
                                            classroomId = r.id,
                                            startTime = side.start.takeIf { it != rule.startTime },
                                            endTime = side.end.takeIf { it != rule.endTime },
                                        )
                                        editOccupancy(rule.id, EditScope.Only(date), change)
                                    }
                                }, size = BtnSize.Sm)
                            }
                        }
                    }
                }
            }
        }
        MSPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("사유 입력 후 무시", MSType.title3)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("해당일 휴강", "조기 종강", "합반 수업", "공동 시험").forEach { preset ->
                        MSChip(preset, reason == preset, { reason = if (reason == preset) "" else preset })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MSInput(reason, { reason = it }, Modifier.weight(1f), placeholder = "사유 (예: 기말고사 대체로 이날 자료구조 수업 없음)")
                    MSButton("무시", {
                        appState.write("두 일정의 중복이 무시됨") { ignoreOverlap(SuppressDuplicateOccupancyDTO.of(p.ids.first, p.ids.second, reason.trim())) }
                            ?.let { appState.conflictPair = null }
                    }, kind = Btn.Primary, enabled = reason.isNotBlank())
                }
            }
        }
    }
}

/** 두 일정의 시간 막대와 겹친 구간 */
@Composable
private fun Timeline(cf: ConflictDTO, ua: RoomUsageDTO, ub: RoomUsageDTO, overlapMinutes: Int) {
    val c = LocalPalette.current
    val startH = minOf(cf.startTime1.hour, cf.startTime2.hour) - 1
    val endH = maxOf(cf.endTime1.hour, cf.endTime2.hour) + 2
    val span = (endH - startH).toFloat()
    MSPanel(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
            fun x(t: kotlinx.datetime.LocalTime) = maxWidth * ((t.toSecondOfDay() / 3600f - startH) / span)
            for (h in startH..endH) {
                Box(Modifier.offset(x = maxWidth * ((h - startH) / span)).width(1.dp).fillMaxHeight().background(c.lineSubtle))
                Txt("%02d:00".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = maxWidth * ((h - startH) / span) + 4.dp))
            }
            val os = maxOf(cf.startTime1, cf.startTime2)
            val oe = minOf(cf.endTime1, cf.endTime2)
            Box(Modifier.offset(x = x(os), y = 20.dp).width(x(oe) - x(os)).height(60.dp).background(c.warningTint).border(1.dp, c.warningStrong))
            listOf(Triple(cf.startTime1, cf.endTime1, ua), Triple(cf.startTime2, cf.endTime2, ub)).forEachIndexed { i, (st, et, u) ->
                val k = c.of(kindOf(u.usageType, u.isPending))
                Box(
                    Modifier.offset(x = x(st), y = 26.dp + 26.dp * i).size(x(et) - x(st), 22.dp)
                        .kindTile(k).padding(start = tilePaddingStart(), end = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt("${u.usageName}  ${timeRange(st, et)}", MSType.blockTitle.tnum(), k.fg, maxLines = 1) }
            }
            Txt("${overlapMinutes}분 겹침", MSType.caption.copy(fontWeight = FontWeight.Bold), c.warningText, Modifier.offset(x = x(os), y = 84.dp))
        }
    }
}

@Composable
private fun IgnoredDetail(appState: AppState, ig: SuppressDuplicateOccupancyDTO, ua: RoomUsageDTO?, ub: RoomUsageDTO?) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Txt("${quoted(ua?.usageName.orEmpty(), "과", "와")} ‘${ub?.usageName.orEmpty()}’의 중복이 무시됨", MSType.title2)
        var reason by remember(ig) { mutableStateOf(ig.reason) }
        MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "중복 무시 사유")
        MSButton("사유 변경 확인", {
            appState.write("무시 사유 변경 완료") { ignoreOverlap(ig.copy(reason = reason.trim())) }
        }, kind = Btn.Primary, enabled = reason.isNotBlank() && reason.trim() != ig.reason)
        Row {
            Spacer(Modifier.weight(1f))
            MSButton("무시 풀기", {
                appState.write("중복 경고 무시가 해제됨. 이제 중복 경고가 다시 표출됩니다.") { unignoreOverlap(ig.occupancyId1, ig.occupancyId2) }?.let { appState.conflictPair = null }
            })
        }
        Txt("무시를 풀면 이 두 일정은 다시 ‘처리할 중복’에 나와요.", MSType.table, c.textSecondary)
    }
}
