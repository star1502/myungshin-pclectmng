package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.coroutines.delay

/** 금방 끝나는 저장에서 화면이 깜박이지 않도록 ‘저장 중’ 표시를 늦추는 시간 */
private const val SAVING_SHOWN_AFTER_MS = 300L

/** 이보다 오래 걸리면 늦어지는 까닭을 안내한다. */
private const val SAVING_SLOW_AFTER_MS = 5_000L

private const val SAVING_TITLE = "사용을 저장하는 중입니다"
private const val SAVING_HELP = "저장이 끝날 때까지 프로그램을 종료하지 마세요."
private const val SAVING_SLOW = "저장이 늦어지고 있습니다. 공유 폴더에 있는 파일은 네트워크 상태에 따라 시간이 더 걸릴 수 있습니다."

/**
 * AI의 등록 요청을 확인하는 창. ‘등록’을 눌러야 저장된다.
 * 사용자·연락처·신청서 작성자는 AI에서 받지 않고 이 창에서 입력한다. 사용자를 입력해야 등록할 수 있다.
 * 한 건이면 내용을 바로 보여 주고([SingleRequest]), 여러 건이면 표에서 골라 한 번에 등록한다([SeveralRequests]).
 */
@Composable
internal fun AiRequestDialog(appState: AppState, approval: AiApproval, rooms: List<ClassroomDTO>) {
    val read = appState.rememberApiRead(approval.requests) { readAiRows(approval.requests) }
    read.error?.let { return MSRetryDialog("AI 등록 요청", it.message.orEmpty(), onClose = { approval.decline() }, onRetry = read.retry) }
    // 저장한 뒤 목록을 다시 읽기 전에는 이미 저장한 줄이 남아 있을 수 있다.
    val left = approval.requests.map { it.id }.toSet()
    val rows = read.value?.filter { it.request.id in left } ?: return
    if (rows.isEmpty()) return
    // 사용자 등을 입력했으면 Esc로 닫을 때 버릴지 묻는다.
    ReportUnsaved(appState, approval.typed)
    if (approval.several) SeveralRequests(appState, approval, rows, rooms, read.retry) else SingleRequest(appState, approval, rows.single(), rooms, read.retry)
}

/** 저장을 시작한 뒤 지난 단계: 0은 아직 표시하지 않음, 1은 저장 중, 2는 늦어짐. [step]이 바뀌면(다음 건으로 넘어가면) 다시 센다. */
@Composable
private fun savingStage(running: Boolean, step: Any?): Int {
    var stage by remember(running, step) { mutableIntStateOf(0) }
    LaunchedEffect(running, step) {
        if (!running) return@LaunchedEffect
        delay(SAVING_SHOWN_AFTER_MS)
        stage = 1
        delay(SAVING_SLOW_AFTER_MS - SAVING_SHOWN_AFTER_MS)
        stage = 2
    }
    return stage
}

// ---------------------------------------------------------------------------
//  한 건
// ---------------------------------------------------------------------------

@Composable
private fun SingleRequest(appState: AppState, approval: AiApproval, row: AiRow, rooms: List<ClassroomDTO>, retry: () -> Unit) {
    val c = LocalPalette.current
    val stage = savingStage(approval.running, null)
    val blocked = row.state == AiRowState.Blocked
    val conflicted = row.state == AiRowState.Conflict
    val failure = approval.failure
    val (title, subtitle) = when {
        stage > 0 -> SAVING_TITLE to SAVING_HELP
        failure != null -> "변경 내용이 저장되지 않음" to "시간표는 변경되지 않았습니다."
        row.unchecked -> "중복을 확인하지 못했습니다" to "아직 등록되지 않았습니다. 잠시 후 다시 확인하세요."
        blocked -> "이 사용은 등록할 수 없습니다" to "AI 앱에서 내용을 고쳐 다시 요청하세요."
        conflicted -> "중복이 있는 사용을 등록하시겠습니까?" to "등록하면 두 일정이 모두 저장되고, 중복은 ‘사유 없는 중복’에 남습니다."
        row.warnings.isNotEmpty() -> "이 사용을 등록하시겠습니까?" to "확인할 사항이 있습니다. 사용자를 입력하면 그대로 등록할 수 있습니다."
        else -> "이 사용을 등록하시겠습니까?" to "AI에서 등록을 요청했습니다. 사용자를 입력하고 ‘등록’을 누르면 시간표에 저장됩니다."
    }
    MSDialog(
        title, subtitle, width = 600.dp, warning = stage == 0 && (blocked || conflicted || failure != null), saving = stage > 0,
        footer = {
            if (blocked) Spacer(Modifier.weight(1f)) else FooterLead(appState, approval)
            when {
                blocked && !row.unchecked -> MSButton("닫기", { approval.decline(listOf(row)) }, kind = Btn.Primary)
                else -> {
                    MSButton("등록하지 않기", { appState.guardDiscard(approval.typed) { approval.decline() } }, enabled = !approval.running)
                    when {
                        approval.running -> MSButton(if (stage > 0) "저장 중" else "등록", {}, kind = Btn.Primary, enabled = false, busy = stage > 0)
                        row.unchecked -> MSButton("다시 확인", retry, kind = Btn.Primary)
                        else -> MSButton(if (failure != null) "다시 시도" else if (conflicted) "중복 사유를 입력하지 않고 등록" else "등록", { approval.register(listOf(row)) }, kind = Btn.Primary)
                    }
                }
            }
        },
    ) {
        if (failure != null && !approval.running) MSBannerText(Tone.Danger, failure)
        if (stage == 2) MSBannerText(Tone.Info, SAVING_SLOW)
        Column(Modifier.alpha(if (stage > 0) 0.55f else 1f).startsFocus(), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                Txt(row.request.booking.name, MSType.title2, modifier = Modifier.weight(1f, fill = false))
                MSTag(kindOf(row.request.booking.type, row.request.booking.pending))
            }
            if (!blocked) PersonFields(approval, row)
            RequestDetail(row, rooms)
            if (!blocked && row.warnings.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                Ic(Lucide.check, c.textLink)
                Txt("중복이 없습니다.", MSType.table)
            }
        }
    }
}

@Composable
private fun PersonFields(approval: AiApproval, row: AiRow) {
    val person = approval.person(row)
    val missing = approval.attempts > 0 && approval.lacksUser(row)
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        MSField("사용자", Modifier.weight(1f), error = if (missing) "사용자를 입력하세요." else null) {
            MSInput(person.user, { approval.enter(row, person.copy(user = it)) }, Modifier.fillMaxWidth(), USER_EXAMPLE, invalid = missing, enabled = !approval.running)
        }
        MSField("연락처", Modifier.weight(1f), optional = true) {
            MSInput(person.contact, { approval.enter(row, person.copy(contact = it)) }, Modifier.fillMaxWidth(), CONTACT_EXAMPLE, enabled = !approval.running)
        }
        MSField("신청서 작성자", Modifier.weight(1f), optional = true) {
            MSInput(person.applicant, { approval.enter(row, person.copy(applicant = it)) }, Modifier.fillMaxWidth(), APPLICANT_EXAMPLE, enabled = !approval.running)
        }
    }
}

private const val USER_EXAMPLE = "담당 교수 등 실제 사용자"
private const val APPLICANT_EXAMPLE = "사용자와 다를 때"
private const val CONTACT_EXAMPLE = "02-710-9312"

/** 창이 갑자기 떠도 입력하던 Enter로 등록되지 않게, 단추 대신 내용에 먼저 포커스를 둔다. */
private fun Modifier.startsFocus() = focusable()

/** 아래 줄의 왼쪽: 저장할 파일. 창을 보는 사이에 요청이 더 들어왔으면 그것을 알린다. */
@Composable
private fun RowScope.FooterLead(appState: AppState, approval: AiApproval) {
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        val secondary = LocalPalette.current.textSecondary
        if (approval.more.isEmpty() || approval.running) Txt("${appState.file.fileName}에 저장", MSType.table, secondary, maxLines = 1)
        else {
            Txt("요청이 ${approval.more.size}건 더 있습니다.", MSType.table.tnum(), secondary, maxLines = 1)
            MSButton("함께 보기", approval::showMore, kind = Btn.Plain, size = BtnSize.Sm)
        }
    }
}

// ---------------------------------------------------------------------------
//  내용(한 건의 창과 표의 펼친 줄에서 함께 쓴다)
// ---------------------------------------------------------------------------

/** 신청 하나의 강의실·시간·기간·사용자와 날짜. 사용자를 아직 입력하지 않은 요청이면 [user]가 null이다. 등록 전의 요청과 등록된 사용을 같은 모양으로 보여 준다. */
internal class UseFacts(
    val uses: List<AiUse>, val weekly: Boolean, val semester: SemesterDTO?, val user: String?, val department: String?, val headcount: String?,
)

private fun AiRow.facts() = request.booking.let { UseFacts(uses, it.weekly, semester, null, it.department, it.headcount) }

@Composable
private fun RequestDetail(row: AiRow, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val booking = row.request.booking
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        row.blockers.forEach { MSBannerText(Tone.Danger, it) }
        row.warnings.forEach { MSBannerText(Tone.Warning, it) }
        UseDetail(row.facts(), "등록할 날짜", rooms)
        val extras = listOf(
            "신청일" to booking.appliedOn,
            "프로그램" to row.programs.joinToString(", "), "메모" to booking.memo,
        ).filter { it.second.isNotBlank() }
        if (extras.isNotEmpty() || row.infos.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            extras.forEach { (k, v) -> DlRow(k, v) }
            row.infos.forEach { Txt(it, MSType.table, c.textSecondary) }
        }
    }
}

/** [facts]의 네 칸과 날짜 목록. [datesTitle]은 날짜 목록의 제목이다. */
@Composable
internal fun UseDetail(facts: UseFacts, datesTitle: String, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val uses = facts.uses
    val used = rooms.filter { r -> uses.any { it.room == r.id } }
    val times = uses.map { it.start to it.end }.distinct()
    val dates = uses.map { it.date }.distinct()
    // 모든 날짜의 시간과 강의실이 같으면 한 번만 적고 날짜를 늘어놓는다. 다르면 날짜마다 한 줄로 적는다.
    val uniform = times.size == 1 && uses.size == dates.size * used.size
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        val cells = buildList {
            if (uniform) {
                add(Triple("강의실", used.joinToString(", ") { it.name }, used.singleOrNull()?.let { "${it.campus.label} · 정원 ${it.usableSeats}석" } ?: "모두 ${used.size}곳"))
                add(Triple("시간", times.single().let { timeRange(it.first, it.second) }, if (facts.weekly) weekly(uses.map { it.date.dayOfWeek }.toSet()) else "날짜 지정"))
            }
            if (dates.isNotEmpty()) add(Triple("기간", shortSpan(dates.first(), dates.last()), listOfNotNull(facts.semester?.name, termKind(facts.semester, dates.first())).joinToString(" · ")))
            val department = facts.department?.ifBlank { null }
            val people = facts.headcount?.ifBlank { null }?.let { "${it}명" }
            if (facts.user != null) add(Triple("사용자", facts.user, listOfNotNull(department, people).joinToString(" · ")))
            else if (people != null) add(Triple("사용 인원", people, department.orEmpty()))
            else if (department != null) add(Triple("사용 부서", department, ""))
        }
        CellGrid(cells)
        if (uses.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Row { Txt(datesTitle, MSType.tableStrong, modifier = Modifier.weight(1f)); Txt("모두 ${uses.size}회", MSType.tableStrong.tnum(), c.textSecondary) }
            val holidays = LocalHolidays.current
            if (uniform) dates.chunked(4).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    line.forEach { d ->
                        Box(Modifier.weight(1f).height(32.dp).background(if (d in holidays) c.warningTint else c.surfaceWindow, MSShape.md), contentAlignment = Alignment.Center) {
                            Txt(d.label(), MSType.tableStrong.tnum(), maxLines = 1)
                        }
                    }
                    repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            } else Column(Modifier.clip(MSShape.lg).border(MSStroke.thin, c.line, MSShape.lg)) {
                uses.forEachIndexed { i, use ->
                    TableRow(i, height = 32.dp, horizontalPadding = MSSpace.lg, divider = i < uses.lastIndex) {
                        Cell(use.date.label(), Modifier.weight(1f))
                        Cell(timeRange(use.start, use.end), Modifier.weight(1f))
                        Cell(rooms.nameOf(use.room), Modifier.weight(1.4f))
                    }
                }
            }
        }
    }
}

private fun List<ClassroomDTO>.nameOf(id: ClassroomId) = firstOrNull { it.id == id }?.name.orEmpty()

/** 두 칸씩 나누어 적는 표. 칸이 홀수면 마지막 칸이 줄을 채운다. */
@Composable
private fun CellGrid(cells: List<Triple<String, String, String>>) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(MSShape.lg).background(c.surface).border(MSStroke.thin, c.line, MSShape.lg)) {
        cells.chunked(2).forEachIndexed { i, line ->
            if (i > 0) MSDivider()
            Row(Modifier.height(IntrinsicSize.Min)) {
                line.forEachIndexed { k, (name, value, note) ->
                    if (k > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(c.lineSubtle))
                    Column(Modifier.weight(1f).padding(horizontal = MSSpace.xl, vertical = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                        Txt(name, MSType.caption, c.textSecondary)
                        Txt(value, MSType.title3.tnum())
                        if (note.isNotEmpty()) Txt(note, MSType.caption, c.textSecondary)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  여러 건
// ---------------------------------------------------------------------------

internal val CheckWidth = 24.dp
private val NameWidth = 164.dp
private val RoomWidth = 152.dp
private val WhenWidth = 256.dp
private val CountWidth = 44.dp
private val KindWidth = 80.dp
private val RowHeight = 40.dp
private val PersonHeight = 44.dp
internal val ListHeight = 384.dp

@Composable
private fun SeveralRequests(appState: AppState, approval: AiApproval, rows: List<AiRow>, rooms: List<ClassroomDTO>, retry: () -> Unit) {
    val progress = approval.progress
    val chosen = approval.chosen(rows)
    val saved = approval.savedCount
    val (title, subtitle) = when {
        progress != null -> SAVING_TITLE to SAVING_HELP
        saved > 0 -> "남은 요청 ${rows.size}건을 확인하세요" to "${saved}건을 등록했습니다. 남은 요청은 저장되지 않았습니다."
        else -> "등록할 사용을 선택하고 사용자를 입력하세요" to "AI에서 ${rows.size}건의 등록을 요청했습니다. 선택한 사용만 시간표에 저장됩니다."
    }
    MSDialog(
        title, subtitle, width = 1120.dp,
        footer = {
            if (progress != null) {
                Txt("‘중지’를 눌러도 이미 저장된 사용은 시간표에 남습니다.", MSType.table, LocalPalette.current.textSecondary, Modifier.weight(1f))
                MSButton("중지", approval::stop, enabled = !approval.stopping)
                MSButton("저장 중", {}, kind = Btn.Primary, enabled = false, busy = true)
            } else {
                FooterLead(appState, approval)
                if (rows.any { it.unchecked }) MSButton("다시 확인", retry)
                if (rows.all { it.state == AiRowState.Blocked && !it.unchecked }) MSButton("닫기", { approval.decline(rows) }, kind = Btn.Primary)
                else {
                    MSButton("모두 등록하지 않기", { approval.decline(rows) })
                    MSButton(if (chosen.isEmpty()) "등록" else "${chosen.size}건 등록", { approval.register(chosen) }, kind = Btn.Primary, enabled = chosen.isNotEmpty())
                }
            }
        },
    ) {
        if (progress != null) SavingList(progress, rows, rooms) else {
            approval.failure?.let { MSBannerText(Tone.Danger, "$it\n남은 요청은 저장되지 않았습니다.") }
            ChoiceList(approval, rows, chosen, rooms)
        }
    }
}

/** 고르는 표. 위의 칸은 요청을 상태별로 세고, 누르면 그 상태만 보여 준다. */
@Composable
private fun ChoiceList(approval: AiApproval, rows: List<AiRow>, chosen: List<AiRow>, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    var filter by remember { mutableStateOf<AiRowState?>(null) }
    var opened by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(approval.attempts) {
        if (approval.attempts == 0) return@LaunchedEffect
        // 비어 있는 입력란이 가려져 있지 않게, 전체를 보여 주고 첫 번째 것으로 옮긴다.
        filter = null
        withFrameNanos { }
        list.scrollToItem(rows.indexOfFirst { r -> approval.lacksUser(r) && chosen.any { it.request.id == r.request.id } }.coerceAtLeast(0))
    }
    val counts = rows.groupingBy { it.state }.eachCount()
    // 저장한 뒤 그 상태의 요청이 하나도 남지 않으면 전체를 보여 준다.
    val shownState = filter?.takeIf { it in counts }
    val shown = rows.filter { shownState == null || it.state == shownState }
    val missing = chosen.count(approval::lacksUser)
    if (approval.attempts > 0 && missing > 0) MSBannerText(Tone.Danger, "선택한 사용 ${missing}건에 사용자를 입력하지 않았습니다. 사용자를 입력하거나 선택을 해제하세요.")
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        CountTile("전체", rows.size, shownState == null, c.text) { filter = null }
        CountTile("바로 등록 가능", counts[AiRowState.Ready] ?: 0, shownState == AiRowState.Ready, c.text) { filter = AiRowState.Ready }
        CountTile("확인할 사항 있음", counts[AiRowState.Check] ?: 0, shownState == AiRowState.Check, c.warningStrong) { filter = AiRowState.Check }
        CountTile("중복 있음", counts[AiRowState.Conflict] ?: 0, shownState == AiRowState.Conflict, c.danger) { filter = AiRowState.Conflict }
        counts[AiRowState.Blocked]?.let { CountTile("등록할 수 없음", it, shownState == AiRowState.Blocked, c.danger) { filter = AiRowState.Blocked } }
    }
    val ids = chosen.map { it.request.id }.toSet()
    val usable = shown.filter { it.state != AiRowState.Blocked }
    val on = usable.count { it.request.id in ids }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("${chosen.size}건 선택됨", MSType.tableStrong.tnum())
            if (missing > 0) Txt("사용자 미입력 ${missing}건", MSType.table.tnum(), c.textSecondary)
        }
        val all = usable.isNotEmpty() && on == usable.size
        MSButton(if (all) "모두 해제" else "모두 선택", { approval.choose(rows, shown, !all) }, size = BtnSize.Sm, enabled = usable.isNotEmpty())
    }
    ListFrame(
        head = {
            Box(Modifier.width(CheckWidth)) {
                MSCheckbox(if (on == 0) false else if (on == usable.size) true else null, { approval.choose(rows, shown, on < usable.size) }, enabled = usable.isNotEmpty())
            }
        },
        last = "확인할 사항",
    ) {
        LazyColumn(Modifier.heightIn(max = ListHeight), list) {
            itemsIndexed(shown, key = { _, r -> r.request.id }) { i, row ->
                val id = row.request.id
                Column {
                    RequestRow(i, row, rooms, id in ids, { opened = if (opened == id) null else id }, mark = {
                        MSCheckbox(id in ids, { approval.choose(rows, listOf(row), id !in ids) }, enabled = row.state != AiRowState.Blocked)
                    }, second = if (row.state == AiRowState.Blocked) null else ({ PersonLine(approval, row, id in ids) })) {
                        when (row.state) {
                            AiRowState.Ready -> Cell("없음", Modifier.weight(1f), muted = true)
                            AiRowState.Check -> { MSBadge("확인", Badge.Warning); Cell(row.warnings.joinToString(" "), Modifier.weight(1f)) }
                            AiRowState.Conflict -> { MSBadge("중복", Badge.Danger); Cell(row.warnings.joinToString(" "), Modifier.weight(1f)) }
                            AiRowState.Blocked -> {
                                MSBadge(if (row.unchecked) "확인 실패" else "오류", Badge.Danger)
                                Cell(row.blockers.joinToString(" "), Modifier.weight(1f))
                            }
                        }
                        Ic(if (opened == id) Lucide.chevronDown else Lucide.chevronRight, c.textSecondary, size = 14.dp)
                    }
                    if (opened == id) {
                        Column(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 48.dp, vertical = MSSpace.xl)) { RequestDetail(row, rooms) }
                        MSDivider()
                    }
                }
            }
        }
    }
    Txt("줄을 누르면 날짜와 신청 내용이 모두 나옵니다." + if (AiRowState.Conflict in counts) " 중복이 있는 사용을 등록하면 ‘사유 없는 중복’에 남습니다." else "", MSType.caption, c.textSecondary)
}

/** 표에서 요청마다 둘째 줄에 놓는 입력란 */
@Composable
private fun RowScope.PersonLine(approval: AiApproval, row: AiRow, selected: Boolean) {
    val c = LocalPalette.current
    val person = approval.person(row)
    // 여러 건의 표에서는 입력란의 Enter로 모두 등록되지 않게 한다.
    CompositionLocalProvider(LocalInputDialog provides null) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            Txt("사용자", MSType.table, c.textSecondary)
            MSInput(
                person.user, { approval.enter(row, person.copy(user = it)) }, Modifier.weight(1f), USER_EXAMPLE,
                invalid = selected && approval.attempts > 0 && approval.lacksUser(row),
            )
            Spacer(Modifier.width(MSSpace.md))
            Txt("연락처 (선택)", MSType.table, c.textSecondary)
            MSInput(person.contact, { approval.enter(row, person.copy(contact = it)) }, Modifier.width(136.dp))
            Spacer(Modifier.width(MSSpace.md))
            Txt("신청서 작성자 (선택)", MSType.table, c.textSecondary)
            MSInput(person.applicant, { approval.enter(row, person.copy(applicant = it)) }, Modifier.weight(1f), APPLICANT_EXAMPLE)
        }
    }
}

/** 저장하는 동안의 표. 저장 중인 줄이 보이도록 따라 내려간다. */
@Composable
private fun SavingList(progress: AiProgress, rows: List<AiRow>, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val total = progress.queue.size
    val done = progress.saved.size
    val byId = rows.associateBy { it.request.id }
    val queue = progress.queue.mapNotNull { byId[it.id] }
    val now = queue.indexOfFirst { it.request.id == progress.current }
    val list = rememberLazyListState()
    LaunchedEffect(now) { if (now >= 0) list.scrollToItem((now - 2).coerceAtLeast(0)) }
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("${total}건 중 ${done}건 저장됨", MSType.title1.tnum(), modifier = Modifier.weight(1f))
            Txt("${done * 100 / total}%", MSType.table.tnum(), c.textSecondary)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(MSShape.pill).background(c.surfaceSelectedMuted)) {
            Box(Modifier.fillMaxWidth(done.toFloat() / total).fillMaxHeight().background(c.accent, MSShape.pill))
        }
    }
    if (savingStage(true, progress.current) == 2) MSBannerText(Tone.Info, SAVING_SLOW)
    ListFrame(head = { Spacer(Modifier.width(CheckWidth)) }, last = "진행") {
        LazyColumn(Modifier.heightIn(max = ListHeight), list) {
            itemsIndexed(queue, key = { _, r -> r.request.id }) { i, row ->
                val saved = row.request.id in progress.saved
                RequestRow(i, row, rooms, false, null, mark = {
                    if (saved) Ic(Lucide.check, c.accent) else if (i == now) Spinner(c.accent) else Txt("–", MSType.table, c.textDisabled)
                }) {
                    // 앞을 지나갔는데 저장되지 않은 건은 그사이 새로운 중복이 생긴 것이다.
                    Cell(if (saved) "저장됨" else if (i == now) "저장 중" else if (i < now) "새로 생긴 중복이 있어 저장되지 않음" else "대기", strong = i == now, muted = i > now)
                }
            }
        }
    }
}

@Composable
internal fun ListFrame(head: @Composable RowScope.() -> Unit, last: String, first: String = "사용", body: @Composable () -> Unit) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(MSShape.lg).border(MSStroke.thin, c.line, MSShape.lg)) {
        HeadRow(Modifier.background(c.surfaceWindow), horizontalPadding = MSSpace.lg) {
            head()
            Head(first, Modifier.width(NameWidth))
            Head("구분", Modifier.width(KindWidth))
            Head("강의실", Modifier.width(RoomWidth))
            Head("일정", Modifier.width(WhenWidth))
            Head("횟수", Modifier.width(CountWidth), TextAlign.End)
            Head(last, Modifier.weight(1f))
        }
        body()
    }
}

@Composable
private fun RequestRow(
    index: Int, row: AiRow, rooms: List<ClassroomDTO>, selected: Boolean, onClick: (() -> Unit)?,
    mark: @Composable () -> Unit, second: (@Composable RowScope.() -> Unit)? = null, last: @Composable RowScope.() -> Unit,
) {
    val booking = row.request.booking
    UseRow(index, booking.name, kindOf(booking.type, booking.pending), row.facts(), rooms, selected, onClick, mark, second, last)
}

/**
 * 사용 하나의 줄. 요청과 등록된 사용의 표에서 함께 쓴다.
 * [second]가 있으면 두 줄 높이가 되고, 표시와 사용 이름은 두 줄의 가운데에, [second]는 이름 옆의 둘째 줄에 놓인다.
 */
@Composable
internal fun UseRow(
    index: Int, name: String, kind: Kind, facts: UseFacts, rooms: List<ClassroomDTO>, selected: Boolean, onClick: (() -> Unit)?,
    mark: @Composable () -> Unit, second: (@Composable RowScope.() -> Unit)? = null, last: @Composable RowScope.() -> Unit,
) {
    val height = if (second == null) RowHeight else RowHeight + PersonHeight
    Box(Modifier.fillMaxWidth().height(height)) {
        // 입력란에서 누른 Enter와 빈칸이 줄을 누른 것으로 처리되지 않게, 누르는 바탕을 내용과 겹쳐 따로 둔다.
        TableRow(index, selected, onClick, Modifier.semantics { contentDescription = name }, height = height) {}
        Row(Modifier.fillMaxSize().padding(horizontal = MSSpace.lg), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(CheckWidth)) { mark() }
            Txt(name, MSType.tableStrong, modifier = Modifier.width(NameWidth), maxLines = if (second == null) 1 else 2)
            Column(Modifier.weight(1f)) {
                Row(Modifier.height(RowHeight), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(KindWidth)) { MSTag(kind) }
                    val used = facts.uses.map { it.room }.distinct()
                    Cell(used.singleOrNull()?.let(rooms::nameOf) ?: "강의실 ${used.size}곳", Modifier.width(RoomWidth))
                    Cell(facts.whenText(), Modifier.width(WhenWidth))
                    Cell("${facts.uses.size}회", Modifier.width(CountWidth), align = TextAlign.End)
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically, content = last)
                }
                if (second != null) Row(Modifier.height(PersonHeight), verticalAlignment = Alignment.CenterVertically, content = second)
            }
        }
    }
}

/** 표의 일정 칸: 12월 23일 (수) 15:00–17:00 / 1월 5일–28일 · 화·목 10:00–12:00 / 12월 22일–29일 · 날짜마다 다름 */
private fun UseFacts.whenText(): String {
    if (uses.isEmpty()) return "—"
    val dates = uses.map { it.date }.distinct()
    val time = uses.map { timeRange(it.start, it.end) }.distinct().singleOrNull()
    if (dates.size == 1) return "${dates.single().label()} ${time ?: "시간 여러 개"}"
    val span = shortSpan(dates.first(), dates.last())
    if (time == null) return "$span · 날짜마다 다름"
    return if (weekly) "$span · ${dates.map { it.dayOfWeek }.distinct().sorted().joinToString("·") { dayName(it) }} $time" else "$span · $time"
}

@Composable
internal fun RowScope.CountTile(label: String, count: Int, selected: Boolean, color: Color, onClick: (() -> Unit)?) {
    val c = LocalPalette.current
    Column(
        Modifier.weight(1f).let { if (onClick == null) it.background(c.surface, MSShape.lg) else it.interactive(onClick, MSShape.lg, if (selected) c.surfaceSelectedMuted else c.surface, enabled = count > 0) }
            .border(if (selected) MSStroke.thick else MSStroke.thin, if (selected) c.accent else c.line, MSShape.lg).padding(horizontal = MSSpace.xl, vertical = MSSpace.ml),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xxs),
    ) {
        Txt(label, MSType.caption, c.textSecondary)
        Txt("${count}건", MSType.title2.tnum(), if (count == 0) c.textDisabled else color)
    }
}
