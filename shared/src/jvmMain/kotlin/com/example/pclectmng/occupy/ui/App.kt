package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.interactive

import com.example.pclectmng.occupy.format.hm

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.runtime.SideEffect
import com.example.pclectmng.occupy.ui.common.DateNav
import com.example.pclectmng.occupy.ui.common.DatePickerPopup
import com.example.pclectmng.occupy.ui.common.MiniCalendar
import com.example.pclectmng.occupy.ui.common.semesterParts
import com.example.pclectmng.occupy.ui.common.semesterTitle
import com.example.pclectmng.occupy.format.today
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.ui.booking.BookingSheet
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSMenu
import com.example.pclectmng.occupy.ui.common.MSMenuItem
import com.example.pclectmng.occupy.ui.common.MSToast
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.ui.common.Kbd
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.PeekWidth
import com.example.pclectmng.occupy.ui.common.ScreenPalette
import com.example.pclectmng.occupy.ui.common.SidebarWidth
import com.example.pclectmng.occupy.ui.common.TopbarHeight
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.conflicts.ConflictsScreen
import com.example.pclectmng.occupy.ui.edit.BulkCancelDialog
import com.example.pclectmng.occupy.ui.edit.CancelDialog
import com.example.pclectmng.occupy.ui.edit.EditDialog
import com.example.pclectmng.occupy.ui.edit.RestoreCanceledDialog
import com.example.pclectmng.occupy.ui.edit.RestoreUsageDialog
import com.example.pclectmng.occupy.ui.edit.UsageInfoDialog
import com.example.pclectmng.occupy.ui.export.ExportSheet
import com.example.pclectmng.occupy.ui.list.ListScreen
import com.example.pclectmng.occupy.ui.overview.OverviewScreen
import com.example.pclectmng.occupy.ui.peek.ChangeHistoryDialog
import com.example.pclectmng.occupy.ui.peek.Peek
import com.example.pclectmng.occupy.ui.settings.about.AboutScreen
import com.example.pclectmng.occupy.ui.settings.holidays.HolidaysScreen
import com.example.pclectmng.occupy.ui.settings.programs.ProgramsScreen
import com.example.pclectmng.occupy.ui.settings.rooms.RoomsScreen
import com.example.pclectmng.occupy.ui.settings.semesters.SemestersScreen
import com.example.pclectmng.occupy.ui.start.StartScreen
import com.example.pclectmng.occupy.ui.week.WeekScreen
import kotlinx.coroutines.delay
import java.nio.file.Path
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape
import com.example.pclectmng.occupy.ui.common.ControlHeight

/**
 * 앱 화면의 뿌리. 파일이 열려 있지 않으면 시작 화면, 열려 있으면 사이드바 + 본문 + 사이드 피크.
 * [onOpen]은 파일을 열어 달라는 요청이다(main에서 [AppState]를 바꿔 끼운다).
 * [onCreate]는 새 파일을 만들어 열어 달라는 요청이다. 없는 파일은 이 요청으로만 만들어진다.
 */
@Composable
fun App(state: AppState?, onOpen: (Path) -> Unit, openError: String? = null, onCreate: (Path) -> Unit = onOpen) {
    CompositionLocalProvider(LocalPalette provides ScreenPalette) {
        if (state == null) StartScreen(onOpen, onCreate, openError) else androidx.compose.runtime.key(state) { MainWindow(state, onOpen, onCreate) }
    }
}

/** 창 폭에 따른 구조. 1280 이상: 사이드바 펼침·피크가 본문을 밀어냄 / 960~1279: 접힘·피크 겹침 / 720~959: 하루 보기 */
@Composable
fun MainWindow(appState: AppState, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit = onOpen) {
    val c = LocalPalette.current
    val (rooms, conflicts, holidays) = appState.screenData {
        Triple(classrooms(), conflicts(), holidays().associate { it.date to it.name })
    } ?: return

    CompositionLocalProvider(LocalHolidays provides holidays) {
    BoxWithConstraints(Modifier.fillMaxSize().background(c.surface)) {
        val wide = maxWidth >= 1280.dp
        val compact = maxWidth < 960.dp
        val pinned = wide && !appState.sidebarCollapsed
        SideEffect { appState.compact = compact }
        Row(Modifier.fillMaxSize()) {
            if (pinned) Sidebar(appState, rooms, conflicts, onOpen, onCreate) { appState.toggleSidebar(true) }
            else NavigationRail(appState, wide)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                TopBar(appState, rooms, showMenu = false, onMenu = { appState.toggleSidebar(wide) })
                Row(Modifier.weight(1f)) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { Body(appState, rooms, conflicts, compact) }
                    if (wide && appState.peekWhat != null) Peek(appState, rooms, Modifier.width(PeekWidth).fillMaxHeight())
                }
            }
        }
        if (!wide && appState.peekWhat != null) {
            Box(Modifier.fillMaxSize().padding(top = TopbarHeight), contentAlignment = Alignment.TopEnd) {
                Peek(appState, rooms, if (compact) Modifier.fillMaxSize() else Modifier.width(PeekWidth).fillMaxHeight())
            }
        }
        if (!pinned && appState.sidebarOverlay) {
            Box(
                Modifier.fillMaxSize().background(c.scrim)
                    .clickable(remember { MutableInteractionSource() }, null) { appState.sidebarOverlay = false },
            ) { Sidebar(appState, rooms, conflicts, onOpen, onCreate) { appState.sidebarOverlay = false } }
        }

        // 여기가 앱 메인 화면 나오는 곳
        when (val sheet = appState.sheet) {
            is Sheet.Confirm -> MSDialog(sheet.title, sheet.detail, footer = {
                MSButton("돌아가기", { appState.sheet = null })
                MSButton("확인", {
                    appState.sheet = null
                    sheet.action()
                }, kind = Btn.Primary)
            })
            Sheet.NewBooking -> BookingSheet(appState, rooms)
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
        appState.readError?.let { message ->
            MSDialog("데이터를 불러오지 못했어요", message, footer = {
                MSButton("닫기", { appState.readError = null })
            })
        }
        appState.error?.let { message ->
            MSDialog("변경 내용이 저장되지 않았어요", message, footer = {
                MSButton("닫기", { appState.error = null })
            })
        }
    }
    }
}

@Composable
private fun Body(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>, compact: Boolean) {
    when (appState.view) {
        View.Week -> WeekScreen(appState, rooms, compact)
        View.Overview -> OverviewScreen(appState, rooms)
        View.List, View.Classes -> ListScreen(appState, rooms, conflicts)
        View.Conflicts -> ConflictsScreen(appState, rooms, conflicts)
        View.Rooms -> RoomsScreen(appState)
        View.Programs -> ProgramsScreen(appState, rooms)
        View.Semesters -> SemestersScreen(appState)
        View.Holidays -> HolidaysScreen(appState)
        View.About -> AboutScreen(appState, rooms)
    }
}

// ---------------------------------------------------------------------------
//  위 막대: 경로 · 그 화면의 동작 · [＋ 사용 등록] · ⋯
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(appState: AppState, rooms: List<ClassroomDTO>, showMenu: Boolean, onMenu: () -> Unit) {
    val c = LocalPalette.current
    val room = rooms.firstOrNull { it.id == appState.roomId }
    val path: List<String> = when (appState.view) {
        View.Week -> listOfNotNull(room?.let { it.campus.label }, room?.name ?: "주간 강의실 시간표")
        View.Rooms, View.Programs, View.Semesters, View.Holidays, View.About -> listOf("설정", appState.view.title)
        else -> listOf(appState.view.title)
    }
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(TopbarHeight).background(c.surface).padding(start = MSSpace.xl, end = MSSpace.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        appState.returnToOverview?.let { date ->
            MSButton("전체 현황", { appState.day = date; appState.go(View.Overview) }, kind = Btn.Plain, icon = Lucide.chevronLeft, size = BtnSize.Sm)
        }
        if (showMenu) MSButton(null, onMenu, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.panelLeftOpen, tooltip = "사이드바 열기 (Ctrl+\\)")
        path.forEachIndexed { i, part ->
            if (i > 0) Txt("/", MSType.table, c.textSecondary)
            Txt(part, if (i == path.lastIndex) MSType.tableStrong else MSType.table, if (i == path.lastIndex) c.text else c.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        when (appState.view) {
            View.Week, View.Overview -> MSButton("내보내기", { appState.sheet = Sheet.Export }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.download)
            View.List, View.Classes -> MSButton("내보내기", { appState.listExport?.invoke() }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.download,
                tooltip = "보이는 목록을 Excel로 저장")
            else -> Unit
        }
        MSButton("사용 등록", { appState.sheet = Sheet.NewBooking }, kind = Btn.Primary, size = BtnSize.Sm, icon = Lucide.plus)
        Box {
            MSButton(null, { more = true }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.ellipsis, tooltip = "더 보기")
            MSMenu(more, { more = false }) {
                MSMenuItem("내보내기…", { more = false; appState.sheet = Sheet.Export }, trailing = "Ctrl P")
                MSMenuItem("프로그램 정보", { more = false; appState.go(View.About) })
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  사이드바 = 내비게이션
// ---------------------------------------------------------------------------

/**
 * 사이드바. 위에서 아래로: 학기 선택과 사이드바 접기 → 검색 → 보기·강의실 시간표·설정 → 미니 달력 → 열린 파일.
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
            NavItem("검색", Lucide.search, false, { appState.go(View.List) }, trailing = { Kbd("Ctrl F") })
            val scroll = rememberScrollState()
            // 위아래로 가려진 항목이 있으면 그쪽 끝을 배경색으로 흐리게 덮는다
            val fade = 32.dp
            Column(
                Modifier.weight(1f).drawWithContent {
                    drawContent()
                    val clear = c.surfaceWindow.copy(alpha = 0f)
                    val h = fade.toPx()
                    if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(listOf(c.surfaceWindow, clear), 0f, h), size = Size(size.width, h))
                    if (scroll.canScrollForward) drawRect(Brush.verticalGradient(listOf(clear, c.surfaceWindow), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h))
                }.verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                NavSection("보기")
                NavItem("전체 현황", Lucide.table, appState.view == View.Overview, { appState.go(View.Overview) })
                NavItem("수업 목록", Lucide.calendarRange, appState.view == View.Classes, { appState.go(View.Classes) })
                NavItem("사용 목록", Lucide.list, appState.view == View.List, { appState.go(View.List) })
                NavItem("중복", Lucide.triangleAlert, appState.view == View.Conflicts, { appState.go(View.Conflicts) }, trailing = {
                    if (pairs > 0) MSBadge("$pairs", Badge.Warning, count = true)
                })
                NavSection("주간 강의실 시간표")
                Campus.entries.forEach { campus ->
                    val inCampus = rooms.filter { it.campus == campus }
                    if (inCampus.isEmpty()) return@forEach
                    Row(
                        Modifier.fillMaxWidth().height(26.dp).interactive({ folded = if (campus in folded) folded - campus else folded + campus })
                            .padding(start = MSSpace.xs, end = MSSpace.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
                    ) {
                        Ic(if (campus in folded) Lucide.chevronRight else Lucide.chevronDown, c.textSecondary, size = 14.dp)
                        Txt(campus.label, MSType.tableStrong, c.textSecondary)
                    }
                    if (campus !in folded) inCampus.forEach { room ->
                        NavItem(room.name, null, appState.view == View.Week && appState.roomId == room.id, { appState.go(View.Week, room.id) }, child = true, trailing = {
                            roomPairs[room.id]?.let { MSBadge("$it", Badge.Warning, count = true) }
                        })
                    }
                }
                NavSection("설정")
                NavItem("강의실", Lucide.building, appState.view == View.Rooms, { appState.go(View.Rooms) })
                NavItem("프로그램", Lucide.monitor, appState.view == View.Programs, { appState.go(View.Programs) })
                NavItem("학기", Lucide.calendarRange, appState.view == View.Semesters, { appState.go(View.Semesters) })
                NavItem("공휴일", Lucide.calendarX, appState.view == View.Holidays, { appState.go(View.Holidays) })
                NavItem("프로그램 정보", Lucide.info, appState.view == View.About, { appState.go(View.About) })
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
            Modifier.fillMaxWidth().height(36.dp)
                .interactive({ open = true }, MSShape.md, if (open) c.surfaceHover else Color.Transparent)
                .padding(horizontal = MSSpace.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            Txt(
                current?.let { semesterTitle(it.name) } ?: "학기 선택",
                MSType.body.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                if (current == null) c.textPlaceholder else c.text,
                Modifier.weight(1f),
                maxLines = 1,
            )
            Ic(Lucide.chevronDown, c.textSecondary, size = 14.dp)
        }
        MSMenu(open, { open = false }, Alignment.TopStart, offsetY = 40.dp) {
            if (semesters.isEmpty()) {
                Txt("학기가 없어요. 설정의 ‘학기’에서 추가해 주세요.", MSType.table, c.textSecondary, Modifier.padding(MSSpace.md).width(220.dp))
            }
            val todayDate = today()
            semesters.sortedByDescending { it.regularStartDate }
                .groupBy { semesterParts(it.name)?.first?.let { y -> "${y}학년도" } ?: "학기" }
                .forEach { (year, list) ->
                    Txt(year, MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.textSecondary, Modifier.padding(start = MSSpace.md, end = MSSpace.md, top = MSSpace.sm, bottom = MSSpace.xxs))
                    list.forEach { sem ->
                        SemesterItem(
                            semesterParts(sem.name)?.second ?: sem.name,
                            selected = sem.id == appState.semesterId,
                            now = todayDate in sem.regularStartDate..sem.vacationEndDate,
                            upcoming = todayDate < sem.regularStartDate,
                        ) {
                            open = false
                            appState.selectSemester(sem)
                        }
                    }
                }
        }
    }
}

@Composable
private fun SemesterItem(label: String, selected: Boolean, now: Boolean, upcoming: Boolean, onClick: () -> Unit) {
    val c = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        Modifier.width(240.dp).height(ControlHeight).clip(MSShape.sm)
            .background(if (hovered) c.surfaceSelected else Color.Transparent)
            .hoverable(source).pointerHoverIcon(PointerIcon.Hand).clickable(source, null, onClick = onClick)
            .padding(horizontal = MSSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        Box(Modifier.width(16.dp)) { if (selected) Ic(Lucide.check, if (hovered) c.textOnAccent else c.accent) }
        Txt(label, MSType.body, if (hovered) c.textOnAccent else c.text, Modifier.weight(1f), 1)
        when {
            now -> MSBadge("지금", Badge.Info)
            upcoming -> Txt("예정", MSType.caption, if (hovered) c.textOnAccent else c.textSecondary)
        }
    }
}

/** 열린 파일(cr-file): 파일 이름 + 저장 상태. 누르면 파일 메뉴가 위로 열린다. */
@Composable
private fun FileButton(appState: AppState, onOpen: (Path) -> Unit, onCreate: (Path) -> Unit) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().interactive({ open = true }).padding(horizontal = MSSpace.md, vertical = MSSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
        ) {
            Column(Modifier.weight(1f)) {
                Txt(appState.file.fileName.toString(), MSType.tableStrong.copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp), maxLines = 1)
                Txt("저장됨 ${appState.savedAt.hm()}", MSType.caption.copy(fontWeight = FontWeight.Normal), c.textSecondary)
            }
            Ic(Lucide.chevronsUpDown, c.textSecondary, size = 14.dp)
        }
        MSMenu(open, { open = false }, Alignment.BottomStart, offsetY = (-52).dp) {
            val recent = Recent.list().filter { it != appState.file.toAbsolutePath() }.take(5)
            if (recent.isNotEmpty()) {
                Txt("최근 파일", MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.textSecondary, Modifier.padding(start = MSSpace.md, end = MSSpace.md, top = MSSpace.sm, bottom = MSSpace.xxs))
                recent.forEach { p -> MSMenuItem(p.fileName.toString(), { open = false; onOpen(p) }) }
                MSDivider(Modifier.padding(vertical = MSSpace.xs))
            }
            MSMenuItem("다른 파일 열기…", { open = false; chooseFile(save = false)?.let(onOpen) })
            MSMenuItem("새 파일 만들기…", { open = false; chooseFile(save = true)?.let(onCreate) })
        }
    }
}

/** 시간표·전체 현황 툴바의 날짜 이동 묶음 + 달력 버튼 팝업 */
@Composable
fun TimetableNav(appState: AppState) {
    val semesters = appState.screenData { semesters() } ?: return
    DateNav(
        unit = appState.navUnit,
        onStep = { forward, big -> appState.step(forward, big) },
        onToday = { appState.day = today() },
        pickerOpen = appState.datePicker,
        onPickerOpen = { appState.datePicker = it },
    ) {
        DatePickerPopup(
            anchor = appState.day,
            range = appState.viewRange,
            semesters = semesters,
            unit = appState.navUnit,
            hoverRows = appState.view == View.Week && !appState.monthView && !appState.compact,
            onPick = { appState.jumpTo(it) },
            onClose = { appState.datePicker = false },
        )
    }
}

@Composable
private fun NavSection(text: String) {
    Txt(text, MSType.caption.copy(fontWeight = FontWeight.SemiBold), LocalPalette.current.textSecondary, Modifier.padding(start = MSSpace.md, end = MSSpace.md, top = MSSpace.lg, bottom = MSSpace.xs))
}

@Composable
private fun NavItem(
    text: String,
    icon: ImageVector?,
    current: Boolean,
    onClick: () -> Unit,
    child: Boolean = false,
    quiet: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    val c = LocalPalette.current
    val shape = MSShape.md
    Row(
        Modifier.fillMaxWidth().height(if (child) 28.dp else 30.dp)
            .interactive(onClick, shape, if (current) c.surface else Color.Transparent)
            .border(MSStroke.thin, if (current) c.line else Color.Transparent, shape)
            .padding(start = if (child) 26.dp else MSSpace.md, end = MSSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        if (icon != null) Ic(icon, if (current) c.brand else c.textSecondary)
        Txt(
            text,
            MSType.body.copy(fontSize = if (child) 13.sp else 14.sp, fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal),
            when {
                current -> c.brand
                quiet -> c.textSecondary
                else -> c.text
            },
            Modifier.weight(1f),
            maxLines = 1,
        )
        trailing()
    }
}

/** Windows 기본 파일 대화상자. */
fun chooseFile(save: Boolean): Path? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, if (save) "새 파일 만들기" else "파일 열기", if (save) java.awt.FileDialog.SAVE else java.awt.FileDialog.LOAD)
    if (save) dialog.file = "강의실.sqlite"
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return Path.of(dialog.directory, if (save && !name.contains('.')) "$name.sqlite" else name)
}

@Composable
private fun NavigationRail(state: AppState, wide: Boolean) {
    val c = LocalPalette.current
    Column(Modifier.width(48.dp).fillMaxHeight().background(c.surfaceWindow).verticalScroll(rememberScrollState()).padding(vertical = MSSpace.md),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        MSButton(null, { state.toggleSidebar(wide) }, icon = Lucide.panelLeftOpen, kind = Btn.Quiet, tooltip = "메뉴 펼치기")
        listOf(View.Week to Lucide.calendarDays, View.Overview to Lucide.table, View.Classes to Lucide.calendarRange,
            View.List to Lucide.list, View.Conflicts to Lucide.triangleAlert, View.Rooms to Lucide.building,
            View.Programs to Lucide.monitor, View.Semesters to Lucide.history, View.Holidays to Lucide.calendarX).forEach { (target, icon) ->
            MSButton(null, { state.go(target) }, kind = if (state.view == target) Btn.Primary else Btn.Quiet,
                icon = icon, tooltip = target.title)
        }
    }
}
