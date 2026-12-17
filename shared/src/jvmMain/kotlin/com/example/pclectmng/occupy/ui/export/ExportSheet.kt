package com.example.pclectmng.occupy.ui.export

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSModal
import com.example.pclectmng.occupy.ui.common.MSPalette
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.PrintPalette
import com.example.pclectmng.occupy.ui.common.ScreenPalette
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.hm
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.mondayOfWeek
import com.example.pclectmng.occupy.ui.common.nowTime
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.phone
import com.example.pclectmng.occupy.ui.common.termLabel
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.week.Legend
import com.example.pclectmng.occupy.ui.week.WeekGrid
import com.example.pclectmng.occupy.ui.week.hourRange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path

// A4 가로 (96dpi 기준 1123 × 794)
private const val PageW = 1123
private const val PageH = 794

/** 내보내기 — 강의실별 주간표를 A4 가로 PNG 로. 강의실 하나에 한 장. */
@Composable
fun ExportSheet(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    var chosen by remember { mutableStateOf(setOfNotNull(appState.roomId)) }
    var monday by remember { mutableStateOf(appState.day.mondayOfWeek()) }
    var mono by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf(0) }
    val semesters = remember { appState.db.semesters() }
    val ignored = remember(appState.revision) { appState.db.overlapIgnores().map { it.occupancyId1 to it.occupancyId2 }.toSet() }
    val week = remember(appState.revision, monday) { appState.db.effectiveOccupanciesBetween(monday, monday.plus(6, DateTimeUnit.DAY)) }
    val contacts = remember(week) { week.map { it.usageId }.distinct().mapNotNull { appState.db.findUsage(it) }.associateBy { it.id } }
    val pages = rooms.filter { it.id in chosen }
    val empty = pages.filter { r -> week.none { it.classroomId == r.id } }

    if (page >= pages.size) page = maxOf(0, pages.size - 1)

    @Composable
    fun sheet(room: ClassroomDTO) {
        val list = week.filter { it.classroomId == room.id }
        val contactNote = if (false) list.map { it.usageId }.distinct().mapNotNull { contacts[it] }
            .filter { it.userContact != null }.joinToString("   ") { "${it.usageName}: ${it.userName} ${phone(it.userContact)}" } else ""
        PrintSheet(room, monday, list, ignored, "", contactNote, if (mono) PrintPalette else ScreenPalette)
    }

    MSModal(1040.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("내보내기", MSType.title2, modifier = Modifier.weight(1f))
            Txt("Esc 닫기", MSType.caption, c.textSecondary)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("강의실", "${chosen.size}곳 선택됨")
                        Spacer(Modifier.weight(1f))
                        MSButton("모두 선택", { chosen = rooms.map { it.id }.toSet() }, kind = Btn.Plain, size = BtnSize.Sm)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rooms.forEach { r -> MSChip(r.name, r.id in chosen, { chosen = if (r.id in chosen) chosen - r.id else chosen + r.id }) }
                    }
                    if (empty.isNotEmpty()) {
                        MSBannerText(Tone.Info, "이 주에는 ${empty.joinToString(", ") { it.name }} 강의실 사용이 없으므로 빈 표가 출력됨")
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("기간")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MSButton(null, { monday = monday.minus(7, DateTimeUnit.DAY) }, size = BtnSize.Sm, icon = Lucide.chevronLeft, tooltip = "이전 주")
                        Txt(period(monday, monday.plus(5, DateTimeUnit.DAY)), MSType.body.tnum())
                        MSButton(null, { monday = monday.plus(7, DateTimeUnit.DAY) }, size = BtnSize.Sm, icon = Lucide.chevronRight, tooltip = "다음 주")
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("형식", "PNG 그림 · A4 가로")
                    MSCheckbox(mono, { mono = !mono }, "흑백 프린터용 색으로 변경")
                }
            }
            // 우측 시간표 이미지로 내보내기 미리보기 영역
            Column(
                Modifier.width(460.dp).fillMaxHeight().background(c.surfaceWindow)
                    .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) }.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth()) {
                    Txt("미리보기 · ${if (pages.isEmpty()) 0 else page + 1} / ${pages.size}", MSType.caption, c.textSecondary, Modifier.weight(1f))
                    Txt("A4 가로", MSType.caption, c.textSecondary)
                }
                // 저장할 그림과 같은 방법으로 그려서 보여 준다
                val room = pages.getOrNull(page)
                val preview = remember(room, monday, mono, false, week, ignored) { room?.let { r -> renderSheet(1f) { sheet(r) }.toComposeImageBitmap() } }
                Box(Modifier.size(420.dp, (420f * PageH / PageW).dp).background(Color.White).border(1.dp, c.line)) {
                    if (preview != null) Image(preview, "주간표 미리보기", Modifier.fillMaxSize())
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MSButton(null, { page = maxOf(0, page - 1) }, size = BtnSize.Sm, icon = Lucide.chevronLeft, enabled = page > 0, tooltip = "이전 장")
                    Txt("${if (pages.isEmpty()) 0 else page + 1} / ${pages.size}", MSType.table.tnum())
                    MSButton(null, { page = minOf(pages.size - 1, page + 1) }, size = BtnSize.Sm, icon = Lucide.chevronRight, enabled = page < pages.size - 1, tooltip = "다음 장")
                }
                Txt("블록에 다 들어가지 않는 긴 이름은 2줄에서 잘려요.", MSType.caption, c.textSecondary)
            }
        }
        MSDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("${pages.size}장 · A4 가로 · PNG", MSType.table, c.textSecondary)
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null })
            MSButton("PNG 저장…", {
                val target = chooseExport(monday, pages.singleOrNull()) ?: return@MSButton
                runCatching {
                    pages.forEach { room ->
                        val path = if (pages.size == 1) target else target.resolveSibling(target.fileName.toString().removeSuffix(".png") + "_${room.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")}.png")
                        Files.write(path, renderPng { sheet(room) })
                    }
                }.onSuccess {
                    appState.toast = "주간 사용시간표 ${pages.size}장이 저장됨"
                    appState.sheet = null
                }.onFailure { appState.error = "주간표 저장 안 됨. 저장할 폴더 다시 선택 필요. (${it.message})" }
            }, kind = Btn.Primary, enabled = pages.isNotEmpty())
        }
    }
}

/** 인쇄용 주간표 한 장 (A4 가로, 여백 10mm). [palette] 가 PrintPalette 면 흑백. */
@Composable
fun PrintSheet(room: ClassroomDTO, monday: LocalDate, list: List<EffectiveOccupancyDTO>, ignored: Set<Pair<RoomOccupancyId, RoomOccupancyId>>, term: String, footnote: String, palette: MSPalette) {
    CompositionLocalProvider(LocalPalette provides palette) {
        val c = palette
        val days = (0..5).map { monday.plus(it, DateTimeUnit.DAY) }
        val hours = hourRange(list)
        val hourHeight = (560f / (hours.last - hours.first)).dp
        Column(Modifier.size(PageW.dp, PageH.dp).background(Color.White).padding(38.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Txt("${room.name} · 주간 사용현황", MSType.printTitle, c.text)
                    Txt("$term · 정원 ${room.capacity}석 · ${room.campus.label}", MSType.printMeta, c.textSecondary)
                }
                Txt("${monday.year}년 ${period(monday, days.last())}", MSType.printTitle.tnum(), c.text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(print = true)
                Txt("[중복] 겹친 사용 · [무시] 사유를 남긴 중복", MSType.printMeta, c.textSecondary)
            }
            Box(Modifier.fillMaxWidth().height(hourHeight * (hours.last - hours.first) + 64.dp).border(1.dp, c.lineStrong)) {
                WeekGrid(days, list, ignored, selected = null, onSelect = null, hourHeight = hourHeight, print = true)
            }
            Spacer(Modifier.weight(1f))
            Row {
                Txt(footnote, MSType.printMeta, c.text, Modifier.weight(1f), maxLines = 2)
                Txt("출력 ${today().input()} ${nowTime().hm()}", MSType.printMeta.tnum(), c.textSecondary)
            }
        }
    }
}

/** 한 장을 [scale] 배 해상도로 그린다. */
@OptIn(ExperimentalComposeUiApi::class)
fun renderSheet(scale: Float, content: @Composable () -> Unit): org.jetbrains.skia.Image {
    val scene = ImageComposeScene((PageW * scale).toInt(), (PageH * scale).toInt(), Density(scale), content = content)
    try {
        return scene.render()
    } finally {
        scene.close()
    }
}

/** 한 장을 PNG 로 (2배 해상도 ≈ 192dpi). */
fun renderPng(content: @Composable () -> Unit): ByteArray =
    renderSheet(2f, content).encodeToData(EncodedImageFormat.PNG)?.bytes ?: error("PNG 로 바꾸지 못했어요")

private fun chooseExport(monday: LocalDate, single: ClassroomDTO?): Path? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "주간표 저장", java.awt.FileDialog.SAVE)
    dialog.file = "주간표_${monday.input().replace(". ", "").removeSuffix(".")}${single?.let { "_${it.name}" } ?: ""}.png"
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return Path.of(dialog.directory, if (name.endsWith(".png")) name else "$name.png")
}
