package com.example.pclectmng.occupy.ui.settings.semesters

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

private fun SemesterDTO.dateInputs() = listOf(regularStartDate, regularEndDate, vacationStartDate, vacationEndDate, seasonalStartDate, seasonalEndDate).map { it.input() }

@Composable
fun SemestersScreen(appState: AppState) {
    val c = LocalPalette.current
    val semesters = appState.screenData { semesters() } ?: return
    var draft by remember { mutableStateOf<SemesterDTO?>(null) }
    var selected by remember { mutableStateOf(semesterOf(semesters, today())?.id ?: semesters.firstOrNull()?.id) }
    Column(Modifier.fillMaxSize().background(c.surface)) {
        ScreenHeader("학기", inlineSubtitle = "${semesters.size}개 학기", controls = {
            MSButton("학기 추가", { appState.read({ suggestNextSemester() }) { draft = it } }, icon = Lucide.plus)
        })
        MasterDetailSplit(
            Modifier.weight(1f), listWidth = 280.dp, listBackground = c.surfaceWindow,
            listModifier = Modifier.fadingVerticalScroll().padding(MSSpace.md), listArrangement = Arrangement.spacedBy(MSSpace.xxs),
            list = {
                semesters.forEach { sem ->
                    val on = draft == null && sem.id == selected
                    val status = when {
                        today() < sem.regularStartDate -> "예정 · ${sem.regularStartDate.short()} 시작"
                        today() > sem.vacationEndDate -> "끝남"
                        else -> "지금 · ${termLabel(sem, today()).substringAfter(" · ")}"
                    }
                    Column(
                        Modifier.fillMaxWidth()
                            .interactive(
                                {
                                    draft = null
                                    selected = sem.id
                                },
                                MSShape.md,
                                if (on) c.surfaceSelected else Color.Transparent,
                                if (on) c.surfaceSelected else c.surfaceHover,
                            )
                            .padding(horizontal = MSSpace.md, vertical = 5.dp),
                    ) {
                        Txt(sem.name, MSType.bodyStrong, if (on) c.textOnAccent else c.text, maxLines = 1)
                        Txt(status, MSType.caption, if (on) c.textOnAccent else c.textSecondary, maxLines = 1)
                    }
                }
                if (semesters.isEmpty()) MSEmpty(
                    "학기가 없어요", "‘학기 추가’로 첫 학기를 만들어 주세요.", icon = Lucide.calendarRange,
                    actionLabel = "학기 추가", onAction = { appState.read({ suggestNextSemester() }) { draft = it } },
                )
            },
            detail = {
                (draft ?: semesters.firstOrNull { it.id == selected })?.let { sem ->
                    key(sem.id, appState.revision) {
                        SemesterDetail(appState, sem) { saved ->
                            if (draft == null || saved != null) selected = saved?.id
                            draft = null
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun SemesterDetail(appState: AppState, sem: SemesterDTO, onDone: (SemesterDTO?) -> Unit) {
    val c = LocalPalette.current
    val adding = sem.id.value == 0L
    var deleting by remember { mutableStateOf(false) }
    val usageCount = appState.screenData(sem.id) { usagesOf(sem.id, includeCanceled = true).size } ?: return
    var name by remember { mutableStateOf(sem.name) }
    val original = sem.dateInputs()
    var f by remember { mutableStateOf(original) }
    fun set(i: Int, v: String) { f = f.toMutableList().also { it[i] = v } }
    val d = f.map { parseDate(it) }
    val invalid = f.indices.filter { d[it] == null }
    val candidate = runCatching {
        SemesterDTO(sem.id, name.trim(), d[0]!!, d[1]!!, d[4]!!, d[5]!!, d[2]!!, d[3]!!).also {
            require(it.regularEndDate < it.seasonalStartDate) { "계절학기 시작일은 정규학기 종료일 이후로 지정하세요." }
            require(it.seasonalEndDate < it.vacationStartDate) { "방학 시작일은 계절학기 종료일 이후로 지정하세요." }
        }
    }
    val dirty = f.indices.count { f[it] != original[it] } + if (name != sem.name) 1 else 0

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                MSInput(name, { name = it }, Modifier.width(260.dp), invalid = name.isBlank())
                Txt("이 학기의 사용 ${usageCount}건", MSType.table, c.textSecondary)
            }
            listOf("정규학기" to 0, "계절학기" to 4, "방학" to 2).forEach { (label, i) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    Txt(label, MSType.tableStrong, modifier = Modifier.width(72.dp))
                    DateRangeInputs(f[i], { set(i, it) }, f[i + 1], { set(i + 1, it) }, showDayNames = true)
                }
            }
            candidate.getOrNull()?.let { SemesterTimeline(it) }
            candidate.exceptionOrNull()?.let { if (invalid.isEmpty()) MSBannerText(Tone.Danger, it.message.orEmpty()) }
        }
        DetailFooter(
            dirty = if (adding) dirty + 1 else dirty,
            onRevert = {
                if (adding) onDone(null)
                else {
                    name = sem.name
                    f = original
                }
            },
            saveLabel = "저장 확인",
            onSave = {
                val sm = candidate.getOrThrow()
                appState.write(
                    "학기 저장 완료",
                    then = {
                        appState.selectSemester(it)
                        onDone(it)
                    },
                ) { saveSemester(sm) }
            },
            canSave = (adding || dirty > 0) && candidate.isSuccess && invalid.isEmpty(),
        ) {
            if (!adding) MSButton("학기 삭제…", { deleting = true }, kind = Btn.DangerWeak, size = BtnSize.Sm, enabled = usageCount == 0)
            if (usageCount > 0) Txt("신청 내역이 있는 학기는 삭제할 수 없습니다.", MSType.caption, c.textSecondary)
        }
    }
    if (deleting) MSConfirmDialog(
        "‘${sem.name}’ 학기를 삭제하시겠습니까?", confirmLabel = "삭제 확인", cancelLabel = "닫기", confirmKind = Btn.Danger, onDismiss = { deleting = false },
        onConfirm = {
            appState.write(
                "학기 삭제 완료",
                then = {
                    if (appState.semesterId == sem.id) appState.read({ semesters() }) { appState.semesterId = it.firstOrNull()?.id }
                    onDone(null)
                },
            ) { deleteSemester(sem.id) }
        },
    )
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
