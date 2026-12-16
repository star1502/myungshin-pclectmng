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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus

@Composable
fun SemestersScreen(appState: AppState) {
    val c = LocalPalette.current
    val semesters = remember(appState.revision) { appState.db.semesters() }
    var selected by remember { mutableStateOf(semesterOf(semesters, today())?.id ?: semesters.firstOrNull()?.id) }
    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("학기", "${semesters.size}개 학기") {
            MSButton("학기 추가", {
                // 마지막 학기의 방학 다음 날부터: 정규학기 16주, 이어서 방학 10주, 방학 안에 계절학기 약 3주
                val regularStart = semesters.firstOrNull()?.vacationEndDate?.plus(1, DateTimeUnit.DAY) ?: today()
                val regularEnd = regularStart.plus(15 * 7 + 4, DateTimeUnit.DAY)
                val vacationStart = regularEnd.plus(1, DateTimeUnit.DAY)
                var n = 1
                while (semesters.any { it.name == "새 학기 $n" }) n++
                appState.write("학기 ‘새 학기 $n’이 추가됨", onError = onUnique("다른 인스턴스에서 동일한 학기를 추가하려고 시도하므로 학기를 추가할 수 없습니다.")) {
                    insertSemester(
                        SemesterDTO(
                            name = "새 학기 $n",
                            regularStartDate = regularStart,
                            regularEndDate = regularEnd,
                            seasonalStartDate = vacationStart.plus(5, DateTimeUnit.DAY),
                            seasonalEndDate = vacationStart.plus(5 + 3 * 7 - 1, DateTimeUnit.DAY),
                            vacationStartDate = vacationStart,
                            vacationEndDate = vacationStart.plus(10 * 7 - 1, DateTimeUnit.DAY),
                        ),
                    )
                }?.let { selected = it.id }
            }, icon = Lucide.plus)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.width(280.dp).fillMaxHeight().background(c.surfaceWindow).verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                semesters.forEach { sem ->
                    val on = sem.id == selected
                    val status = when {
                        today() < sem.regularStartDate -> "예정 · ${sem.regularStartDate.short()} 시작"
                        today() > sem.vacationEndDate -> "끝남"
                        else -> "지금 · ${termLabel(sem, today()).substringAfter(" · ")}"
                    }
                    Column(
                        Modifier.fillMaxWidth().interactive({ selected = sem.id }, RoundedCornerShape(6.dp), if (on) c.surfaceSelected else androidx.compose.ui.graphics.Color.Transparent, if (on) c.surfaceSelected else c.surfaceHover)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Txt(sem.name, MSType.bodyStrong, if (on) c.textOnAccent else c.text, maxLines = 1)
                        Txt(status, MSType.caption, if (on) c.textOnAccent else c.textSecondary, maxLines = 1)
                    }
                }
                if (semesters.isEmpty()) MSEmpty("학기가 없어요", "‘학기 추가’로 첫 학기를 만들어 주세요.")
            }
            Box(Modifier.weight(1f).fillMaxHeight().leftLine(c.line)) {
                semesters.firstOrNull { it.id == selected }?.let { sem -> key(sem.id, appState.revision) { SemesterDetail(appState, sem) { selected = null } } }
            }
        }
    }
}

@Composable
private fun SemesterDetail(appState: AppState, sem: SemesterDTO, onDeleted: () -> Unit) {
    val c = LocalPalette.current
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
    // 입력 순서: 정규학기 시작·끝, 방학 시작·끝, 계절학기 시작·끝 — 모두 필수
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
        )
    }
    val original = listOf(sem.regularStartDate, sem.regularEndDate, sem.vacationStartDate, sem.vacationEndDate, sem.seasonalStartDate, sem.seasonalEndDate).map { it.input() }
    val dirty = f.indices.count { f[it] != original[it] } + if (name != sem.name) 1 else 0

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MSInput(name, { name = it }, Modifier.width(260.dp), invalid = name.isBlank())
                Txt("이 학기의 사용 ${usageCount}건", MSType.table, c.textSecondary)
            }
            listOf("정규학기" to 0, "방학" to 2, "계절학기" to 4).forEach { (label, i) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Txt(label, MSType.tableStrong, modifier = Modifier.width(72.dp))
                    MSInput(f[i], { set(i, it) }, Modifier.width(150.dp), invalid = i in invalid)
                    d[i]?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
                    Txt("–", MSType.table, c.textSecondary)
                    MSInput(f[i + 1], { set(i + 1, it) }, Modifier.width(150.dp), invalid = i + 1 in invalid)
                    d[i + 1]?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
                    if (i == 4) Txt("계절학기는 방학 안에 있어야 해요", MSType.caption, c.textSecondary)
                }
            }
            candidate.getOrNull()?.let { SemesterTimeline(it) }
            candidate.exceptionOrNull()?.let { if (invalid.isEmpty()) MSBannerText(Tone.Danger, it.message.orEmpty()) }
            candidate.getOrNull()?.let { sm -> SemesterChecks(sm) }
        }
        DetailFooter(
            dirty = dirty,
            onRevert = { name = sem.name; f = original },
            onSave = { candidate.getOrNull()?.let { sm -> appState.write("학기 ${quoted(sm.name, "이", "가")} 저장됨", onError = onUnique("이미 존재하는 학기입니다.")) { updateSemester(sm) } } },
            canSave = dirty > 0 && candidate.isSuccess && invalid.isEmpty(),
        ) {
            MSButton("학기 지우기", { appState.write("학기 ${quoted(sem.name, "이", "가")} 삭제됨", onError = onForeignKey("다른 인스턴스에서 이 학기에 사용을 등록했으므로 이 학기를 삭제할 수 없습니다.")) { deleteSemester(sem.id) }?.let { onDeleted() } }, kind = Btn.DangerWeak, size = BtnSize.Sm, enabled = usageCount == 0)
            if (usageCount > 0) Txt("이 학기에는 사용이 ${usageCount}건 있어서 학기 지우기가 막혀 있어요", MSType.caption, c.textSecondary)
        }
    }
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
        BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp).padding(16.dp)) {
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
                        .background(if (filled) c.accent else c.surfaceSelectedMuted, RoundedCornerShape(4.dp))
                        .border(1.dp, if (filled) c.accent else c.lineStrong, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt(label, MSType.caption, if (filled) c.textOnAccent else c.text, maxLines = 1) }
            }
            bar(sm.regularStartDate, sm.regularEndDate, 0, "정규학기", true)
            bar(sm.vacationStartDate, sm.vacationEndDate, 1, "방학", false)
            bar(sm.seasonalStartDate, sm.seasonalEndDate, 2, "계절학기", false)
            val t = today()
            if (t in start..end) {
                Box(Modifier.offset(x = x(t)).width(2.dp).fillMaxHeight().background(c.danger))
                Txt("오늘", MSType.caption, c.danger, Modifier.offset(x = x(t) + 4.dp, y = 104.dp))
            }
        }
    }
}

@Composable
private fun SemesterChecks(sm: SemesterDTO) {
    val c = LocalPalette.current
    val vs = sm.vacationStartDate
    val ve = sm.vacationEndDate
    val ss = sm.seasonalStartDate
    val se = sm.seasonalEndDate
    val inside = ss >= vs && se <= ve
    val gap = sm.regularEndDate.daysUntil(vs) - 1
    // 맞는 점검은 따로 알리지 않고, 어긋난 것만 보여 준다
    val warnings = buildList {
        if (vs <= sm.regularEndDate) add("정규학기와 방학이 겹침. 방학 시작일은 정규학기 종료일 이후여야 함.")
        if (!inside) add("계절학기가 방학 밖으로 나감. 계절학기 기간을 방학 안으로 조정 필요.")
        if (gap > 0) add("정규학기 끝(${sm.regularEndDate.short()})과 방학 시작(${vs.short()}) 사이에 어느 기간에도 속하지 않는 날 ${gap}일 있음")
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        warnings.forEach { text ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ic(Lucide.triangleAlert, c.warningStrong, Modifier.padding(top = 2.dp), 14.dp)
                Txt(text, MSType.table, c.warningText)
            }
        }
    }
}
