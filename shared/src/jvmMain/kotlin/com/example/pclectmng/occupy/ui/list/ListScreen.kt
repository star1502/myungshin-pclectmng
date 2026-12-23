package com.example.pclectmng.occupy.ui.list

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import com.example.pclectmng.occupy.ui.export.saveFile
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import java.nio.file.*

private fun AppState.writeUsageWorkbook(file: Path, ids: List<RoomUsageId>, month: LocalDate?) {
    val bytes = api.usageWorkbook(ids, month)
    saveFile(file) { Files.write(it, bytes) }
}

internal fun AppState.exportUsageWorkbook(file: Path, ids: List<RoomUsageId>, month: LocalDate?) =
    runLongWithToast(this, "Excel 저장 중…", "Excel ${ids.size}건 저장 완료", "Excel 저장 실패") { writeUsageWorkbook(file, ids, month) }

/** 사용 목록: 검색·유형 필터·일괄 선택 */
@Composable
fun ListScreen(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>) {
    val currPalette = LocalPalette.current
    val semesters = appState.screenData { semesters() } ?: return
    // 학기는 사이드바의 학기 선택과 같은 값을 쓴다(학기를 바꾸면 모든 화면이 그 학기 기준).
    val semesterId = appState.semesterId
    val classes = appState.view == View.Classes
    val month = if (appState.monthlyList) appState.day.let { LocalDate(it.year, it.month, 1) } else null
    // 다른 목록의 안내를 눌러 넘어왔으면 그 검색어로 시작한다.
    var query by remember(classes, semesterId) { mutableStateOf(appState.listSearch.also { appState.listSearch = "" }) }
    var kinds by remember(classes, semesterId) { mutableStateOf(setOf<Kind>()) }
    var onlyConflicts by remember(classes, semesterId) { mutableStateOf(false) }
    var onlyMoved by remember(classes, semesterId) { mutableStateOf(false) }
    var onlyCanceled by remember(classes, semesterId) { mutableStateOf(false) }
    var checked by remember(classes, semesterId, month, appState.revision) { mutableStateOf(setOf<RoomUsageId>()) }
    // 범위 선택(Shift)의 기준점. 현재 행은 상세 패널이 열린 행이다.
    var anchor by remember(classes, semesterId) { mutableStateOf<RangeAnchor?>(null) }

    // 횟수·상태·중복 수는 목록 범위나 데이터가 바뀔 때만 읽고, 입력 중에는 같은 행을 다시 거른다.
    val all = appState.screenData(semesterId, classes, month) { usageList(UsageListQuery(semesterId, classes, month)).all } ?: return
    val roomName = remember(rooms) { rooms.associate { it.id to it.name } }
    val filters = UsageListQuery(semesterId, classes, month, query, kinds, onlyConflicts, onlyMoved, onlyCanceled)
    val rows = remember(all, roomName, filters) { filters.filterRows(all, roomName) }
    val ids = rows.map { it.usage.id }
    val selection = remember(all, rows, checked) { CheckedUsages(all, rows, checked) }
    val visibleIds = selection.visibleIds
    val current = appState.peekWhat?.usageId
    // 필터·검색·기간을 바꿔 기준점이나 현재 행이 보이지 않게 되면 기준점을 버린다.
    // 필터·검색으로 보이지 않게 된 행은 선택에서 뺀다. 보이지 않는 행이 한꺼번에 처리되지 않게 한다.
    SideEffect {
        val a = anchor
        if (a != null && (a.id !in visibleIds || current != null && current !in visibleIds)) anchor = null
        if (selection.outside.isNotEmpty()) checked = checked - selection.outside
    }
    val selectedRows = selection.selectedRows
    val cancelable = selection.cancelable
    var confirming by remember(checked) { mutableStateOf(false) }
    val confirmable = selection.confirmable

    // Excel 저장: 머리 줄 ‘내보내기’는 보이는 행 전체, 선택 막대 ‘내보내기’는 선택한 행 중 보이는 것만
    fun exportExcel(target: List<UsageRowDTO>) {
        if (target.isEmpty()) {
            appState.toast = "내보낼 사용 없음"
            return
        }
        val targetIds = target.map { it.usage.id }
        exportFileWithToast(appState, appState.view.title, "xlsx", "Excel 저장 중…", "Excel ${targetIds.size}건 저장 완료", "Excel 저장 실패") {
            appState.writeUsageWorkbook(it, targetIds, month)
        }
    }
    val visibleChecked = selection.visibleChecked
    val exportVisible by rememberUpdatedState<() -> Unit>({ exportExcel(rows) })
    DisposableEffect(appState) {
        appState.listExport = { exportVisible() }
        onDispose { appState.listExport = null }
    }
    fun clearFilters() {
        query = ""
        kinds = emptySet()
        onlyConflicts = false
        onlyMoved = false
        onlyCanceled = false
    }

    /** 행을 누르거나 키를 누른 결과를 체크·기준점에 반영하고, 현재 행이 바뀌면 상세 패널도 그 행으로 옮긴다. */
    fun select(change: ListSelection.() -> ListSelection): ListSelection {
        val before = ListSelection(ids, checked, appState.peekWhat?.usageId, anchor)
        val after = before.change()
        checked = after.checked
        anchor = after.anchor
        if (after.current != before.current) appState.peekWhat = after.current?.let { PeekTarget(it) }
        return after
    }

    val listFocus = remember { FocusRequester() }
    var listFocused by remember { mutableStateOf(false) }
    // 위쪽 입력칸·단추보다 목록에 포커스가 더 나중에 있었는지. 그랬으면 상세 패널이나 대화상자가 닫힌 뒤 포커스가 목록으로 돌아온다.
    var listWasLast by remember { mutableStateOf(false) }
    // 목록에서 키보드로 행을 옮기는 중인지. 그동안 현재 행에 포커스 테두리를 그린다.
    var keyboardNav by remember { mutableStateOf(false) }
    // 행·체크 상자를 누를 때 함께 누르고 있던 키. 누르는 순간에 정해지고 클릭에서 쓰인다.
    var clickMode by remember { mutableStateOf(ClickMode.Plain) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    /** 목록에 포커스가 있을 때의 키(엑셀처럼). 대화상자가 떠 있으면 처리하지 않는다. Tab(포커스 이동)과 Esc(창 단축키)는 여기서 처리하지 않는다. */
    fun onListKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || appState.sheet != null || e.isAltPressed) return false
        val ctrl = e.isCtrlPressed || e.isMetaPressed
        val move = if (ctrl) null else when (e.key) {
            Key.DirectionUp -> RowMove.Up
            Key.DirectionDown -> RowMove.Down
            Key.MoveHome -> RowMove.First
            Key.MoveEnd -> RowMove.Last
            Key.PageUp -> RowMove.PageUp(listState.pageRows())
            Key.PageDown -> RowMove.PageDown(listState.pageRows())
            else -> null
        }
        when {
            move != null -> {
                val from = ids.indexOf(appState.peekWhat?.usageId)
                val to = ids.indexOf(select { move(move, extend = e.isShiftPressed) }.current)
                if (to >= 0) scope.launch {
                    // 한 화면씩 옮기면 목록도 같은 만큼 넘겨 현재 행이 화면의 같은 자리에 남게 한다.
                    if ((move is RowMove.PageUp || move is RowMove.PageDown) && from >= 0) {
                        listState.scrollToItem((listState.firstVisibleItemIndex + to - from).coerceAtLeast(0), listState.firstVisibleItemScrollOffset)
                    }
                    listState.reveal(to, density)
                }
            }
            e.key == Key.Spacebar && !ctrl && !e.isShiftPressed -> select { toggleCurrent() }
            e.key == Key.A && ctrl && !e.isShiftPressed -> select { checkAll() }
            else -> return false
        }
        keyboardNav = true
        return true
    }

    /** 머리: 제목·건수와 학기별|월별, 학기 선택 또는 그 달과 날짜 이동 */
    @Composable
    fun firstRow() {
        ScreenHeader(
            appState.view.title, "${all.size}건 중 ${rows.size}건 표시 중", titleModifier = Modifier.width(LSTitleWidth), verticalSpacing = MSSpace.sm, divider = false,
            trailing = { ScreenActions(appState) },
            controls = {
                MSSegmented(
                    listOf("학기별", "월별"),
                    if (month == null) 0 else 1,
                    {
                        appState.monthlyList = it == 1
                        appState.peekWhat = null
                    },
                )
                if (month != null) {
                    Txt("${month.year}년 ${month.month.number}월", MSType.tableStrong)
                    TimetableNav(appState)
                } else MSSelect(
                    semesters.firstOrNull { it.id == semesterId }?.let { semesterTitle(it.name) } ?: "학기 없음",
                    semesters.map { semesterTitle(it.name) },
                    {
                        appState.selectSemester(semesters[it])
                        checked = emptySet()
                    },
                    Modifier.width(LSSemesterSelectWidth),
                )
            },
        )
    }

    /** 검색과 필터: 찾기 칸, 유형 칩, 일시 변경·중복·취소 칩, 필터 지우기 */
    @Composable
    fun secondRow() {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md), itemVerticalAlignment = Alignment.CenterVertically, verticalArrangement = Arrangement.spacedBy(MSSpace.sm), horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            MSInput(query, { query = it }, Modifier.width(LSSearchWidth), placeholder = "목록에서 찾기", leading = Lucide.search)
            Spacer(Modifier.width(MSSpace.sm))
            (if (classes) listOf(Kind.Regular, Kind.Reserved) else listOf(Kind.Exam, Kind.NonRegular, Kind.External, Kind.Reserved, Kind.Block)).forEach { k ->
                MSChip(k.tag, k in kinds, { kinds = if (k in kinds) kinds - k else kinds + k })
            }
            Spacer(Modifier.width(MSSpace.sm))
            MSChip("일시 변경만", onlyMoved, { onlyMoved = !onlyMoved })
            MSButton("일시 변경 내역", { appState.sheet = Sheet.Changes(rows.filter { it.changes.isNotEmpty() }.map { it.usage.id }, month) }, size = BtnSize.Sm, enabled = rows.any { it.changes.isNotEmpty() }, tooltip = "현재 목록의 시간·강의실 변경 내역")
            MSChip("중복 있는 것만", onlyConflicts, { onlyConflicts = !onlyConflicts })
            MSChip(if (classes) "폐강된 수업만 보기" else "취소된 사용만 보기", onlyCanceled, { onlyCanceled = !onlyCanceled })
            Spacer(Modifier.weight(1f))
            MSButton("필터 지우기", ::clearFilters, kind = Btn.Plain, size = BtnSize.Sm)
        }
    }

    /** 체크한 행이 있을 때만: {n}건 선택, 선택 해제, 내보내기, 확정, 선택한 신청 처리 */
    @Composable
    fun thirdRow() {
        if (checked.isNotEmpty()) Row(
            Modifier.fillMaxWidth().height(48.dp).background(currPalette.surfaceSelectedMuted)
                .drawBehind { drawLine(currPalette.accent, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }.padding(horizontal = MSSpace.xl),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
        ) {
            Txt("${checked.size}건 선택", MSType.bodyStrong.copy(fontWeight = FontWeight.Bold).tnum())
            val notes = listOfNotNull((checked.size - cancelable.size).takeIf { it > 0 }?.let { if (classes) "폐강 ${it}건" else "취소 ${it}건" })
            if (notes.isNotEmpty()) Txt(notes.joinToString(" · "), MSType.table, currPalette.textSecondary)
            MSButton("선택 해제", { checked = emptySet() }, kind = Btn.Plain, size = BtnSize.Sm)
            Spacer(Modifier.weight(1f))
            MSButton("내보내기", { exportExcel(visibleChecked) }, size = BtnSize.Sm, icon = Lucide.download, enabled = visibleChecked.isNotEmpty(), tooltip = "선택한 행 중 보이는 것만 Excel로 저장")
            if (confirmable.isNotEmpty()) MSButton("확정 (${confirmable.size}건)", { confirming = true }, size = BtnSize.Sm)
            MSButton("선택한 신청 처리 (${selectedRows.size}건)", { appState.sheet = Sheet.BulkCancel(selectedRows.map { it.usage.id }) }, kind = Btn.DangerWeak, size = BtnSize.Sm, enabled = selectedRows.isNotEmpty())
        }
    }

    /**
     * 보이는 행이 없을 때의 안내. 위에서부터:
     *  1. 빈 화면: 목록에 사용이 하나도 없으면 ‘사용 등록’, 필터에 모두 걸러졌으면 ‘필터 지우기’
     *  2. 검색어가 있을 때만: 다른 목록이나 학기별 보기에 있는 건수의 단추
     */
    @Composable
    fun emptyState() {
        // 목록에 사용이 하나도 없는지(필터에 걸러진 것이 아니라)
        val noUsages = all.isEmpty()
        // 1. 빈 화면
        MSEmpty(
            if (noUsages) "해당 기간에 일정이 없습니다" else "조건에 해당하는 사용이 없음",
            if (noUsages) "‘사용 등록’ 버튼으로 첫 사용을 등록하세요." else "필터를 바꾸거나 ‘필터 지우기’를 눌러 주세요.",
            Modifier.fillMaxWidth(), icon = if (noUsages) Lucide.calendarRange else Lucide.search,
            actionLabel = if (noUsages) "사용 등록" else "필터 지우기",
            onAction = if (noUsages) ({ appState.sheet = Sheet.NewBooking }) else ::clearFilters,
        )
        // 2. 다른 곳의 건수: 검색어가 다른 목록이나 다른 달에만 있으면 그 건수를 알리고, 누르면 그쪽에서 같은 검색어로 찾는다.
        if (query.isNotBlank()) {
            val otherList = if (classes) View.List else View.Classes
            val inOther = appState.screenData(semesterId, !classes, month) { usageList(UsageListQuery(semesterId, !classes, month)).all }
                ?.let { UsageListQuery(semesterId, !classes, month, query).filterRows(it, roomName).size } ?: 0
            val inSemester = if (month == null) 0 else appState.screenData(semesterId, classes) { usageList(UsageListQuery(semesterId, classes)).all }
                ?.let { filters.copy(month = null).filterRows(it, roomName).size } ?: 0
            if (inOther > 0 || inSemester > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MSSpace.sm, Alignment.CenterHorizontally)) {
                if (inOther > 0) MSButton(
                    "‘${otherList.title}’에 ${inOther}건 있음",
                    {
                        appState.listSearch = query.trim()
                        appState.go(otherList)
                    },
                    size = BtnSize.Sm,
                )
                if (inSemester > 0) MSButton(
                    "학기별 보기에 ${inSemester}건 있음",
                    {
                        appState.monthlyList = false
                        appState.peekWhat = null
                    },
                    size = BtnSize.Sm,
                )
            }
        }
    }

    /**
     * 행 목록: 행마다 [ListScreenRowItem]. 키보드는 [onListKey]에서 처리한다.
     * 키보드로 행을 옮기는 중이면 현재 행에, 현재 행이 보이지 않으면 목록 전체에 포커스 테두리를 그린다.
     */
    @Composable
    fun rowList(modifier: Modifier) {
        val shownCurrent = current?.takeIf { it in visibleIds }
        // 행은 Tab으로 들르지 않는다. 목록 전체가 한 칸으로 포커스를 받고 ↑·↓로 행을 옮긴다.
        LazyColumn(
            modifier.keyboardNavTracking { keyboardNav = it }.pointerInput(Unit) {
                // 행·체크 상자의 클릭보다 먼저 실행된다. 함께 누른 키를 clickMode에 넣고 포커스를 목록으로 옮긴다.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type == PointerEventType.Press) {
                            val keys = e.keyboardModifiers
                            clickMode = ClickMode.of(shift = keys.isShiftPressed, ctrl = keys.isCtrlPressed || keys.isMetaPressed)
                            listFocus.tryFocus()
                        }
                    }
                }
            }.focusRequester(listFocus)
                .onFocusChanged {
                    listFocused = it.isFocused
                    if (it.isFocused) listWasLast = true
                }
                .onPreviewKeyEvent(::onListKey).focusable()
                // 키보드로 들어왔는데 현재 행이 없으면 목록 전체에 테두리를 그린다.
                .thenIf(keyboardNav && listFocused && shownCurrent == null) { border(MSStroke.thick, currPalette.accent) }
                .scrollFade(listState),
            listState,
        ) {
            itemsIndexed(rows, key = { _, r -> r.usage.id }) { i, r ->
                val usageDTO = r.usage
                val active = appState.peekWhat?.usageId == usageDTO.id
                ListScreenRowItem(
                    index = i,
                    row = r,
                    isChecked = usageDTO.id in checked,
                    active = active,
                    focusBorder = active && keyboardNav && listFocused,
                    viewType = appState.view,
                    roomName = roomName,
                    onClick = { select { click(usageDTO.id, clickMode) } },
                    onTick = { select { tick(usageDTO.id, clickMode) } },
                )
            }
        }
    }

    /** 아래 줄: 보이는 행의 건수·횟수와 유형별 건수 */
    @Composable
    fun footerRow() {
        Txt(usageSummary(rows), MSType.caption.tnum(), currPalette.textSecondary, Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md))
    }

    Column(Modifier.fillMaxSize().background(currPalette.surface).onFocusChanged { if (it.hasFocus && !listFocused) listWasLast = false }) {
        firstRow()
        Box(Modifier.tourTarget(appState, "list-filters")) { secondRow() }
        MSDivider(color = currPalette.line)
        thirdRow()
        ///////////////////////////////////////////////////
        // 머리 행
        val allVisibleChecked = rows.isNotEmpty() && rows.all { it.usage.id in checked }
        val someChecked = rows.any { it.usage.id in checked }
        HeadRow {
            // checkbox
            Box(Modifier.width(LSCheckboxWidth)) {
                MSCheckbox(if (allVisibleChecked) true else if (someChecked) null else false,
                    { checked = if (allVisibleChecked) checked - visibleIds else checked + visibleIds })
            }
            Head("유형", Modifier.width(LSTypeWidth))
            Head("사용 이름", Modifier.weight(LSUsageNameWidth))
            Head("사용자 · 부서", Modifier.weight(LSUserWidth))
            Head("강의실", Modifier.weight(LSRoomWidth))
            Head("일정", Modifier.weight(LSScheduleWidth))
            Head("기간", Modifier.width(LSPeriodWidth))
            Head("주말·공휴일", Modifier.width(LSRestDayWidth), TextAlign.Center)
            Head("인원", Modifier.width(LSHeadcountWidth), TextAlign.End)
            Head("상태", Modifier.width(LSStatusWidth))
        }
        if (rows.isEmpty()) emptyState()
        rowList(Modifier.weight(1f))
        // 상세 패널이나 대화상자가 닫히면 그 안에 있던 포커스는 사라진다. 목록에 포커스가 마지막으로 있었으면 목록으로 되돌린다.
        val peekOpen = appState.peekWhat != null
        val sheetOpen = appState.sheet != null
        LaunchedEffect(peekOpen, sheetOpen) {
            if (sheetOpen || !listWasLast || listFocused) return@LaunchedEffect
            withFrameNanos { }
            if (listFocused || appState.sheet != null) return@LaunchedEffect
            // 코드로 옮긴 포커스이므로 테두리를 그릴지는 그대로 둔다.
            val keep = keyboardNav
            listFocus.tryFocus()
            keyboardNav = keep
        }
        MSDivider(color = currPalette.line)
        footerRow()
    }
    if (confirming) MSConfirmDialog(
        title = "예약 ${confirmable.size}건을 확정하시겠습니까?", confirmLabel = "확정 확인", cancelLabel = "닫기", onDismiss = { confirming = false },
        onConfirm = { appState.write("예약 ${confirmable.size}건 확정 완료", then = { confirming = false }) { confirmUsages(confirmable.map { it.usage.id }) } },
    ) { ListBox { confirmable.forEach { Txt(it.usage.usageName, MSType.table) } } }
}

internal fun usageSummary(rows: List<UsageRowDTO>): String {
    val counts = rows.groupingBy { it.kind }.eachCount()
    val totals = Kind.entries.filter { it in counts }.joinToString("   ") { "${it.tag} ${counts[it]}" }
    return "${rows.size}건 · ${rows.sumOf { it.count }}회   $totals"
}

/** 일정 칸: 규칙이 하나면 그 규칙, 같은 시간이면 요일을 묶고, 아니면 개수 */
fun scheduleLabel(rules: List<RoomOccupancyDTO>): String {
    if (rules.isEmpty()) return "—"
    if (rules.size == 1) return rules.single().ruleLabel()
    val sameTime = rules.map { it.startTime to it.endTime }.distinct().singleOrNull()
    return if (sameTime != null && rules.all { it.startDate != it.endDate }) "${weekly(rules.flatMap { it.days }.distinct())} ${timeRange(sameTime.first, sameTime.second)}"
    else "일정 ${rules.size}개"
}

/** 한 화면에 다 보이는 행 수(PageUp·PageDown으로 옮기는 행 수). 적어도 1이다. */
private fun LazyListState.pageRows(): Int =
    layoutInfo.let { info -> info.visibleItemsInfo.count { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset } }.coerceAtLeast(1)

/** [index]번 행이 보이도록, 흐려지는 끝([scrollFade])에 걸리지 않을 만큼만 스크롤한다. 이미 또렷하게 보이면 그대로다. */
private suspend fun LazyListState.reveal(index: Int, density: Density) {
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val margin = density.fadeHeight((info.viewportEndOffset - info.viewportStartOffset).toFloat())
    val above = item.offset - margin - info.viewportStartOffset
    val below = item.offset + item.size + margin - info.viewportEndOffset
    when {
        above < 0 -> scrollBy(above)
        below > 0 -> scrollBy(below)
    }
}