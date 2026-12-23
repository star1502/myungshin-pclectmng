package com.example.pclectmng.occupy.ui.settings.semesters

import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

/** 상세의 날짜 여섯 칸에 처음 들어가는 글자. 순서: 정규학기 시작·종료(0·1), 방학 시작·종료(2·3), 계절학기 시작·종료(4·5) */
private fun SemesterDTO.dateInputs() = listOf(regularStartDate, regularEndDate, vacationStartDate, vacationEndDate, seasonalStartDate, seasonalEndDate).map { it.input() }

/**
 * 설정 → 학기. 위에서부터:
 *  1. 머리: 제목과 학기 수, 학기 추가
 *  2. 왼쪽은 학기 목록([SemesterItem]), 오른쪽은 고른 학기의 상세([SemesterDetail])
 * ‘학기 추가’를 누르면 다음 학기의 날짜가 채워진 추가 창([AddSemesterDialog])이 뜬다. 등록은 모두 팝업 창에서 한다.
 */
@Composable
fun SemestersScreen(appState: AppState) {
    val c = LocalPalette.current
    val semesters = appState.screenData { semesters() } ?: return
    // 추가 창에 채워 둔 새 학기. 있으면 추가 창이 뜬다.
    var draft by remember { mutableStateOf<SemesterDTO?>(null) }
    var selected by remember { mutableStateOf(semesterOf(semesters, today())?.id ?: semesters.firstOrNull()?.id) }
    // 학기 추가: 다음 학기의 날짜를 받아 새 학기로 연다.
    fun addSemester() {
        appState.read({ suggestNextSemester() }) { draft = it }
    }
    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader(appState, "${semesters.size}개 학기") {
            MSButton("학기 추가", { addSemester() }, size = BtnSize.Sm, icon = Lucide.plus)
        }
        MasterDetailSplit(
            Modifier.weight(1f), listWidth = 280.dp, listBackground = c.surfaceWindow,
            listModifier = Modifier.fadingVerticalScroll().padding(MSSpace.md), listArrangement = Arrangement.spacedBy(MSSpace.xxs),
            list = {
                semesters.forEach { sem ->
                    SemesterItem(sem, highlighted = sem.id == selected) {
                        appState.leaveForm { selected = sem.id }
                    }
                }
                if (semesters.isEmpty()) MSEmpty(
                    "학기가 없어요", "‘학기 추가’로 첫 학기를 만들어 주세요.", icon = Lucide.calendarRange,
                    actionLabel = "학기 추가", onAction = { addSemester() },
                )
            },
            detail = {
                semesters.firstOrNull { it.id == selected }?.let { sem ->
                    key(sem.id, appState.revision) {
                        SemesterDetail(appState, sem) { saved -> selected = saved?.id }
                    }
                }
            },
        )
    }
    draft?.let { d ->
        AddSemesterDialog(appState, d) { saved ->
            if (saved != null) selected = saved.id
            draft = null
        }
    }
}

/** 학기 이름과 날짜 여섯 칸(순서는 dateInputs()와 같다)으로 만든 학기. 날짜가 비었거나 순서가 맞지 않으면 실패이고, 순서에 대한 까닭이 담긴다. */
private fun buildSemester(id: SemesterId, name: String, dates: List<LocalDate?>): Result<SemesterDTO> = runCatching {
    SemesterDTO(id, name.trim(), dates[0]!!, dates[1]!!, dates[4]!!, dates[5]!!, dates[2]!!, dates[3]!!).also {
        require(it.regularEndDate < it.seasonalStartDate) { "계절학기 시작일은 정규학기 종료일 이후로 지정하세요." }
        require(it.seasonalEndDate < it.vacationStartDate) { "방학 시작일은 계절학기 종료일 이후로 지정하세요." }
    }
}

/** 기간마다 한 줄: 정규학기, 계절학기, 방학. 줄마다 기간 이름과 시작일~종료일 칸 */
@Composable
private fun SemesterDateRows(dateTexts: List<String>, setDate: (Int, String) -> Unit) {
    // 기간 이름과 그 시작일 칸의 번호. 종료일 칸은 바로 다음 번호다.
    listOf("정규학기" to 0, "계절학기" to 4, "방학" to 2).forEach { (label, i) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt(label, MSType.tableStrong, modifier = Modifier.width(72.dp))
            DateRangeInputs(dateTexts[i], { setDate(i, it) }, dateTexts[i + 1], { setDate(i + 1, it) }, showDayNames = true)
        }
    }
}

/** 날짜가 맞으면 기간 막대, 모든 칸이 날짜인데 순서가 맞지 않으면 그 까닭. 날짜 형식이 아닌 칸이 있으면([unparsed]) 둘 다 없다. */
@Composable
private fun SemesterCheck(candidate: Result<SemesterDTO>, unparsed: Boolean) {
    candidate.getOrNull()?.let { SemesterTimeline(it) }
    candidate.exceptionOrNull()?.let { if (!unparsed) MSBannerText(Tone.Danger, it.message.orEmpty()) }
}

/**
 * 학기 추가 창. 다음 학기의 이름과 날짜가 채워져 열린다([draft]). 위에서부터 학기 이름, 기간 세 줄, 기간 막대(또는 순서가 맞지 않는 까닭).
 * 추가하면 사이드바의 학기로도 선택된다. 채워 둔 값을 고쳤으면 닫을 때 버릴지 묻는다. 끝나면 [onDone]에 추가한 학기(그만두면 null)가 전달된다.
 */
@Composable
private fun AddSemesterDialog(appState: AppState, draft: SemesterDTO, onDone: (SemesterDTO?) -> Unit) {
    val original = remember(draft) { draft.dateInputs() }
    var name by remember(draft) { mutableStateOf(draft.name) }
    var dateTexts by remember(draft) { mutableStateOf(original) }
    val dates = dateTexts.map { parseDate(it) }
    val unparsed = dates.any { it == null }
    val candidate = buildSemester(draft.id, name, dates)
    MSConfirmDialog(
        "새 학기의 이름과 기간을 적으세요", "다음 학기의 날짜를 미리 채웠습니다. 학사일정과 같은지 확인하세요.",
        confirmLabel = "학기 추가", cancelLabel = "닫기", spacerBeforeButtons = true, width = 720.dp,
        confirmEnabled = name.isNotBlank() && candidate.isSuccess && !unparsed,
        onDismiss = { appState.guardDiscard(name != draft.name || dateTexts != original) { onDone(null) } },
        onConfirm = {
            val toSave = candidate.getOrThrow()
            appState.write("‘${toSave.name}’ 학기 추가됨", then = {
                appState.selectSemester(it)
                onDone(it)
            }) { saveSemester(toSave) }
        },
    ) {
        MSInput(name, { name = it }, Modifier.width(260.dp), placeholder = "학기 이름 (예: 2027-1)", invalid = name.isBlank())
        SemesterDateRows(dateTexts) { i, text -> dateTexts = dateTexts.toMutableList().also { it[i] = text } }
        SemesterCheck(candidate, unparsed)
    }
}

/**
 * 학기 목록의 한 줄. 위에서부터 학기 이름, 상태(예정 · {시작일} 시작 / 지금 · {지금 기간} / 끝남).
 * [highlighted]면 강조색 바탕으로 칠해진다.
 */
@Composable
private fun SemesterItem(sem: SemesterDTO, highlighted: Boolean, onClick: () -> Unit) {
    val c = LocalPalette.current
    val status = when {
        today() < sem.regularStartDate -> "예정 · ${sem.regularStartDate.short()} 시작"
        today() > sem.vacationEndDate -> "끝남"
        else -> "지금 · ${termLabel(sem, today()).substringAfter(" · ")}"
    }
    Column(
        Modifier.fillMaxWidth()
            .interactive(
                onClick,
                MSShape.md,
                if (highlighted) c.surfaceSelected else Color.Transparent,
                if (highlighted) c.surfaceSelected else c.surfaceHover,
            )
            .padding(horizontal = MSSpace.md, vertical = 5.dp),
    ) {
        Txt(sem.name, MSType.bodyStrong, if (highlighted) c.textOnAccent else c.text, maxLines = 1)
        Txt(status, MSType.caption, if (highlighted) c.textOnAccent else c.textSecondary, maxLines = 1)
    }
}

/**
 * 저장된 학기의 상세. 위에서부터:
 *  1. 학기 이름 칸과 이 학기의 사용 건수
 *  2. 정규학기·계절학기·방학의 시작일~종료일 세 줄
 *  3. 날짜가 맞으면 달 축 위의 기간 막대([SemesterTimeline]), 모든 칸이 날짜인데 순서가 맞지 않으면 그 까닭
 *  4. 아래 고정: 학기 삭제, 되돌리기, 저장 확인
 * 저장하거나 지우면 [onDone]이 실행된다. 저장했을 때만 저장된 학기가 전달되고, 지웠으면 null이다.
 */
@Composable
private fun SemesterDetail(appState: AppState, sem: SemesterDTO, onDone: (SemesterDTO?) -> Unit) {
    val c = LocalPalette.current
    var deleting by remember { mutableStateOf(false) }
    val usageCount = appState.screenData(sem.id) { usagesOf(sem.id, includeCanceled = true).size } ?: return
    var name by remember { mutableStateOf(sem.name) }
    val original = sem.dateInputs()
    // 날짜 여섯 칸에 적힌 글자. 순서는 dateInputs()와 같다.
    var dateTexts by remember { mutableStateOf(original) }
    fun setDate(i: Int, text: String) { dateTexts = dateTexts.toMutableList().also { it[i] = text } }
    val dates = dateTexts.map { parseDate(it) }
    // 날짜 형식이 아닌 칸의 번호
    val unparsed = dateTexts.indices.filter { dates[it] == null }
    // 적힌 날짜로 만든 학기. 날짜가 비었거나 순서가 맞지 않으면 실패이고, 순서에 대한 까닭은 3번에 표시된다.
    val candidate = buildSemester(sem.id, name, dates)
    val dirty = dateTexts.indices.count { dateTexts[it] != original[it] } + if (name != sem.name) 1 else 0
    // 저장하지 않은 변경이 있으면 다른 곳으로 옮길 때 버릴지 묻는다.
    ReportUnsaved(appState, dirty > 0, form = true)

    /** 1. 학기 이름 칸, 그 옆에 이 학기의 사용 건수(취소된 것 포함) */
    @Composable
    fun firstRow() {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSInput(name, { name = it }, Modifier.width(260.dp), invalid = name.isBlank())
            Txt("이 학기의 사용 ${usageCount}건", MSType.table, c.textSecondary)
        }
    }

    /** 2. 기간마다 한 줄: 정규학기, 계절학기, 방학. 줄마다 기간 이름과 시작일~종료일 칸 */
    @Composable
    fun dateRows() = SemesterDateRows(dateTexts, ::setDate)

    /** 3. 날짜가 맞으면 기간 막대, 모든 칸이 날짜인데 순서가 맞지 않으면 그 까닭. 날짜 형식이 아닌 칸이 있으면 둘 다 없다. */
    @Composable
    fun timeline() = SemesterCheck(candidate, unparsed.isNotEmpty())

    /** 4. 아래 고정: 왼쪽에 학기 삭제(새 학기가 아닐 때)와 삭제가 막힌 까닭, 오른쪽에 저장하지 않은 변경 수·되돌리기·저장 확인 */
    @Composable
    fun footer() {
        DetailFooter(
            dirty = dirty,
            // 되돌리기: 저장된 이름과 날짜로 되돌린다.
            onRevert = {
                name = sem.name
                dateTexts = original
            },
            saveLabel = "저장 확인",
            // 저장 확인: 저장된 학기가 사이드바의 학기로도 선택된다.
            onSave = {
                val toSave = candidate.getOrThrow()
                appState.write(
                    "학기 저장 완료",
                    then = {
                        appState.selectSemester(it)
                        onDone(it)
                    },
                ) { saveSemester(toSave) }
            },
            canSave = dirty > 0 && candidate.isSuccess && unparsed.isEmpty(),
        ) {
            MSButton("학기 삭제…", { deleting = true }, kind = Btn.DangerWeak, size = BtnSize.Sm, enabled = usageCount == 0)
            if (usageCount > 0) Txt("신청 내역이 있는 학기는 삭제할 수 없습니다.", MSType.caption, c.textSecondary)
        }
    }

    /** 학기 삭제 확인 창. 사이드바에서 고른 학기를 지우면 남은 학기 가운데 첫째로 바뀐다. */
    @Composable
    fun deleteDialog() {
        if (deleting) MSConfirmDialog(
            "‘${sem.name}’ 학기를 삭제하시겠습니까?", confirmLabel = "삭제 확인", cancelLabel = "닫기", confirmKind = Btn.Danger, onDismiss = { deleting = false },
            onConfirm = {
                appState.write(
                    "학기 삭제 완료",
                    then = {
                        if (appState.semesterId == sem.id) appState.read({ semesters() }) { left -> left.firstOrNull()?.let(appState::selectSemester) ?: run { appState.semesterId = null } }
                        onDone(null)
                    },
                ) { deleteSemester(sem.id) }
            },
        )
    }

    Column(Modifier.fillMaxSize()) {
        // 1~3번은 스크롤되고, 4번은 아래에 고정된다.
        Column(Modifier.weight(1f).fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            firstRow()
            dateRows()
            timeline()
        }
        footer()
    }
    deleteDialog()
}

/** 정규학기·방학·계절학기를 달 축 위에 막대로 */
@Composable
private fun SemesterTimeline(sm: SemesterDTO) {
    val c = LocalPalette.current
    val start = LocalDate(sm.regularStartDate.year, sm.regularStartDate.month.number, 1)
    val lastDay = listOf(sm.regularEndDate, sm.vacationEndDate, sm.seasonalEndDate).max()
    val end = LocalDate(lastDay.year, lastDay.month.number, 1).plus(1, DateTimeUnit.MONTH)
    MSPanel(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp).padding(MSSpace.xl)) {
            val axis = HorizontalAxis(0f, start.daysUntil(end).toFloat(), maxWidth)
            fun x(d: LocalDate): Dp = axis.x(start.daysUntil(d).toFloat())
            var m = start
            while (m < end) {
                Box(Modifier.offset(x = x(m)).width(1.dp).fillMaxHeight().background(c.lineSubtle))
                Txt("${m.month.number}월", MSType.caption, c.textSecondary, Modifier.offset(x = x(m) + 4.dp))
                m = m.plus(1, DateTimeUnit.MONTH)
            }
            // 기간마다 막대 하나: (시작일 to 종료일, 줄 번호, 이름 to 채워 그리는지). 정규학기만 채워 그린다.
            listOf(Triple(sm.regularStartDate to sm.regularEndDate, 0, "정규학기" to true), Triple(sm.vacationStartDate to sm.vacationEndDate, 2, "방학" to false), Triple(sm.seasonalStartDate to sm.seasonalEndDate, 1, "계절학기" to false)).forEach { (span, row, style) ->
                val sx = x(span.first)
                TimelineBar(sx, 24.dp + 30.dp * row, x(span.second.plus(1, DateTimeUnit.DAY)) - sx, 22.dp, style.first, style.second)
            }
            val t = today()
            if (t in start..end) {
                Box(Modifier.offset(x = x(t)).width(2.dp).fillMaxHeight().background(c.danger))
                Txt("오늘", MSType.caption, c.danger, Modifier.offset(x = x(t) + 4.dp, y = 104.dp))
            }
        }
    }
}
