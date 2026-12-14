package com.example.pclectmng.occupy.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.ProgramId
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.CrBannerText
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrCheckbox
import com.example.pclectmng.occupy.ui.common.CrChip
import com.example.pclectmng.occupy.ui.common.CrDialog
import com.example.pclectmng.occupy.ui.common.CrField
import com.example.pclectmng.occupy.ui.common.CrInput
import com.example.pclectmng.occupy.ui.common.CrSegmented
import com.example.pclectmng.occupy.ui.common.CrSelect
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.withJosa

private class UsageInfoData(
    val usage: RoomUsageEntity,
    val required: Set<ProgramId>,
    val programs: List<ProgramEntity>,
    val installed: List<ClassroomProgramEntity>,
    val rooms: List<ClassroomEntity>,
)

/**
 * 사용 정보 수정 — 유형·확정 여부·이름·인원·사용자·부서·연락처·메모·필요한 프로그램.
 * 시간·강의실은 일정에 딸린 값이라 ‘일정 수정’([EditDialog])에서 바꾼다.
 */
@Composable
fun UsageInfoDialog(s: AppState, usageId: RoomUsageId, rooms: List<ClassroomEntity>) {
    val c = LocalPalette.current
    val d = remember(usageId) {
        s.db.findUsage(usageId)?.let { u ->
            val used = s.db.occupanciesOf(u.id).map { it.classroomId }.toSet()
            UsageInfoData(u, s.db.requiredProgramIds(u.id), s.db.programs(), s.db.classroomPrograms(), rooms.filter { it.id in used })
        }
    } ?: run { s.sheet = null; return }
    val u = d.usage

    var type by remember { mutableStateOf(u.usageType) }
    var pending by remember { mutableStateOf(u.isPending) }
    var name by remember { mutableStateOf(u.usageName) }
    var headcount by remember { mutableStateOf(u.headcount.toString()) }
    var user by remember { mutableStateOf(u.userName) }
    var dept by remember { mutableStateOf(u.department.orEmpty()) }
    var contact by remember { mutableStateOf(u.userContact.orEmpty()) }
    var memo by remember { mutableStateOf(u.memo.orEmpty()) }
    var required by remember { mutableStateOf(d.required) }

    val people = headcount.toIntOrNull() ?: 0
    val problem = when {
        name.isBlank() -> "사용 이름을 써 주세요."
        people <= 0 -> "사용 인원을 숫자로 써 주세요."
        user.isBlank() -> "사용자를 써 주세요."
        else -> null
    }
    val updated = if (problem != null) null else u.copy(
        usageType = type, isPending = pending, headcount = people,
        usageName = name.trim(), userName = user.trim(),
        department = dept.trim().ifEmpty { null }, userContact = contact.trim().ifEmpty { null },
        memo = memo.trim().ifEmpty { null },
    )
    val unchanged = updated == u && required == d.required
    val programName = d.programs.associate { it.id to it.name }
    val notes = buildList {
        d.rooms.filter { people > it.capacity }.forEach { add("사용 인원이 ${it.name} 정원 ${it.capacity}석보다 ${people - it.capacity}명 많아요.") }
        d.rooms.forEach { r ->
            required.filter { pid -> d.installed.none { it.classroomId == r.id && it.programId == pid } }.forEach { pid ->
                add("${r.name}에 ${withJosa(programName[pid].orEmpty(), "이", "가")} 없어요.")
            }
        }
    }

    CrDialog(
        title = "사용 정보를 바꿔 주세요",
        subtitle = "‘${u.usageName}’ · ${period(u.startDate, u.endDate)}. 시간과 강의실은 시간표에서 일정을 골라 ‘일정 수정’으로 바꿔요.",
        width = 680.dp,
        footer = {
            problem?.let { HelpText(it, c.danger, Lucide.circleAlert) }
            Spacer(Modifier.weight(1f))
            CrButton("닫기", { s.sheet = null })
            CrButton(
                "저장",
                onClick = {
                    if (updated != null) {
                        val programs = required.takeIf { it != d.required }
                        s.write("‘${updated.usageName}’ 사용 정보가 바뀌었어요") { updateUsageInfo(updated, programs) }?.let { s.sheet = null }
                    }
                },
                kind = Btn.Primary,
                enabled = updated != null && !unchanged,
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CrSegmented(UsageType.entries.map { it.label }, UsageType.entries.indexOf(type), { type = UsageType.entries[it] })
            CrCheckbox(pending, { pending = !pending }, "확정 전 예약으로 두기")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CrField("사용 이름", Modifier.weight(1f)) { CrInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = name.isBlank()) }
            CrField("사용 인원", Modifier.width(120.dp)) {
                CrInput(headcount, { headcount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), invalid = people <= 0, suffix = "명")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CrField("사용자", Modifier.weight(1f)) { CrInput(user, { user = it }, Modifier.fillMaxWidth(), invalid = user.isBlank()) }
            CrField("사용 부서", Modifier.weight(1f), optional = true) { CrInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
            CrField("연락처", Modifier.weight(1f), optional = true) { CrInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
        }
        CrField("메모", optional = true) { CrInput(memo, { memo = it }, Modifier.fillMaxWidth()) }
        CrField("필요한 프로그램", optional = true) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                required.forEach { pid -> CrChip(programName[pid].orEmpty(), true, {}, onRemove = { required = required - pid }) }
                val rest = d.programs.filter { it.id !in required }
                if (rest.isNotEmpty()) CrSelect("프로그램 더하기", rest.map { it.name }, { required = required + rest[it].id }, Modifier.width(200.dp))
                else if (d.programs.isEmpty()) Txt("등록된 프로그램이 없어요. 설정의 ‘프로그램’에서 추가할 수 있어요.", CrType.caption, c.textSecondary)
            }
        }
        notes.forEach { CrBannerText(Tone.Warning, it) }
    }
}
