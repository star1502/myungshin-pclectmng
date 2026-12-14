package com.example.pclectmng.occupy.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.CrBadge
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrCheckbox
import com.example.pclectmng.occupy.ui.common.CrChip
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrEmpty
import com.example.pclectmng.occupy.ui.common.CrInput
import com.example.pclectmng.occupy.ui.common.CrSelect
import com.example.pclectmng.occupy.ui.common.CrTag
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.Kind
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.ruleLabel
import com.example.pclectmng.occupy.ui.common.semesterOf
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.common.weekly

private class UsageRow(val usage: RoomUsageEntity, val rules: List<RoomOccupancyEntity>, val count: Int) {
    val kind = kindOf(usage.usageType, usage.isPending)
}

/** 사용 목록 — 검색·유형 필터·일괄 선택 */
@Composable
fun ListScreen(s: AppState, rooms: List<ClassroomEntity>, conflicts: List<ConflictView>) {
    val c = LocalPalette.current
    val semesters = remember(s.revision) { s.db.semesters() }
    var semesterId by remember { mutableStateOf(semesterOf(semesters, today())?.id ?: semesters.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    var kinds by remember { mutableStateOf(setOf<Kind>()) }
    var onlyConflicts by remember { mutableStateOf(false) }
    var withCanceled by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(setOf<RoomUsageId>()) }

    val all = remember(s.revision, semesterId) {
        val id = semesterId ?: return@remember emptyList()
        val rules = s.db.allOccupancies().groupBy { it.usageId }
        s.db.usagesOf(id, includeCanceled = true).map { u ->
            val r = rules[u.id].orEmpty()
            UsageRow(u, r, r.sumOf { it.occurrenceDates().count() })
        }
    }
    val roomName = rooms.associate { it.id to it.name }
    val conflictPairs = conflicts.flatMap { listOf(it.usageId1 to (it.occupancyId1 to it.occupancyId2), it.usageId2 to (it.occupancyId1 to it.occupancyId2)) }
        .distinct().groupBy({ it.first }, { it.second }).mapValues { it.value.size }
    val q = query.trim()
    val rows = all.filter { r ->
        (withCanceled || !r.usage.isCanceled) &&
            (kinds.isEmpty() || r.kind in kinds) &&
            (!onlyConflicts || (conflictPairs[r.usage.id] ?: 0) > 0) &&
            (q.isEmpty() || listOfNotNull(r.usage.usageName, r.usage.userName, r.usage.department).any { it.contains(q, ignoreCase = true) } ||
                r.rules.any { roomName[it.classroomId].orEmpty().contains(q, ignoreCase = true) })
    }
    val visibleIds = rows.map { it.usage.id }.toSet()
    val outside = checked - visibleIds
    val cancelable = all.filter { it.usage.id in checked && !it.usage.isCanceled }
    val confirmable = cancelable.filter { it.usage.isPending }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Txt("사용 목록", CrType.title1)
                Txt("${all.size}건 중 ${rows.size}건 표시 중", CrType.caption, c.textSecondary)
            }
            CrSelect(semesters.firstOrNull { it.id == semesterId }?.name ?: "학기 없음", semesters.map { it.name }, { semesterId = semesters[it].id; checked = emptySet() }, Modifier.width(220.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CrInput(query, { query = it }, Modifier.width(260.dp), placeholder = "목록에서 찾기", leading = Lucide.search)
            Spacer(Modifier.width(6.dp))
            listOf(Kind.Regular, Kind.Exam, Kind.NonRegular, Kind.External, Kind.Reserved).forEach { k ->
                CrChip(k.tag, k in kinds, { kinds = if (k in kinds) kinds - k else kinds + k })
            }
            Spacer(Modifier.width(6.dp))
            CrChip("중복 있는 것만", onlyConflicts, { onlyConflicts = !onlyConflicts })
            CrChip("취소된 사용 포함", withCanceled, { withCanceled = !withCanceled })
            Spacer(Modifier.weight(1f))
            CrButton("필터 지우기", { query = ""; kinds = emptySet(); onlyConflicts = false; withCanceled = false }, kind = Btn.Plain, size = BtnSize.Sm)
        }
        CrDivider(color = c.line)
        if (checked.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).background(c.surfaceSelectedMuted)
                    .drawBehind { drawLine(c.accent, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Txt("${checked.size}건 선택", CrType.bodyStrong.copy(fontWeight = FontWeight.Bold).tnum())
                val notes = listOfNotNull(
                    outside.size.takeIf { it > 0 }?.let { "필터 밖 ${it}건 포함" },
                    (checked.size - cancelable.size).takeIf { it > 0 }?.let { "${it}건은 이미 취소됐어요" },
                )
                if (notes.isNotEmpty()) Txt(notes.joinToString(" · "), CrType.table, c.textSecondary)
                CrButton("선택 해제", { checked = emptySet() }, kind = Btn.Plain, size = BtnSize.Sm)
                Spacer(Modifier.weight(1f))
                if (confirmable.isNotEmpty()) {
                    CrButton(
                        "확정 (${confirmable.size}건)",
                        { s.write("사용 ${confirmable.size}건이 확정됐어요") { confirmable.forEach { confirmUsage(it.usage.id) } } },
                        size = BtnSize.Sm,
                    )
                }
                CrButton(
                    "사용 취소 (${cancelable.size}건)",
                    { s.sheet = Sheet.BulkCancel(cancelable.map { it.usage.id }) },
                    kind = Btn.DangerWeak,
                    size = BtnSize.Sm,
                    enabled = cancelable.isNotEmpty(),
                )
            }
        }
        // 머리 행
        val allVisibleChecked = rows.isNotEmpty() && rows.all { it.usage.id in checked }
        val someChecked = rows.any { it.usage.id in checked }
        TableRow(Modifier.height(32.dp)) {
            Box(Modifier.width(40.dp)) {
                CrCheckbox(if (allVisibleChecked) true else if (someChecked) null else false, {
                    checked = if (allVisibleChecked) checked - visibleIds else checked + visibleIds
                })
            }
            Head("유형", Modifier.width(96.dp))
            Head("사용 이름", Modifier.weight(2.2f))
            Head("사용자 · 부서", Modifier.weight(1.4f))
            Head("강의실", Modifier.weight(1.2f))
            Head("일정", Modifier.weight(1.6f))
            Head("기간", Modifier.width(150.dp))
            Head("인원", Modifier.width(56.dp), TextAlign.End)
            Head("상태", Modifier.width(96.dp))
        }
        CrDivider(color = c.line)
        if (rows.isEmpty()) {
            CrEmpty(
                if (all.isEmpty()) "이 학기에는 사용이 없어요" else "조건에 맞는 사용이 없어요",
                if (all.isEmpty()) "위 막대의 ‘사용 등록’으로 첫 사용을 넣어 주세요." else "필터를 바꾸거나 ‘필터 지우기’를 눌러 주세요.",
                Modifier.fillMaxWidth(),
            )
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(rows, key = { _, r -> r.usage.id }) { i, r ->
                val u = r.usage
                val isChecked = u.id in checked
                val active = s.peek?.usageId == u.id
                val base = when {
                    isChecked || active -> c.surfaceSelectedMuted
                    i % 2 == 1 -> c.surfaceRowAlt
                    else -> c.surface
                }
                val text = if (u.isCanceled) c.textSecondary else c.text
                TableRow(Modifier.height(36.dp).interactive({ s.peek = PeekTarget(u.id) }, RectangleShape, base)) {
                    Box(Modifier.width(40.dp)) { CrCheckbox(isChecked, { checked = if (isChecked) checked - u.id else checked + u.id }) }
                    Box(Modifier.width(96.dp)) { CrTag(r.kind) }
                    Txt(u.usageName, CrType.table, text, Modifier.weight(2.2f), 1, if (u.isCanceled) TextDecoration.LineThrough else null)
                    Txt(listOfNotNull(u.userName, u.department).joinToString(" · "), CrType.table, text, Modifier.weight(1.4f), 1)
                    Txt(r.rules.map { roomName[it.classroomId].orEmpty() }.distinct().joinToString(", "), CrType.table, text, Modifier.weight(1.2f), 1)
                    Txt(scheduleLabel(r.rules), CrType.table.tnum(), text, Modifier.weight(1.6f), 1)
                    Txt(period(u.startDate, u.endDate), CrType.table.tnum(), text, Modifier.width(150.dp), 1)
                    Txt("${u.headcount}", CrType.table.tnum(), text, Modifier.width(56.dp), 1, align = TextAlign.End)
                    Box(Modifier.width(96.dp).padding(start = 12.dp)) {
                        val n = conflictPairs[u.id] ?: 0
                        when {
                            u.isCanceled -> CrBadge("취소됨", Badge.Danger)
                            n > 0 -> CrBadge("중복 $n", Badge.Warning)
                            u.isPending && u.endDate < today() -> CrBadge("확정 안 됨", Badge.Neutral)
                        }
                    }
                }
            }
        }
        CrDivider(color = c.line)
        val counts = rows.groupingBy { it.kind }.eachCount()
        Txt(
            "${rows.size}건 · ${rows.sumOf { it.count }}회   " + Kind.entries.filter { (counts[it] ?: 0) > 0 }.joinToString("   ") { "${it.tag} ${counts[it]}" },
            CrType.caption.tnum(),
            c.textSecondary,
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}

/** 일정 칸: 규칙이 하나면 그 규칙, 같은 시간이면 요일을 묶고, 아니면 개수 */
fun scheduleLabel(rules: List<RoomOccupancyEntity>): String {
    if (rules.isEmpty()) return "—"
    if (rules.size == 1) return rules.single().ruleLabel()
    val sameTime = rules.map { it.startTime to it.endTime }.distinct().singleOrNull()
    val repeating = rules.all { it.startDate != it.endDate }
    return if (sameTime != null && repeating) "${weekly(rules.map { it.dayOfWeek }.distinct())} ${timeRange(sameTime.first, sameTime.second)}"
    else "일정 ${rules.size}개"
}

@Composable
private fun TableRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(
        modifier.fillMaxWidth().drawBehind { drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}
