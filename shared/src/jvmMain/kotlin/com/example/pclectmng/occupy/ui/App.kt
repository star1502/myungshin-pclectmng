package com.example.pclectmng.occupy.ui

import androidx.compose.foundation.*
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
import com.example.pclectmng.occupy.ui.overview.OverviewScreen
import com.example.pclectmng.occupy.ui.peek.*
import com.example.pclectmng.occupy.ui.settings.about.AboutScreen
import com.example.pclectmng.occupy.ui.settings.holidays.HolidaysScreen
import com.example.pclectmng.occupy.ui.settings.programs.ProgramsScreen
import com.example.pclectmng.occupy.ui.settings.rooms.RoomsScreen
import com.example.pclectmng.occupy.ui.settings.semesters.SemestersScreen
import com.example.pclectmng.occupy.ui.start.StartScreen
import com.example.pclectmng.occupy.ui.week.WeekScreen
import kotlinx.coroutines.delay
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

/** 창 폭에 따른 구조. 1280 이상: 사이드바 펼침·피크가 본문을 밀어냄 / 960~1279: 접힘·피크 겹침 / 720~959: 하루 보기 */
@Composable
fun MainWindow(appState: AppState, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit = onOpen) {
    val c = LocalPalette.current
    val (rooms, conflicts, holidays) = appState.screenData { Triple(classrooms(), conflicts(), holidays().associate { it.date to it.name }) } ?: return
    CompositionLocalProvider(LocalHolidays provides holidays) {
        BoxWithConstraints(Modifier.fillMaxSize().background(c.surface)) {
            val wide = maxWidth >= 1280.dp
            val compact = maxWidth < 960.dp
            val pinned = wide && !appState.sidebarCollapsed
            SideEffect { appState.compact = compact }
            Row(Modifier.fillMaxSize()) {
                if (pinned) Sidebar(appState, rooms, conflicts, onOpen, onCreate) { appState.toggleSidebar(true) } else NavigationRail(appState, wide)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    TopBar(appState, rooms)
                    Row(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f).fillMaxHeight()) { Body(appState, rooms, conflicts, compact) }
                        if (wide && appState.peekWhat != null) Peek(appState, rooms, Modifier.width(PeekWidth).fillMaxHeight())
                    }
                }
            }
            if (!wide && appState.peekWhat != null) Box(Modifier.fillMaxSize().padding(top = TopbarHeight), contentAlignment = Alignment.TopEnd) {
                Peek(appState, rooms, if (compact) Modifier.fillMaxSize() else Modifier.width(PeekWidth).fillMaxHeight())
            }
            if (!pinned && appState.sidebarOverlay) Box(
                Modifier.fillMaxSize().background(c.scrim).clickable(remember { MutableInteractionSource() }, null) { appState.sidebarOverlay = false },
            ) { Sidebar(appState, rooms, conflicts, onOpen, onCreate) { appState.sidebarOverlay = false } }

            // 여기가 앱 메인 화면 나오는 곳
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
                Sheet.NewBooking -> BookingSheet(appState, rooms, defaultType = UsageType.NON_REGULAR_CLASS.takeIf { appState.view == View.List })
                is Sheet.NewBookingAt -> BookingSheet(appState, rooms, slot = sheet)
                Sheet.Export -> ExportSheet(appState, rooms)
                is Sheet.Edit -> EditDialog(appState, sheet.target, rooms)
                is Sheet.EditInfo -> UsageInfoDialog(appState, sheet.usageId, rooms)
                is Sheet.Changes -> ChangeHistoryDialog(appState, rooms, sheet)
                is Sheet.Cancel -> CancelDialog(appState, sheet.target)
                is Sheet.BulkCancel -> BulkCancelDialog(appState, sheet.usageIds)
                is Sheet.RestoreUsage -> RestoreUsageDialog(appState, sheet.usageId, rooms)
                is Sheet.RestoreCanceled -> RestoreCanceledDialog(appState, sheet, rooms)
                null -> Unit
            }
            // 토스트 메시지 나올 때(앱 메인 화면 위에 오버레이)
            appState.toast?.let { message ->
                LaunchedEffect(message) {
                    delay(6_000)
                    appState.toast = null
                }
                Box(Modifier.fillMaxSize().padding(bottom = MSSpace.xxxl), contentAlignment = Alignment.BottomCenter) { MSToast(message) }
            }
            // 에러 창
            listOfNotNull(
                appState.readError?.let { Triple("데이터 로딩 실패", it) { appState.readError = null } },
                appState.error?.let { Triple("변경 내용이 저장되지 않음", it) { appState.error = null } },
            ).forEach { (title, message, clear) -> MSConfirmDialog(title, message, cancelLabel = "닫기", onDismiss = clear) }
        }
    }
}

@Composable
private fun Body(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>, compact: Boolean) = when (appState.view) {
    View.Week -> WeekScreen(appState, rooms, compact)
    View.Overview -> OverviewScreen(appState, rooms)
    View.FindByDate -> FindScreen(appState, rooms, byWeekday = false)
    View.FindByWeekday -> FindScreen(appState, rooms, byWeekday = true)
    View.List, View.Classes -> ListScreen(appState, rooms, conflicts)
    View.Conflicts -> ConflictsScreen(appState, rooms, conflicts)
    View.Rooms -> RoomsScreen(appState)
    View.Programs -> ProgramsScreen(appState, rooms)
    View.Semesters -> SemestersScreen(appState)
    View.Holidays -> HolidaysScreen(appState)
    View.About -> AboutScreen(appState, rooms)
}

// ---------------------------------------------------------------------------
//  위 막대: 경로 · 그 화면의 동작 · [＋ 사용 등록]
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val room = rooms.firstOrNull { it.id == appState.roomId }
    val path = when (appState.view) {
        View.Week -> listOfNotNull(room?.campus?.label, room?.name ?: "강의실별 시간표")
        View.Rooms, View.Programs, View.Semesters, View.Holidays, View.About -> listOf("설정", appState.view.title)
        View.FindByDate, View.FindByWeekday -> listOf(FindSection, appState.view.title)
        else -> listOf(appState.view.title)
    }
    Row(
        Modifier.fillMaxWidth().height(TopbarHeight).background(c.surface).padding(start = MSSpace.xl, end = MSSpace.lg),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        appState.returnTo?.let { back ->
            MSButton(
                if (back.view.isFind) FindSection else back.view.title,
                {
                    appState.day = back.day
                    appState.go(back.view)
                },
                kind = Btn.Plain,
                icon = Lucide.chevronLeft,
                size = BtnSize.Sm,
            )
        }
        path.forEachIndexed { i, part ->
            if (i > 0) Txt("/", MSType.table, c.textSecondary)
            Txt(part, if (i == path.lastIndex) MSType.tableStrong else MSType.table, if (i == path.lastIndex) c.text else c.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        when (appState.view) {
            View.Week, View.Overview -> MSButton("내보내기", { appState.sheet = Sheet.Export }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.download, tooltip = "시간표를 PDF·PNG로 저장 (Ctrl+P)")
            View.List, View.Classes -> MSButton("내보내기", { appState.listExport?.invoke() }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.download, tooltip = "보이는 목록을 Excel로 저장")
            else -> Unit
        }
        MSButton("사용 등록", { appState.sheet = Sheet.NewBooking }, kind = Btn.Primary, size = BtnSize.Sm, icon = Lucide.plus)
    }
}

// ---------------------------------------------------------------------------
//  사이드바 = 내비게이션
// ---------------------------------------------------------------------------

private data class NavEntry(val view: View, val icon: ImageVector?, val section: String? = null, val railIcon: ImageVector? = icon, val inSidebar: Boolean = true)

/** 사이드바에서 날짜로 찾기·요일로 찾기를 한 칸 들여 묶는 갈래 이름 */
private const val FindSection = "빈 강의실 찾기"

private val NavEntries = listOf(
    NavEntry(View.Week, Lucide.calendarDays, inSidebar = false),
    NavEntry(View.Overview, Lucide.table, section = "보기"),
    NavEntry(View.Classes, Lucide.calendarRange, section = "보기"),
    NavEntry(View.List, Lucide.list, section = "보기"),
    NavEntry(View.Conflicts, Lucide.triangleAlert, section = "보기"),
    // 강의실별 시간표처럼 갈래 이름 밑에 한 칸 들여 적는다. 접힌 막대에는 단추 하나(날짜로 찾기)만 둔다.
    NavEntry(View.FindByDate, null, section = FindSection, railIcon = Lucide.search),
    NavEntry(View.FindByWeekday, null, section = FindSection, railIcon = null),
    NavEntry(View.Rooms, Lucide.building, section = "설정"),
    NavEntry(View.Programs, Lucide.monitor, section = "설정"),
    NavEntry(View.Semesters, Lucide.calendarRange, section = "설정", railIcon = Lucide.history),
    NavEntry(View.Holidays, Lucide.calendarX, section = "설정"),
    NavEntry(View.About, Lucide.info, section = "설정", railIcon = null),
)

/**
 * 사이드바. 위에서 아래로: 학기 선택과 사이드바 접기 → 보기·빈 강의실 찾기·강의실 시간표·설정 → 미니 달력 → 열린 파일.
 * 가운데 목록만 스크롤되고, 미니 달력과 파일 칸은 아래에 고정된다. 창 높이가 680보다 낮으면 미니 달력을 숨긴다.
 */
@Composable
private fun Sidebar(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit, onCollapse: () -> Unit) {
    val c = LocalPalette.current
    val pairs = conflicts.map { it.occupancyId1 to it.occupancyId2 }.distinct().size
    val roomPairs = conflicts.groupBy { it.classroomId }.mapValues { (_, list) -> list.map { it.occupancyId1 to it.occupancyId2 }.distinct().size }
    var folded by remember { mutableStateOf(setOf<Campus>()) }
    BoxWithConstraints(
        Modifier.width(SidebarWidth).fillMaxHeight().background(c.surfaceWindow)
            .drawBehind { drawLine(c.line, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1f) }
            .clickable(remember { MutableInteractionSource() }, null) {},
    ) {
        val short = maxHeight < 680.dp
        Column(Modifier.fillMaxSize().padding(MSSpace.md), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = MSSpace.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
                SemesterButton(appState, Modifier.weight(1f))
                MSButton(null, onCollapse, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.panelLeftClose, tooltip = "사이드바 접기 (Ctrl+\\)")
            }
            Column(Modifier.weight(1f).fadingVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                NavSection("보기")
                NavEntries.filter { it.inSidebar && it.section == "보기" }.forEach { entry ->
                    NavItem(entry.view.title, entry.icon, appState.view == entry.view, { appState.go(entry.view) }) {
                        if (entry.view == View.List) Kbd("Ctrl F") else if (entry.view == View.Conflicts && pairs > 0) MSBadge("$pairs", Badge.Warning, count = true)
                    }
                }
                NavSection(FindSection)
                NavEntries.filter { it.section == FindSection }.forEach { entry ->
                    NavItem(entry.view.title, null, appState.view == entry.view, { appState.go(entry.view) }, child = true)
                }
                NavSection("강의실별 시간표")
                Campus.entries.forEach { campus ->
                    val inCampus = rooms.filter { it.campus == campus }
                    if (inCampus.isEmpty()) return@forEach
                    Row(
                        Modifier.fillMaxWidth().height(26.dp).interactive({ folded = if (campus in folded) folded - campus else folded + campus }).padding(start = MSSpace.xs, end = MSSpace.md),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
                    ) {
                        Ic(if (campus in folded) Lucide.chevronRight else Lucide.chevronDown, c.textSecondary, size = 14.dp)
                        Txt(campus.label, MSType.tableStrong, c.textSecondary)
                    }
                    if (campus !in folded) inCampus.forEach { room ->
                        NavItem(room.name, null, appState.view == View.Week && appState.roomId == room.id, { appState.go(View.Week, room.id) }, child = true) {
                            roomPairs[room.id]?.let { MSBadge("$it", Badge.Warning, count = true) }
                        }
                    }
                }
                NavSection("설정")
                NavEntries.filter { it.inSidebar && it.section == "설정" }.forEach { entry -> NavItem(entry.view.title, entry.icon, appState.view == entry.view, { appState.go(entry.view) }) }
            }
            // 아래 고정: 미니 달력 → 열린 파일
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (!short) MiniCalendar(appState.day, appState.viewRange, { appState.jumpTo(it) })
                FileButton(appState, onOpen, onCreate)
            }
        }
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
            if (semesters.isEmpty()) Txt("학기가 없어요. 설정의 ‘학기’에서 추가해 주세요.", MSType.table, c.textSecondary, Modifier.padding(MSSpace.md).width(220.dp))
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
                            appState.selectSemester(sem)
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
    DateNav(appState.navUnit, { forward, big -> appState.step(forward, big) }, { appState.day = today() }, appState.datePicker, { appState.datePicker = it }) {
        DatePickerPopup(
            appState.day, appState.viewRange, semesters, appState.navUnit,
            hoverRows = appState.view == View.Week && !appState.monthView && !appState.compact,
            onPick = { appState.jumpTo(it) }, onClose = { appState.datePicker = false },
        )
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
            val current = state.view == entry.view || entry.view == View.FindByDate && state.view.isFind
            MSButton(null, { state.go(entry.view) }, kind = if (current) Btn.Primary else Btn.Quiet, icon = icon, tooltip = if (entry.view.isFind) FindSection else entry.view.title)
        }
    }
}
