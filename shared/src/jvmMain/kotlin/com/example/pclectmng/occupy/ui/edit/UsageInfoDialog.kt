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
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.db.entity.ProgramId
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSField
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.withJosa
import com.example.pclectmng.occupy.ui.onForeignKey

private class UsageInfoData(
    val usage: RoomUsageDTO,
    val required: Set<ProgramId>,
    val programs: List<ProgramDTO>,
    val rooms: List<ClassroomDTO>,
)

/**
 * 사용 정보 수정 — 유형·확정 여부·이름·인원·사용자·부서·연락처·메모·필요한 프로그램.
 * 시간·강의실은 일정에 딸린 값이라 ‘일정 수정’([EditDialog])에서 바꾼다.
 */
@Composable
fun UsageInfoDialog(appState: AppState, usageId: RoomUsageId, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val d = remember(usageId) {
        appState.db.findUsage(usageId)?.let { u ->
            val used = u.roomOccupancies.map { it.classroomId }.toSet()
            UsageInfoData(u, u.usingPrograms.map { it.id }.toSet(), appState.db.programs(), rooms.filter { it.id in used })
        }
    } ?: run { appState.sheet = null; return }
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
        name.isBlank() -> "사용 이름 입력 필요."
        people <= 0 -> "사용 인원은 숫자로 입력 필요."
        user.isBlank() -> "사용자 입력 필요."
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
        d.rooms.filter { people > it.capacity }.forEach { add("사용 인원이 ${it.name} 정원 (${it.capacity})명을 초과합니다.") }
        d.rooms.forEach { r ->
            required.filter { pid -> r.programs.none { it.id == pid } }.forEach { pid ->
                add("${r.name}에는 ${withJosa(programName[pid].orEmpty(), "이", "가")} 설치되지 않았습니다.")
            }
        }
    }

    MSDialog(
        title = "사용 정보를 바꿔 주세요",
        subtitle = "‘${u.usageName}’ · ${period(u.startDate, u.endDate)}. 시간과 강의실은 시간표에서 일정을 골라 ‘일정 수정’으로 바꿔요.",
        width = 680.dp,
        footer = {
            problem?.let { HelpText(it, c.danger, Lucide.circleAlert) }
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null })
            MSButton(
                "저장",
                onClick = {
                    if (updated != null) {
                        val withPrograms = updated.copy(usingPrograms = d.programs.filter { it.id in required })
                        appState.write("‘${updated.usageName}’ 사용 정보가 변경됨", onError = onForeignKey("다른 인스턴스에서 이 프로그램을 삭제했으므로 이 프로그램을 사용한다고 사용 등록할 수 없습니다.")) { updateUsageInfo(withPrograms) }?.let { appState.sheet = null }
                    }
                },
                kind = Btn.Primary,
                enabled = updated != null && !unchanged,
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MSSegmented(UsageType.entries.map { it.label }, UsageType.entries.indexOf(type), { type = UsageType.entries[it] })
            MSCheckbox(pending, { pending = !pending }, "확정 전 예약으로 두기")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MSField("사용 이름", Modifier.weight(1f)) { MSInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = name.isBlank()) }
            MSField("사용 인원", Modifier.width(120.dp)) {
                MSInput(headcount, { headcount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), invalid = people <= 0, suffix = "명")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MSField("사용자", Modifier.weight(1f)) { MSInput(user, { user = it }, Modifier.fillMaxWidth(), invalid = user.isBlank()) }
            MSField("사용 부서", Modifier.weight(1f), optional = true) { MSInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
            MSField("연락처", Modifier.weight(1f), optional = true) { MSInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
        }
        MSField("메모", optional = true) { MSInput(memo, { memo = it }, Modifier.fillMaxWidth()) }
        MSField("필요한 프로그램", optional = true) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                required.forEach { pid -> MSChip(programName[pid].orEmpty(), true, {}, onRemove = { required = required - pid }) }
                val rest = d.programs.filter { it.id !in required }
                if (rest.isNotEmpty()) MSSelect("프로그램 더하기", rest.map { it.name }, { required = required + rest[it].id }, Modifier.width(200.dp))
                else if (d.programs.isEmpty()) Txt("등록된 프로그램이 없어요. 설정의 ‘프로그램’에서 추가할 수 있어요.", MSType.caption, c.textSecondary)
            }
        }
        notes.forEach { MSBannerText(Tone.Warning, it) }
    }
}
