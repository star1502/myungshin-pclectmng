package com.example.pclectmng.occupy.ui.settings.semesters

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dayName
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.parseDate
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.semesterOf
import com.example.pclectmng.occupy.ui.common.short
import com.example.pclectmng.occupy.ui.common.termLabel
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.onForeignKey
import com.example.pclectmng.occupy.ui.onUnique
import com.example.pclectmng.occupy.ui.settings.DetailFooter
import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import com.example.pclectmng.occupy.ui.settings.leftLine
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.ui.common.MSDialog
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape

/** 최근 학기 다음 날부터 반년. 학기 정보가 없을 때는 해당 학년의 3월/9월 기준. */
internal fun nextSemester(semesters: List<SemesterDTO>, today: LocalDate): SemesterDTO {
    val start = semesters.maxOfOrNull { it.vacationEndDate }?.plus(1, DateTimeUnit.DAY)
        ?: when (today.month.number) {
            1, 2 -> LocalDate(today.year - 1, 9, 1)
            in 3..8 -> LocalDate(today.year, 3, 1)
            else -> LocalDate(today.year, 9, 1)
        }
    val first = start.month.number in 3..8
    val year = if (start.month.number < 3) start.year - 1 else start.year
    val label = "$year-${if (first) 1 else 2}"
    var name = label
    var n = 2
    while (semesters.any { it.name == name }) name = "$label (${n++})"
    val seasonal = start.plus(16 * 7, DateTimeUnit.DAY)
    return SemesterDTO(
        name = name, regularStartDate = start, regularEndDate = seasonal.plus(-1, DateTimeUnit.DAY),
        seasonalStartDate = seasonal, seasonalEndDate = seasonal.plus(20, DateTimeUnit.DAY),
        vacationStartDate = seasonal.plus(21, DateTimeUnit.DAY),
        vacationEndDate = start.plus(6, DateTimeUnit.MONTH).plus(-1, DateTimeUnit.DAY),
    )
}

@Composable
fun SemestersScreen(appState: AppState) {
    val c = LocalPalette.current
    val semesters = remember(appState.revision) { appState.db.semesters() }
    var draft by remember { mutableStateOf<SemesterDTO?>(null) }
    var selected by remember { mutableStateOf(semesterOf(semesters, today())?.id ?: semesters.firstOrNull()?.id) }
    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("학기", "${semesters.size}개 학기") {
            MSButton("학기 추가", {
                draft = nextSemester(semesters, today())
            }, icon = Lucide.plus)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.width(280.dp).fillMaxHeight().background(c.surfaceWindow).verticalScroll(rememberScrollState()).padding(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                semesters.forEach { sem ->
                    val on = draft == null && sem.id == selected
                    val status = when {
                        today() < sem.regularStartDate -> "예정 · ${sem.regularStartDate.short()} 시작"
                        today() > sem.vacationEndDate -> "끝남"
                        else -> "지금 · ${termLabel(sem, today()).substringAfter(" · ")}"
                    }
                    Column(
                        Modifier.fillMaxWidth().interactive({ draft = null; selected = sem.id }, MSShape.md, if (on) c.surfaceSelected else androidx.compose.ui.graphics.Color.Transparent, if (on) c.surfaceSelected else c.surfaceHover)
                            .padding(horizontal = MSSpace.md, vertical = 5.dp),
                    ) {
                        Txt(sem.name, MSType.bodyStrong, if (on) c.textOnAccent else c.text, maxLines = 1)
                        Txt(status, MSType.caption, if (on) c.textOnAccent else c.textSecondary, maxLines = 1)
                    }
                }
                if (semesters.isEmpty()) MSEmpty("학기가 없어요", "‘학기 추가’로 첫 학기를 만들어 주세요.")
            }
            Box(Modifier.weight(1f).fillMaxHeight().leftLine(c.line)) {
                (draft ?: semesters.firstOrNull { it.id == selected })?.let { sem ->
                    key(sem.id, appState.revision) {
                        SemesterDetail(appState, sem) { saved ->
                            if (draft == null || saved != null) selected = saved?.id
                            draft = null
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SemesterDetail(appState: AppState, sem: SemesterDTO, onDone: (SemesterDTO?) -> Unit) {
    val c = LocalPalette.current
    val adding = sem.id.value == 0L
    var deleting by remember { mutableStateOf(false) }
    val usageCount = remember(sem.id, appState.revision) { appState.db.usagesOf(sem.id, includeCanceled = true).size }
    var name by remember { mutableStateOf(sem.name) }
    val fields = remember {
        mutableStateOf(
            listOf(sem.regularStartDate, sem.regularEndDate, sem.vacationStartDate, sem.vacationEndDate, sem.seasonalStartDate, sem.seasonalEndDate)
                .map { it.input() },
        )
    }
    var f by fields
    fun set(i: Int, v: String) { f = f.toMutableList().also { it[i] = v } }
    val d = f.map { parseDate(it) }
    val invalid = f.indices.filter { d[it] == null }
    val candidate = runCatching {
        SemesterDTO(
            id = sem.id,
            name = name.trim(),
            regularStartDate = d[0]!!,
            regularEndDate = d[1]!!,
            seasonalStartDate = d[4]!!,
            seasonalEndDate = d[5]!!,
            vacationStartDate = d[2]!!,
            vacationEndDate = d[3]!!,
        ).also {
            require(it.regularEndDate < it.seasonalStartDate) { "계절학기 시작일은 정규학기 종료일 이후로 지정하세요." }
            require(it.seasonalEndDate < it.vacationStartDate) { "방학 시작일은 계절학기 종료일 이후로 지정하세요." }
        }
    }
    val original = listOf(sem.regularStartDate, sem.regularEndDate, sem.vacationStartDate, sem.vacationEndDate, sem.seasonalStartDate, sem.seasonalEndDate).map { it.input() }
    val dirty = f.indices.count { f[it] != original[it] } + if (name != sem.name) 1 else 0

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                MSInput(name, { name = it }, Modifier.width(260.dp), invalid = name.isBlank())
                Txt("이 학기의 사용 ${usageCount}건", MSType.table, c.textSecondary)
            }
            listOf("정규학기" to 0, "계절학기" to 4, "방학" to 2).forEach { (label, i) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    Txt(label, MSType.tableStrong, modifier = Modifier.width(72.dp))
                    DateField(f[i], { set(i, it) })
                    d[i]?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
                    Txt("–", MSType.table, c.textSecondary)
                    DateField(f[i + 1], { set(i + 1, it) })
                    d[i + 1]?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
                }
            }
            candidate.getOrNull()?.let { SemesterTimeline(it) }
            candidate.exceptionOrNull()?.let { if (invalid.isEmpty()) MSBannerText(Tone.Danger, it.message.orEmpty()) }
        }
        DetailFooter(
            dirty = if (adding) dirty + 1 else dirty,
            onRevert = { if (adding) onDone(null) else { name = sem.name; f = original } },
            saveLabel = "저장 확인",
            onSave = {
                val sm = candidate.getOrThrow()
                appState.write("학기 저장 완료", onError = onUnique("이미 존재하는 학기입니다.")) {
                    if (adding) insertSemester(sm) else { updateSemester(sm); sm }
                }?.let {
                    appState.selectSemester(it)
                    onDone(it)
                }
            },
            canSave = (adding || dirty > 0) && candidate.isSuccess && invalid.isEmpty(),
        ) {
            if (!adding) MSButton("학기 삭제…", { deleting = true }, kind = Btn.DangerWeak, size = BtnSize.Sm, enabled = usageCount == 0)
            if (usageCount > 0) Txt("신청 내역이 있는 학기는 삭제할 수 없습니다.", MSType.caption, c.textSecondary)
        }
    }
    if (deleting) MSDialog("‘${sem.name}’ 학기를 삭제하시겠습니까?", footer = {
        MSButton("닫기", { deleting = false })
        MSButton("삭제 확인", {
            appState.write("학기 삭제 완료", onError = onForeignKey("신청 내역이 있는 학기는 삭제할 수 없습니다.")) {
                deleteSemester(sem.id)
            }?.let {
                if (appState.semesterId == sem.id) appState.semesterId = appState.db.semesters().firstOrNull()?.id
                onDone(null)
            }
        }, kind = Btn.Danger)
    })
}

/** 정규학기·방학·계절학기를 달 축 위에 막대로 */
@Composable
private fun SemesterTimeline(sm: SemesterDTO) {
    val c = LocalPalette.current
    val start = LocalDate(sm.regularStartDate.year, sm.regularStartDate.month.number, 1)
    val lastDay = listOf(sm.regularEndDate, sm.vacationEndDate, sm.seasonalEndDate).max()
    val end = LocalDate(lastDay.year, lastDay.month.number, 1).plus(1, DateTimeUnit.MONTH)
    val total = start.daysUntil(end).toFloat()
    MSPanel(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp).padding(MSSpace.xl)) {
            fun x(d: LocalDate): Dp = maxWidth * (start.daysUntil(d) / total)
            var m = start
            while (m < end) {
                Box(Modifier.offset(x = x(m)).width(1.dp).fillMaxHeight().background(c.lineSubtle))
                Txt("${m.month.number}월", MSType.caption, c.textSecondary, Modifier.offset(x = x(m) + 4.dp))
                m = m.plus(1, DateTimeUnit.MONTH)
            }
            @Composable
            fun bar(a: LocalDate, b: LocalDate, row: Int, label: String, filled: Boolean) {
                Box(
                    Modifier.offset(x = x(a), y = 24.dp + 30.dp * row).width(x(b.plus(1, DateTimeUnit.DAY)) - x(a)).height(22.dp)
                        .background(if (filled) c.accent else c.surfaceSelectedMuted, MSShape.sm)
                        .border(MSStroke.thin, if (filled) c.accent else c.lineStrong, MSShape.sm).padding(horizontal = MSSpace.sm),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt(label, MSType.caption, if (filled) c.textOnAccent else c.text, maxLines = 1) }
            }
            bar(sm.regularStartDate, sm.regularEndDate, 0, "정규학기", true)
            bar(sm.vacationStartDate, sm.vacationEndDate, 2, "방학", false)
            bar(sm.seasonalStartDate, sm.seasonalEndDate, 1, "계절학기", false)
            val t = today()
            if (t in start..end) {
                Box(Modifier.offset(x = x(t)).width(2.dp).fillMaxHeight().background(c.danger))
                Txt("오늘", MSType.caption, c.danger, Modifier.offset(x = x(t) + 4.dp, y = 104.dp))
            }
        }
    }
}
