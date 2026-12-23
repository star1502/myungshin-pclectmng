package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import kotlinx.datetime.LocalTime

// ---------------------------------------------------------------------------
//  표시
// ---------------------------------------------------------------------------

enum class Badge { Warning, Neutral, Muted, Danger, Info }

@Composable
fun MSBadge(text: String, style: Badge, icon: ImageVector? = null, count: Boolean = false) {
    val c = LocalPalette.current
    val (bg, fg, line) = when (style) {
        Badge.Warning -> Triple(c.warning, c.onWarning, Color.Transparent)
        Badge.Neutral -> Triple(c.surface, c.textSecondary, c.lineStrong)
        Badge.Muted -> Triple(c.surfaceWindow, c.textSecondary, c.line)
        Badge.Danger -> Triple(c.surface, c.danger, c.danger)
        Badge.Info -> Triple(c.surfaceSelectedMuted, c.textLink, c.accent)
    }
    val shape = if (count) MSShape.pill else MSShape.sm
    Row(
        Modifier.height(if (count) 18.dp else 20.dp).widthIn(min = if (count) 18.dp else 0.dp)
            .clip(shape).background(bg).border(MSStroke.thin, line, shape)
            .padding(horizontal = if (count) 5.dp else MSSpace.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Ic(icon, fg, size = 12.dp)
        Txt(
            text,
            MSType.caption.copy(fontSize = if (count) 11.sp else 12.sp, lineHeight = if (count) 14.sp else 16.sp, fontWeight = FontWeight.SemiBold).tnum(),
            fg, maxLines = 1,
        )
    }
}

enum class Tone { Info, Warning, Danger }

@Composable
fun MSBanner(tone: Tone, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    val (bg, line, icon) = when (tone) {
        Tone.Info -> Triple(c.surfaceSelectedMuted, c.accent, c.textLink)
        Tone.Warning -> Triple(c.warningTint, c.warningStrong, c.warningStrong)
        Tone.Danger -> Triple(c.dangerTint, c.danger, c.danger)
    }
    Row(
        modifier.fillMaxWidth().clip(MSShape.lg).background(bg).border(MSStroke.thin, line, MSShape.lg)
            .padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic(if (tone == Tone.Info) Lucide.info else Lucide.triangleAlert, icon, size = 16.dp)
        content()
    }
}

@Composable
fun MSBannerText(tone: Tone, text: String, modifier: Modifier = Modifier) {
    MSBanner(tone, modifier) { Txt(text, MSType.table, modifier = Modifier.weight(1f)) }
}

/** 설명 목록 한 줄(cr-dl) */
@Composable
fun DlRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    DlRow(label) { Txt(value, MSType.table.tnum(), valueColor) }
}

@Composable
fun DlRow(label: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.Top) {
        Txt(label, MSType.table.copy(lineHeight = 20.sp), LocalPalette.current.textSecondary, Modifier.width(84.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun MSPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPalette.current
    Column(modifier.clip(MSShape.lg).background(c.surface).border(MSStroke.thin, c.line, MSShape.lg), content = content)
}

/**
 * 대화상자 안에서 여러 건을 늘어놓는 상자(디자인 ‘대화상자 모음’의 목록 칸): 옅은 바탕, 둥근 모서리.
 * 신청 이름, 겹친 날짜, 지울 기록처럼 한 줄에 한 건씩 적는 목록을 본문 문장과 떼어 놓는다.
 */
@Composable
fun ListBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPalette.current
    Column(
        modifier.fillMaxWidth().clip(MSShape.lg).background(c.surfaceWindow).padding(horizontal = MSSpace.lg, vertical = MSSpace.md),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xxs), content = content,
    )
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Txt(text, MSType.title3)
        if (trailing != null) Txt(trailing, MSType.table, LocalPalette.current.textSecondary)
    }
}

@Composable
fun MSEmpty(
    title: String, description: String, modifier: Modifier = Modifier,
    icon: ImageVector? = Lucide.calendarRange, actionLabel: String? = null, onAction: (() -> Unit)? = null,
) {
    val c = LocalPalette.current
    Column(
        modifier.padding(horizontal = MSSpace.xxxl, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        if (icon != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(c.surfaceWindow).border(MSStroke.thin, c.line, CircleShape), contentAlignment = Alignment.Center) {
                Ic(icon, c.textSecondary, size = 20.dp)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt(title, MSType.title3, align = TextAlign.Center)
            Txt(description, MSType.table, c.textSecondary, Modifier.widthIn(max = 360.dp), align = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) Box(Modifier.padding(top = MSSpace.xs)) {
            MSButton(actionLabel, onAction, kind = Btn.Primary, icon = Lucide.plus)
        }
    }
}

@Composable
fun Head(text: String, modifier: Modifier, align: TextAlign = TextAlign.Start) {
    Txt(text, MSType.caption.copy(fontWeight = FontWeight.SemiBold), LocalPalette.current.textSecondary, modifier, 1, align = align)
}

@Composable
fun ConflictCard(title: String, suppressed: Boolean = false, content: @Composable () -> Unit) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Column(Modifier.fillMaxWidth().background(c.surface, shape).border(MSStroke.thin, if (suppressed) c.line else c.warningStrong, shape)) {
        Row(
            Modifier.fillMaxWidth().background(if (suppressed) c.surfaceWindow else c.warningTint, RoundedCornerShape(topStart = MSRadius.lg, topEnd = MSRadius.lg))
                .padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically,
        ) {
            Ic(Lucide.triangleAlert, if (suppressed) c.textSecondary else c.warningStrong)
            Txt(title, MSType.bodyStrong, modifier = Modifier.weight(1f))
        }
        Column(Modifier.padding(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) { content() }
    }
}

// ---------------------------------------------------------------------------
//  공통 틀: 머리 + 목록 | 상세
// ---------------------------------------------------------------------------

/**
 * 화면 머리 줄(cr-toolbar). 창 맨 위에 놓인다(경로 막대 없음). 왼쪽부터 [leading], 제목, [controls], 오른쪽 끝에 [trailing].
 * 화면마다의 내보내기·사용 등록 버튼은 [trailing]의 맨 끝에 둔다(ui.ScreenActions).
 */
@Composable
fun ScreenHeader(
    title: String, subtitle: String? = null, inlineSubtitle: String? = null, titleModifier: Modifier = Modifier,
    horizontalSpacing: Dp = if (inlineSubtitle != null) MSSpace.md else MSSpace.lg,
    verticalSpacing: Dp = MSSpace.md, divider: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    controls: @Composable () -> Unit = {}, trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = LocalPalette.current
    val pad = Modifier.fillMaxWidth().padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.lg, bottom = MSSpace.lg)
    if (inlineSubtitle != null) {
        Row(pad, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)) {
            leading?.invoke()
            Txt(title, MSType.title1)
            Txt(inlineSubtitle, MSType.table, c.textSecondary, Modifier.weight(1f).padding(start = MSSpace.xs))
            controls()
            trailing?.invoke(this)
        }
    } else {
        FlowRow(pad, horizontalArrangement = Arrangement.spacedBy(horizontalSpacing), verticalArrangement = Arrangement.spacedBy(verticalSpacing), itemVerticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            if (subtitle != null) Column(titleModifier) {
                Txt(title, MSType.title1, maxLines = 1)
                Txt(subtitle, MSType.caption, c.textSecondary, maxLines = 1)
            } else Txt(title, MSType.title1, modifier = titleModifier)
            controls()
            if (trailing != null) {
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(horizontalSpacing), verticalAlignment = Alignment.CenterVertically, content = trailing)
            }
        }
    }
    if (divider) MSDivider(color = c.line)
}

fun Modifier.leftLine(color: Color): Modifier = drawBehind { drawLine(color, Offset(0f, 0f), Offset(0f, size.height), 1f) }


/** 목록 한 줄. [onClick]이 null이면 고를 수 없는 줄이라 마우스를 올려도 색이 바뀌지 않는다. */
@Composable
fun TableRow(
    index: Int = 0, selected: Boolean = false, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier,
    height: Dp = TableRowHeight, horizontalPadding: Dp = MSSpace.xxxl,
    focusable: Boolean = true, focusBorder: Boolean = false, divider: Boolean = true,
    backgroundColor: Color? = null, content: @Composable RowScope.() -> Unit,
) {
    val c = LocalPalette.current
    // 배경색: 선택/홀수번쨰/짝수번째
    val bg = backgroundColor ?: if (selected) c.surfaceSelectedMuted else if (index % 2 == 1) c.surfaceRowAlt else c.surface
    Row(
        modifier.fillMaxWidth().height(height)
            .interactive(onClick, RectangleShape, bg, focusable = focusable)
            .thenIf(focusBorder) { border(MSStroke.thick, c.accent) }
            .thenIf(divider) { drawBehind { drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) } }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), content = content,
    )
}

@Composable
fun Cell(text: String, modifier: Modifier = Modifier, strong: Boolean = false, align: TextAlign = TextAlign.Start, muted: Boolean = false) {
    val c = LocalPalette.current
    Txt(text, (if (strong) MSType.tableStrong else MSType.table).tnum(), if (muted) c.textSecondary else c.text, modifier, 1, align = align)
}

@Composable
fun GroupBand(text: String, modifier: Modifier = Modifier, horizontalPadding: Dp = MSSpace.xl, style: TextStyle = MSType.tableStrong) {
    val c = LocalPalette.current
    Txt(text, style, c.textSecondary, modifier.fillMaxWidth().background(c.surfaceWindow).padding(horizontal = horizontalPadding, vertical = MSSpace.sm))
}

@Composable
fun MasterDetailSplit(
    modifier: Modifier = Modifier, listWidth: Dp? = null, detailWidth: Dp? = null, showDetail: Boolean = true,
    listBackground: Color = Color.Unspecified, listModifier: Modifier = Modifier,
    listArrangement: Arrangement.Vertical = Arrangement.Top,
    list: @Composable ColumnScope.() -> Unit, detail: @Composable BoxScope.() -> Unit,
) {
    val c = LocalPalette.current
    Row(modifier) {
        Column(
            Modifier.then(if (listWidth != null) Modifier.width(listWidth) else Modifier.weight(1f)).fillMaxHeight()
                .thenIf(listBackground != Color.Unspecified) { background(listBackground) }.then(listModifier),
            verticalArrangement = listArrangement, content = list,
        )
        if (showDetail) Box(Modifier.then(if (detailWidth != null) Modifier.width(detailWidth) else Modifier.weight(1f)).fillMaxHeight().leftLine(c.line), content = detail)
    }
}

@Composable
fun DetailFooter(
    dirty: Int, onRevert: () -> Unit, onSave: () -> Unit, saveLabel: String = "저장",
    canSave: Boolean = dirty > 0, lead: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalPalette.current
    MSDivider()
    Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xl, vertical = MSSpace.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        lead()
        Spacer(Modifier.weight(1f))
        if (dirty > 0) {
            HelpText("저장하지 않은 변경 ${dirty}개가 있습니다.", c.warningText, Lucide.circleAlert)
            MSButton("되돌리기", onRevert)
        }
        MSButton(saveLabel, onSave, kind = Btn.Primary, enabled = canSave)
    }
}

@Composable
fun UsageMetaRows(
    usage: RoomUsageDTO, rule: RoomOccupancyDTO? = null, room: ClassroomDTO? = null,
    showHeadcountDetail: Boolean = false, showAppliedAndMemo: Boolean = false,
) {
    val c = LocalPalette.current
    DlRow("사용자", listOfNotNull(usage.userName, usage.department).joinToString(" · "))
    usage.applicantName?.let { DlRow("신청서 작성자", it) }
    DlRow("연락처", phone(usage.userContact))
    if (showHeadcountDetail) DlRow("인원") {
        val assigned = rule?.headcount
        val need = assigned ?: usage.headcount
        val over = room != null && need != null && need > room.usableSeats
        Txt(
            (usage.headcount?.let { "${it}명" } ?: "미기재") + (assigned?.let { " (이 강의실 ${it}명)" } ?: "") + (room?.let { " / 정원 ${it.seatsLabel}" } ?: ""),
            MSType.table.tnum(), if (over) c.warningText else c.text,
        )
    } else DlRow("인원", (rule?.headcount ?: usage.headcount)?.let { "${it}명" } ?: "미기재")
    if (showAppliedAndMemo) {
        room?.note?.let { DlRow("운영 메모", it) }
        DlRow("신청일", usage.appliedOn.label())
        usage.memo?.let { DlRow("메모", it) }
    }
}

/** 중복 사유를 입력할 때 고를 수 있는 예시. 여러 쌍에 한꺼번에 입력할 때와 한 쌍에 입력할 때 같은 목록을 쓴다. */
val SuppressReasonPresets = listOf("정규수업 우선", "합반 수업", "시험기간 미사용", "조기 종강")

@Composable
fun SuppressReasonInput(
    reason: String, onReason: (String) -> Unit, placeholder: String = "중복 사유",
    modifier: Modifier = Modifier, inputModifier: Modifier = Modifier, showPresets: Boolean = true,
    spacing: Dp = MSSpace.sm, action: (@Composable () -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        if (showPresets) FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            SuppressReasonPresets.forEach { preset -> MSChip(preset, reason == preset, { onReason(if (reason == preset) "" else preset) }) }
        }
        if (action != null) Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            MSInput(reason, onReason, inputModifier.weight(1f), placeholder = placeholder)
            action()
        } else MSInput(reason, onReason, inputModifier.fillMaxWidth(), placeholder = placeholder)
    }
}

/**
 * 중복 사유를 입력하는 창. 상세 패널, 중복 화면의 처리 방법, 여러 쌍 고르기에서 같은 창을 쓴다.
 * [subtitle]에는 사유를 입력할 중복(두 사용의 이름과 날짜, 또는 고른 쌍 수와 횟수)을 적는다. [count]는 사유를 입력할 쌍 수다.
 * 사유가 비었을 때 확인을 누르면 빨간 안내가 나온다. 입력한 사유가 있으면 닫을 때 버릴지 묻는다.
 */
@Composable
fun SuppressReasonDialog(appState: com.example.pclectmng.occupy.ui.AppState, subtitle: String, count: Int = 1, onClose: () -> Unit, save: (String) -> Unit) {
    val c = LocalPalette.current
    var reason by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    MSConfirmDialog(
        if (count > 1) "고른 중복 ${count}쌍의 사유를 입력하세요" else "중복 사유를 입력하세요", subtitle,
        confirmLabel = if (count > 1) "${count}쌍에 사유 입력" else "사유 입력", cancelLabel = "닫기", spacerBeforeButtons = true, width = 560.dp,
        onDismiss = { appState.guardDiscard(reason.isNotBlank()) { onClose() } },
        onConfirm = {
            attempted = true
            if (reason.isNotBlank()) save(reason.trim())
        },
    ) {
        SuppressReasonInput(reason, { reason = it }, placeholder = "사유 (예: 합반 수업으로 두 수업이 같은 강의실 사용)", spacing = MSSpace.md)
        if (attempted && reason.isBlank()) HelpText("중복 사유를 입력하세요.", c.danger, Lucide.circleAlert)
        else HelpText("사유를 입력하면 ‘사유 있는 중복’으로 옮겨지고, 같은 두 일정이 다시 겹쳐도 경고하지 않습니다.", c.textSecondary, Lucide.info)
    }
}

@Composable
fun ExpandableConflictCard(
    title: String, conflicts: List<ConflictDTO>, resetKey: Any?, suppressed: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
) = ConflictCard(title, suppressed) {
    var all by remember(resetKey) { mutableStateOf(false) }
    val lines = conflicts.sortedBy { it.date }
    val more = lines.size - 3
    (if (all || more < 2) lines else lines.take(3)).forEach { cf ->
        Txt("${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}", MSType.table.tnum())
    }
    if (!all && more >= 2) MSButton("나머지 ${more}회 보기", { all = true }, kind = Btn.Plain, size = BtnSize.Sm)
    footer?.invoke()
}

/**
 * 겹치는 일정을 한 줄씩 적는다: 날짜 · 강의실 · 상대 신청 이름 · 두 일정의 시간. 상대 신청의 번호는 [otherId]에서 정해진다.
 * 상대 신청 이름은 [extra]와 같은 조회에서 함께 읽힌다. 반환값은 [extra]의 값이다(아직 읽지 못했거나 읽기에 실패했으면 null).
 */
@Composable
internal fun <T> ConflictLines(
    appState: AppState, conflicts: List<ConflictDTO>, rooms: List<ClassroomDTO>,
    otherId: (ConflictDTO) -> RoomUsageId, extra: OccupyApi.() -> T,
): T? {
    val c = LocalPalette.current
    val names = appState.rememberApiRead(conflicts) {
        val more = extra()
        conflicts.map(otherId).distinct().associateWith { findUsage(it)?.usageName } to more
    }
    names.error?.let {
        HelpText(it.message.orEmpty(), c.danger, Lucide.circleAlert)
        MSButton("다시 확인", names.retry)
    }
    if (conflicts.isNotEmpty()) ListBox {
        conflicts.forEach { item ->
            Txt(
                "${item.date.label()} · ${rooms.find { it.id == item.classroomId }?.name} · ${names.value?.first?.get(otherId(item)).orEmpty()} · " +
                    "${timeRange(item.startTime1, item.endTime1)} / ${timeRange(item.startTime2, item.endTime2)}",
                MSType.table,
            )
        }
    }
    return names.value?.second
}

class HorizontalAxis(val start: Float, val end: Float, val width: Dp) {
    private val span = (end - start).coerceAtLeast(1e-6f)
    fun x(value: Float): Dp = width * ((value - start) / span)
    fun widthOf(from: Float, to: Float): Dp = x(to) - x(from)
    fun x(time: LocalTime): Dp = x(time.toSecondOfDay() / 3600f)
    fun widthOf(from: LocalTime, to: LocalTime): Dp = widthOf(from.toSecondOfDay() / 3600f, to.toSecondOfDay() / 3600f)
}

@Composable
fun HorizontalTimeAxis(
    hours: IntRange, modifier: Modifier = Modifier, showLabels: Boolean = true, includeEndLine: Boolean = !showLabels,
    underlay: @Composable BoxScope.(HorizontalAxis) -> Unit = {}, content: @Composable BoxScope.(HorizontalAxis) -> Unit,
) {
    val c = LocalPalette.current
    BoxWithConstraints(modifier) {
        val axis = HorizontalAxis(hours.first.toFloat(), hours.last.toFloat(), maxWidth)
        underlay(axis)
        for (h in hours.first..(if (includeEndLine) hours.last else hours.last - 1)) {
            val hx = axis.x(h.toFloat())
            Box(Modifier.offset(x = hx).width(1.dp).fillMaxHeight().background(c.lineSubtle))
            if (showLabels) Txt("%02d:00".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = hx + 4.dp))
        }
        content(axis)
    }
}

@Composable
fun TimelineBar(x: Dp, y: Dp, width: Dp, height: Dp, label: String, filled: Boolean) {
    val c = LocalPalette.current
    Box(
        Modifier.offset(x = x, y = y).width(width).height(height)
            .background(if (filled) c.accent else c.surfaceSelectedMuted, MSShape.sm)
            .border(MSStroke.thin, if (filled) c.accent else c.lineStrong, MSShape.sm).padding(horizontal = MSSpace.sm),
        contentAlignment = Alignment.CenterStart,
    ) { Txt(label, MSType.caption, if (filled) c.textOnAccent else c.text, maxLines = 1) }
}

fun <T> packLanes(items: List<T>, startOf: (T) -> Int, endOf: (T) -> Int): List<List<Pair<T, Int>>> {
    val result = mutableListOf<List<Pair<T, Int>>>()
    val cluster = mutableListOf<Pair<T, Int>>()
    val laneEnds = mutableListOf<Int>()
    var clusterEnd: Int? = null
    fun flush() {
        if (cluster.isNotEmpty()) result += cluster.toList()
        cluster.clear()
        laneEnds.clear()
    }
    for (item in items) {
        val start = startOf(item)
        val end = endOf(item)
        if (clusterEnd != null && start >= clusterEnd) flush()
        var lane = laneEnds.indexOfFirst { it <= start }
        if (lane == -1) {
            lane = laneEnds.size
            laneEnds += end
        } else laneEnds[lane] = end
        cluster += item to lane
        clusterEnd = if (cluster.size == 1) end else maxOf(clusterEnd!!, end)
    }
    flush()
    return result
}
