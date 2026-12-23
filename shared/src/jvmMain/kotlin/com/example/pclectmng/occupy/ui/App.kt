package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.ui.tour.tourTarget
import com.example.pclectmng.occupy.ui.tour.TourOverlay
import androidx.compose.foundation.*
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.booking.BookingSheet
import com.example.pclectmng.occupy.ui.common.*
import com.example.pclectmng.occupy.ui.conflicts.ConflictsScreen
import com.example.pclectmng.occupy.ui.edit.*
import com.example.pclectmng.occupy.ui.export.ExportSheet
import com.example.pclectmng.occupy.ui.find.FindScreen
import com.example.pclectmng.occupy.ui.list.ListScreen
import com.example.pclectmng.occupy.ui.mcp.AiRegisteredDialog
import com.example.pclectmng.occupy.ui.mcp.AiRequestDialog
import com.example.pclectmng.occupy.ui.mcp.McpScreen
import com.example.pclectmng.occupy.ui.overview.OverviewScreen
import com.example.pclectmng.occupy.ui.peek.*
import com.example.pclectmng.occupy.ui.settings.SettingsScreen
import com.example.pclectmng.occupy.ui.settings.SettingsTabs
import com.example.pclectmng.occupy.ui.settings.about.AboutScreen
import com.example.pclectmng.occupy.ui.start.StartScreen
import com.example.pclectmng.occupy.ui.week.WeekScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.file.Path

/**
 * 앱 화면의 뿌리. 파일이 열려 있지 않으면 시작 화면, 열려 있으면 사이드바 + 본문 + 사이드 피크.
 * [onOpen]은 파일을 열어 달라는 요청이다(main에서 [AppState]를 바꿔 끼운다).
 * [onCreate]는 새 파일을 만들어 열어 달라는 요청이다. 없는 파일은 이 요청으로만 만들어진다.
 */
@Composable
fun App(state: AppState?, onOpen: (Path) -> Unit, openError: String? = null, onCreate: (Path) -> Unit = onOpen) {
    CompositionLocalProvider(LocalPalette provides ScreenPalette) {
        if (state == null) StartScreen(onOpen, onCreate, openError) else key(state) { MainWindow(state, onOpen, onCreate) }
    }
}

/**
 * 창 폭에 따른 구조. 1280 이상: 사이드바 펼침·피크가 본문을 밀어냄 / 960~1279: 접힘·피크 겹침 / 720~959: 하루 보기
 * 뒤에서부터 겹쳐 그려지는 순서:
 *  1. 사이드바(접혔으면 내비게이션 레일) | 본문 | 넓은 창이면 본문 옆의 사이드 피크
 *  2. 넓지 않은 창의 사이드 피크: 본문 위에 겹친다.
 *  3. 고정되지 않은 사이드바를 펼쳤을 때: 어두운 막 위의 사이드바
 *  4. 열린 창([SheetDialogs])
 *  5. 토스트([ToastOverlay])
 *  6. 오류 창([ErrorDialogs])
 */
@Composable
fun MainWindow(appState: AppState, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit = onOpen) {
    val c = LocalPalette.current
    // MCP 서버는 다른 프로세스라서 1초마다 등록 요청과 기록을 확인한다. 조회에 실패한 화면에서도 계속 확인한다.
    LaunchedEffect(appState) {
        while (true) {
            delay(1_000)
            appState.receiveMcp(withContext(Dispatchers.IO) { appState.inbox.pollMcp() })
        }
    }
    val (rooms, found, holidays) = appState.screenData { Triple(classrooms(), conflicts() to semesters(), holidays().associate { it.date to it.name }) } ?: return
    val (conflicts, semesters) = found
    // 사이드바의 건수 배지와 중복 화면에는 선택된 학기(개강일~방학 종료일)의 중복만 넣는다.
    val semester = semesters.firstOrNull { it.id == appState.semesterId }
    val semesterConflicts = conflicts.filter { semester != null && it.date in semester.wholePeriod }
    // 팝업은 어디서 열든 창 전체를 덮도록 맨 바깥에서 그린다(ModalLayers).
    val modalHost = remember(appState) { ModalHost() }
    CompositionLocalProvider(LocalHolidays provides holidays, LocalDayLimit provides appState.dayLimit(semesters), LocalModalHost provides modalHost) {
        BoxWithConstraints(Modifier.fillMaxSize().background(c.surface)) {
            val wide = maxWidth >= 1280.dp
            val compact = maxWidth < 960.dp
            // 사이드바가 본문 옆에 고정되어 있는지
            val pinned = wide && !appState.sidebarCollapsed
            SideEffect { appState.compact = compact }
            // 1. 사이드바 | 본문 | 사이드 피크. 경로 막대는 없고, 화면마다 맨 위의 머리 줄에 내보내기·사용 등록 버튼이 있다([ScreenActions]).
            Row(Modifier.fillMaxSize()) {
                if (pinned) Sidebar(appState, rooms, semesterConflicts, onOpen, onCreate) { appState.toggleSidebar(true) } else NavigationRail(appState, wide)
                Box(Modifier.weight(1f).fillMaxHeight()) { Body(appState, rooms, conflicts, semesterConflicts, compact) }
                if (wide && appState.peekWhat != null) Peek(appState, rooms, Modifier.width(PeekWidth).fillMaxHeight())
            }
            // 2. 오른쪽에 겹치는 사이드 피크. 하루 보기에서는 본문을 모두 덮는다.
            if (!wide && appState.peekWhat != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Peek(appState, rooms, if (compact) Modifier.fillMaxSize() else Modifier.width(PeekWidth).fillMaxHeight())
            }
            // 3. 겹쳐 펼친 사이드바. 어두운 막을 누르면 닫힌다.
            if (!pinned && appState.sidebarOverlay) Box(
                Modifier.fillMaxSize().background(c.scrim).clickable(remember { MutableInteractionSource() }, null) { appState.sidebarOverlay = false },
            ) { Sidebar(appState, rooms, semesterConflicts, onOpen, onCreate) { appState.sidebarOverlay = false } }

            // 여기가 앱 메인 화면 나오는 곳
            SheetDialogs(appState, rooms)
            // 입력하던 내용을 버릴지 묻는 창(열린 창 위에 뜬다)
            DiscardPrompt(appState)
            // 에러 창
            ErrorDialogs(appState)
            // 위의 창들과 화면 안에서 연 팝업을 모두 여기서 창 전체에 그린다.
            ModalLayers(modalHost)
            // 토스트 메시지 나올 때(팝업 위에 오버레이)
            ToastOverlay(appState)
            // 화면 안내(맨 위). 처음 열 때 한 번 저절로 뜨고(openLocalApp), 프로그램 정보에서 다시 볼 수 있다.
            TourOverlay(appState)
        }
    }
}

/** 4. 열린 창: [AppState.sheet]에 따라 확인 창, 사용 등록, 내보내기, 일정 변경, 취소, 되살리기 등 하나가 뜬다. */
@Composable
private fun SheetDialogs(appState: AppState, rooms: List<ClassroomDTO>) {
    when (val sheet = appState.sheet) {
        is Sheet.Confirm -> MSConfirmDialog(
            sheet.title,
            sheet.detail,
            onDismiss = { appState.sheet = null },
            onConfirm = {
                appState.sheet = null
                sheet.action()
            },
        )
        Sheet.NewBooking -> BookingSheet(appState, rooms)
        is Sheet.NewBookingAt -> BookingSheet(appState, rooms, slot = sheet)
        Sheet.Export -> ExportSheet(appState, rooms)
        is Sheet.AiRequests -> AiRequestDialog(appState, sheet.approval, rooms)
        is Sheet.AiRegistered -> AiRegisteredDialog(appState, sheet, rooms)
        is Sheet.Edit -> EditDialog(appState, sheet.target, rooms)
        is Sheet.EditInfo -> UsageInfoDialog(appState, sheet.usageId, rooms)
        is Sheet.Changes -> ChangeHistoryDialog(appState, rooms, sheet)
        is Sheet.Cancel -> CancelDialog(appState, sheet.target)
        is Sheet.BulkCancel -> BulkCancelDialog(appState, sheet.usageIds)
        is Sheet.RestoreUsage -> RestoreUsageDialog(appState, sheet.usageId, rooms)
        is Sheet.RestoreCanceled -> RestoreCanceledDialog(appState, sheet, rooms)
        null -> Unit
    }
}

/**
 * 입력하던 내용을 버릴지 묻는 창. 창을 닫거나(Esc·닫기) 설정의 고치던 양식에서 다른 곳으로 옮길 때 입력한 내용이 있으면 뜬다.
 * ‘아니요’가 기본 단추라 Enter·Esc는 창을 그대로 둔다.
 */
@Composable
private fun DiscardPrompt(appState: AppState) {
    val (question, action) = appState.discardPrompt ?: return
    MSDialog("입력하던 내용이 삭제됩니다.", question, warning = true, footer = {
        MSButton("예", {
            appState.discardPrompt = null
            action()
        })
        MSButton("아니요", { appState.discardPrompt = null }, kind = Btn.Primary)
    })
}

/** 5. 토스트: 화면 아래 가운데에 뜨고, 6초 뒤 사라진다. 새 문구로 바뀌면 그때부터 다시 6초다. */
@Composable
private fun ToastOverlay(appState: AppState) {
    appState.toast?.let { message ->
        LaunchedEffect(message) {
            delay(6_000)
            appState.toast = null
        }
        Box(Modifier.fillMaxSize().padding(bottom = MSSpace.xxxl), contentAlignment = Alignment.BottomCenter) {
            if (appState.toastUndoable) MSToast(message, "되돌리기 (Ctrl+Z)") {
                appState.toast = null
                appState.undo()
            } else MSToast(message)
        }
    }
}

/** 6. 오류 창: 데이터 로딩 실패, 변경 내용 저장 실패. 둘 다 있으면 둘 다 뜬다. ‘닫기’를 누르면 그 오류가 지워진다. */
@Composable
private fun ErrorDialogs(appState: AppState) {
    listOfNotNull(
        appState.readError?.let { Triple("데이터 로딩 실패", it) { appState.readError = null } },
        appState.error?.let { Triple("변경 내용이 저장되지 않음", it) { appState.error = null } },
    ).forEach { (title, message, clear) -> MSConfirmDialog(title, message, cancelLabel = "닫기", onDismiss = clear) }
}

@Composable
private fun Body(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>, semesterConflicts: List<ConflictDTO>, compact: Boolean) = when (appState.view) {
    View.Week -> WeekScreen(appState, rooms, compact)
    View.Overview -> OverviewScreen(appState, rooms)
    View.FindVacant -> FindScreen(appState, rooms)
    View.List, View.Classes -> ListScreen(appState, rooms, conflicts)
    View.Conflicts -> ConflictsScreen(appState, rooms, semesterConflicts)
    View.Mcp -> McpScreen(appState)
    View.Rooms, View.Programs, View.Semesters, View.Holidays -> SettingsScreen(appState, rooms)
    View.About -> AboutScreen(appState, rooms)
}

// ---------------------------------------------------------------------------
//  화면 머리 줄의 공통 버튼: 돌아가기, 내보내기, [＋ 사용 등록]
// ---------------------------------------------------------------------------

/**
 * 화면 머리 줄 오른쪽 끝의 공통 버튼(경로 막대에 있던 것). 왼쪽부터:
 *  1. 내보내기: 강의실별 시간표·전체 현황은 PDF·PNG로, 사용 목록·수업 목록은 Excel로. 다른 화면에는 없다.
 *  2. 사용 등록
 * 중복 화면에는 두지 않는다.
 */
@Composable
fun ScreenActions(appState: AppState) {
    // 내보내기 버튼은 화면마다 모양이 같고, 누르면 실행되는 일과 도움말만 다르다.
    @Composable
    fun exportButton(onClick: () -> Unit, tooltip: String) {
        MSButton("내보내기", onClick, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.download, tooltip = tooltip)
    }
    // 1. 내보내기: 시간표는 내보내기 창이 열리고, 목록은 보이는 목록이 바로 저장된다.
    when (appState.view) {
        View.Week, View.Overview -> exportButton({ appState.sheet = Sheet.Export }, "시간표를 PDF·PNG로 저장 (Ctrl+P)")
        View.List, View.Classes -> exportButton({ appState.listExport?.invoke() }, "보이는 목록을 Excel로 저장")
        else -> Unit
    }
    // 2. 사용 등록
    MSButton("사용 등록", { appState.sheet = Sheet.NewBooking }, Modifier.tourTarget(appState, "new-booking"), kind = Btn.Primary, size = BtnSize.Sm, icon = Lucide.plus)
}

/**
 * 돌아가기 버튼: 전체 현황이나 빈 강의실 찾기에서 강의실 시간표로 넘어왔을 때만([AppState.returnTo]) 그 화면 이름이 적힌다.
 * 그 화면에서 보던 날로 돌아간다. 그사이 학기를 바꿨으면 지금 날을 유지한다.
 */
@Composable
fun BackButton(appState: AppState) {
    val back = appState.returnTo ?: return
    MSButton(
        back.view.title,
        {
            appState.moveTo(back.day)
            appState.go(back.view)
        },
        kind = Btn.Plain,
        icon = Lucide.chevronLeft,
        size = BtnSize.Sm,
    )
}

// ---------------------------------------------------------------------------
//  사이드바 = 내비게이션
// ---------------------------------------------------------------------------

/**
 * 사이드바·내비게이션 레일의 한 항목. 누르면 [view]로 간다. [views] 중 하나를 보고 있으면 이 항목이 켜진다.
 * 설정은 항목 하나([label] ‘설정’)로 강의실·프로그램·학기·공휴일 탭([SettingsTabs])을 모두 가리킨다.
 */
private data class NavEntry(
    val view: View, val icon: ImageVector?, val section: String? = null, val railIcon: ImageVector? = icon, val inSidebar: Boolean = true,
    val label: String = view.title, val views: Set<View> = setOf(view),
)

private val NavEntries = listOf(
    NavEntry(View.Week, Lucide.calendarDays, inSidebar = false),
    NavEntry(View.Overview, Lucide.table, section = "보기"),
    NavEntry(View.Classes, Lucide.calendarRange, section = "보기"),
    NavEntry(View.List, Lucide.list, section = "보기"),
    NavEntry(View.Conflicts, Lucide.triangleAlert, section = "보기"),
    NavEntry(View.FindVacant, Lucide.search, section = "보기"),
    NavEntry(SettingsTabs.first(), Lucide.settings, section = "설정", label = "설정", views = SettingsTabs.toSet()),
    NavEntry(View.About, Lucide.info, section = "설정", railIcon = null),
    NavEntry(View.Mcp, Lucide.terminal, section = "AI"),
)

/**
 * 사이드바. 위에서부터:
 *  1. 학기 선택과 사이드바 접기
 *  2. 보기·빈 강의실 찾기 → 강의실별 시간표 → 설정·프로그램 정보 → AI 사용 등록. 이 목록만 스크롤된다.
 *  3. 아래 고정: 미니 달력 → 열린 파일. 창 높이가 680보다 낮으면 미니 달력을 숨긴다.
 */
@Composable
private fun Sidebar(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit, onCollapse: () -> Unit) {
    val c = LocalPalette.current
    // 선택된 학기에 겹친 일정 쌍의 수: 전체(‘중복’ 배지)와 강의실마다(강의실 배지)
    val pairs = conflicts.map { it.occupancyId1 to it.occupancyId2 }.distinct().size
    val roomPairs = conflicts.groupBy { it.classroomId }.mapValues { (_, list) -> list.map { it.occupancyId1 to it.occupancyId2 }.distinct().size }
    // 접어 둔 캠퍼스
    var folded by remember { mutableStateOf(setOf<Campus>()) }

    /** 1. 학기 선택과 사이드바 접기 단추 */
    @Composable
    fun firstRow() {
        Row(Modifier.fillMaxWidth().padding(bottom = MSSpace.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            SemesterButton(appState, Modifier.weight(1f).tourTarget(appState, "semester"))
            MSButton(null, onCollapse, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.panelLeftClose, tooltip = "사이드바 접기 (Ctrl+\\)")
        }
    }

    /** 2번 목록의 가운데 칸: 강의실별 시간표. 캠퍼스마다 접고 펼치는 제목, 펼쳤으면 그 아래에 강의실들 */
    @Composable
    fun roomSection() {
        NavSection("강의실별 시간표")
        Campus.entries.forEach { campus ->
            val inCampus = rooms.filter { it.campus == campus }
            if (inCampus.isEmpty()) return@forEach
            // 캠퍼스 제목: 누를 때마다 접히고 펼쳐진다.
            Row(
                Modifier.fillMaxWidth().height(26.dp).interactive({ folded = if (campus in folded) folded - campus else folded + campus }).padding(start = MSSpace.xs, end = MSSpace.md),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
            ) {
                Ic(if (campus in folded) Lucide.chevronRight else Lucide.chevronDown, c.textSecondary, size = 14.dp)
                Txt(campus.label, MSType.tableStrong, c.textSecondary)
            }
            // 강의실: 누르면 그 강의실의 시간표가 열린다. 선택된 학기에 겹친 일정이 있으면 그 쌍의 수 배지가 붙는다.
            if (campus !in folded) inCampus.forEach { room ->
                NavItem(room.name, null, appState.view == View.Week && appState.roomId == room.id, { appState.leaveForm { appState.go(View.Week, room.id) } }, child = true) {
                    roomPairs[room.id]?.let { MSBadge("$it", Badge.Warning, count = true) }
                }
            }
        }
    }

    BoxWithConstraints(
        Modifier.width(SidebarWidth).fillMaxHeight().background(c.surfaceWindow)
            .drawBehind { drawLine(c.line, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1f) }
            .clickable(remember { MutableInteractionSource() }, null) {},
    ) {
        val short = maxHeight < 680.dp
        Column(Modifier.fillMaxSize().padding(MSSpace.md), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            firstRow()
            // 2. 보기 → 강의실별 시간표 → 설정·프로그램 정보 → AI 사용 등록. 아래에 더 있으면 떠 있는 화살표가 그것을 알린다.
            val navScroll = rememberScrollState()
            Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().fadingVerticalScroll(navScroll), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                // 사용 목록에는 단축키, 중복에는 선택된 학기에 겹친 일정 쌍의 수 배지가 붙는다.
                NavEntrySection(appState, "보기") { view ->
                    if (view == View.List) Kbd("Ctrl F") else if (view == View.Conflicts && pairs > 0) MSBadge("$pairs", Badge.Warning, count = true)
                }
                Column(Modifier.tourTarget(appState, "rooms"), verticalArrangement = Arrangement.spacedBy(1.dp)) { roomSection() }
                // ‘설정’ 항목이 칸 이름과 같으므로 칸 제목 없이 띄워 둔다.
                NavEntrySection(appState, "설정", titled = false)
                NavEntrySection(appState, "AI")
            }
            MoreBelowArrow(navScroll, Modifier.align(Alignment.BottomCenter))
            }
            // 아래 고정: 미니 달력 → 열린 파일
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (!short) MiniCalendar(appState.day, appState.viewRange, { appState.jumpTo(it) }, limit = LocalDayLimit.current)
                Box(Modifier.tourTarget(appState, "file")) { FileButton(appState, onOpen, onCreate) }
            }
        }
    }
}

/**
 * 목록 아래에 보이지 않는 항목이 더 있을 때 아래쪽 가운데에 떠 있는 화살표(안드로이드의 ‘더 보기’처럼 위아래로 천천히 움직인다).
 * 누르면 한 화면만큼 내려간다. 끝까지 내리면 사라진다.
 */
@Composable
private fun MoreBelowArrow(scroll: ScrollState, modifier: Modifier) {
    if (!scroll.canScrollForward) return
    val c = LocalPalette.current
    val scope = rememberCoroutineScope()
    val bob by rememberInfiniteTransition().animateFloat(0f, 4f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    WithTooltip("아래에 메뉴가 더 있습니다", modifier.padding(bottom = MSSpace.sm).offset(y = (-bob).dp)) {
        Box(
            Modifier.size(28.dp).shadow(4.dp, CircleShape).background(c.surface, CircleShape).border(MSStroke.thin, c.line, CircleShape)
                .interactive({ scope.launch { scroll.animateScrollTo(scroll.value + scroll.viewportSize) } }, CircleShape, focusable = false),
            contentAlignment = Alignment.Center,
        ) { Ic(Lucide.arrowDown, c.textSecondary, size = 14.dp) }
    }
}

/** 학기 선택(cr-sem). 누르면 학년도로 묶은 목록이 열리고, 지금 학기에는 ‘지금’ 배지. */
@Composable
private fun SemesterButton(appState: AppState, modifier: Modifier) {
    val c = LocalPalette.current
    val semesters = appState.screenData { semesters() } ?: return
    val current = semesters.firstOrNull { it.id == appState.semesterId }
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().height(36.dp).interactive({ open = true }, MSShape.md, if (open) c.surfaceHover else Color.Transparent).padding(horizontal = MSSpace.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            Txt(current?.let { semesterTitle(it.name) } ?: "학기 선택", MSType.body.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp), if (current == null) c.textPlaceholder else c.text, Modifier.weight(1f), maxLines = 1)
            Ic(Lucide.chevronDown, c.textSecondary, size = 14.dp)
        }
        MSMenu(open, { open = false }, Alignment.TopStart, offsetY = 40.dp) {
            if (semesters.isEmpty()) Txt("학기가 없습니다. 설정의 ‘학기’에서 추가하세요.", MSType.table, c.textSecondary, Modifier.padding(MSSpace.md).width(220.dp))
            val todayDate = today()
            semesters.sortedByDescending { it.regularStartDate }.groupBy { semesterParts(it.name)?.first?.let { y -> "${y}학년도" } ?: "학기" }.forEach { (year, list) ->
                MenuHeading(year)
                list.forEach { sem ->
                    val selected = sem.id == appState.semesterId
                    val now = todayDate in sem.regularStartDate..sem.vacationEndDate
                    val upcoming = todayDate < sem.regularStartDate
                    MSMenuItem(
                        semesterParts(sem.name)?.second ?: sem.name,
                        {
                            open = false
                            appState.leaveForm { appState.selectSemester(sem) }
                        },
                        modifier = Modifier.width(240.dp),
                        leading = { hovered -> Box(Modifier.width(16.dp)) { if (selected) Ic(Lucide.check, if (hovered) c.textOnAccent else c.accent) } },
                        trailingContent = when {
                            now -> { _ -> MSBadge("지금", Badge.Info) }
                            upcoming -> { h -> Txt("예정", MSType.caption, if (h) c.textOnAccent else c.textSecondary) }
                            else -> null
                        },
                    )
                }
            }
        }
    }
}

/** 열린 파일(cr-file): 파일 이름 + 저장 상태. 누르면 파일 메뉴가 위로 열린다. */
@Composable
private fun FileButton(appState: AppState, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().interactive({ open = true }).padding(horizontal = MSSpace.md, vertical = MSSpace.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Column(Modifier.weight(1f)) {
                Txt(appState.file.fileName.toString(), MSType.tableStrong.copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp), maxLines = 1)
                Txt("저장됨 ${appState.savedAt.hm()}", MSType.caption.copy(fontWeight = FontWeight.Normal), c.textSecondary)
            }
            Ic(Lucide.chevronsUpDown, c.textSecondary, size = 14.dp)
        }
        MSMenu(open, { open = false }, Alignment.BottomStart, offsetY = (-52).dp) {
            val recent = Recent.list().filter { it != appState.file.toAbsolutePath() }.take(5)
            if (recent.isNotEmpty()) {
                MenuHeading("최근 파일")
                recent.forEach { p ->
                    MSMenuItem(
                        p.fileName.toString(),
                        {
                            open = false
                            onOpen(p)
                        },
                    )
                }
                MSDivider(Modifier.padding(vertical = MSSpace.xs))
            }
            MSMenuItem(
                "다른 파일 열기…",
                {
                    open = false
                    chooseFile(save = false)?.let(onOpen)
                },
            )
            MSMenuItem(
                "새 파일 만들기…",
                {
                    open = false
                    chooseFile(save = true)?.let(onCreate)
                },
            )
        }
    }
}

@Composable
private fun MenuHeading(text: String) =
    Txt(text, MSType.caption.copy(fontWeight = FontWeight.SemiBold), LocalPalette.current.textSecondary, Modifier.padding(start = MSSpace.md, end = MSSpace.md, top = MSSpace.sm, bottom = MSSpace.xxs))

/** 시간표·전체 현황 툴바의 날짜 이동 묶음 + 달력 버튼 팝업 */
@Composable
fun TimetableNav(appState: AppState) {
    val semesters = appState.screenData { semesters() } ?: return
    val limit = LocalDayLimit.current
    DateNav(
        appState.navUnit, { forward, big -> appState.step(forward, big) }, { appState.moveTo(today()) }, appState.datePicker, { appState.datePicker = it },
        canStep = { forward, big -> appState.stepTarget(forward, big, limit) != null }, canToday = limit == null || today() in limit,
    ) {
        DatePickerPopup(
            appState.day, appState.viewRange, semesters, appState.navUnit,
            hoverRows = appState.view == View.Week && appState.timetableMode == TimetableMode.WEEK && !appState.compact,
            onPick = { appState.jumpTo(it) }, onClose = { appState.datePicker = false }, limit = limit,
        )
    }
}

/**
 * 사이드바의 한 칸: [section] 제목과 그 칸에 드는 화면들([NavEntries]). [titled]가 아니면 제목 자리를 비워 둔다.
 * [trailing]은 항목 오른쪽 끝에 붙는다. 이미 보고 있는 설정 항목을 다시 누르면 보던 탭에 머문다.
 */
@Composable
private fun NavEntrySection(appState: AppState, section: String, titled: Boolean = true, trailing: @Composable (View) -> Unit = {}) {
    if (titled) NavSection(section) else Spacer(Modifier.height(MSSpace.lg))
    NavEntries.filter { it.inSidebar && it.section == section }.forEach { entry ->
        val current = appState.view in entry.views
        NavItem(entry.label, entry.icon, current, { if (!current || entry.views.size == 1) appState.leaveForm { appState.go(entry.view) } }) { trailing(entry.view) }
    }
}

@Composable
private fun NavSection(text: String) =
    Txt(text, MSType.caption.copy(fontWeight = FontWeight.SemiBold), LocalPalette.current.textSecondary, Modifier.padding(start = MSSpace.md, end = MSSpace.md, top = MSSpace.lg, bottom = MSSpace.xs))

@Composable
private fun NavItem(text: String, icon: ImageVector?, current: Boolean, onClick: () -> Unit, child: Boolean = false, trailing: @Composable () -> Unit = {}) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(if (child) 28.dp else 30.dp)
            .interactive(onClick, MSShape.md, if (current) c.surface else Color.Transparent)
            .border(MSStroke.thin, if (current) c.line else Color.Transparent, MSShape.md)
            .padding(start = if (child) 26.dp else MSSpace.md, end = MSSpace.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        if (icon != null) Ic(icon, if (current) c.brand else c.textSecondary)
        Txt(text, MSType.body.copy(fontSize = if (child) 13.sp else 14.sp, fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal), if (current) c.brand else c.text, Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}

@Composable
private fun NavigationRail(state: AppState, wide: Boolean) {
    val c = LocalPalette.current
    Column(Modifier.width(48.dp).fillMaxHeight().background(c.surfaceWindow).fadingVerticalScroll().padding(vertical = MSSpace.md), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        MSButton(null, { state.toggleSidebar(wide) }, icon = Lucide.panelLeftOpen, kind = Btn.Quiet, tooltip = "메뉴 펼치기")
        NavEntries.forEach { entry ->
            val icon = entry.railIcon ?: return@forEach
            val current = state.view in entry.views
            MSButton(null, { if (!current || entry.views.size == 1) state.go(entry.view) }, kind = if (current) Btn.Primary else Btn.Quiet, icon = icon, tooltip = entry.label)
        }
    }
}
