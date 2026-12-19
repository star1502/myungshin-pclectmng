package com.example.pclectmng.occupy.ui.export

import com.example.pclectmng.occupy.ui.common.dialogData
import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.ui.common.mondayOfWeek

import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.format.hm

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
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.format.parseDate
import kotlinx.datetime.daysUntil
import java.nio.file.StandardCopyOption
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSModal
import com.example.pclectmng.occupy.ui.common.MSPalette
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.PrintPalette
import com.example.pclectmng.occupy.ui.common.ScreenPalette
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.nowTime
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.ui.week.Legend
import com.example.pclectmng.occupy.ui.week.LegendKinds
import com.example.pclectmng.occupy.ui.week.WeekGrid
import com.example.pclectmng.occupy.ui.week.hourRange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.skia.EncodedImageFormat
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.nio.file.Files
import java.nio.file.Path
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace

// A4 가로(96dpi 기준 1123 × 794)
private const val PageW = 1123
private const val PageH = 794

/** 시작일부터 7일 단위로 나누되 선택한 기간 밖의 날짜는 인쇄하지 않는다. */
internal fun printPeriods(start: LocalDate, end: LocalDate): List<ClosedRange<LocalDate>> {
    require(start <= end)
    return (0..start.daysUntil(end) step 7).map { offset ->
        val first = start.plus(offset, DateTimeUnit.DAY)
        first..minOf(end, first.plus(6, DateTimeUnit.DAY))
    }
}

private data class PrintPage(val room: ClassroomDTO, val range: ClosedRange<LocalDate>)

internal fun filterExportBookings(bookings: List<EffectiveOccupancyDTO>, excludePending: Boolean): List<EffectiveOccupancyDTO> =
    if (excludePending) bookings.filterNot { it.isPending } else bookings

@Composable
fun ExportSheet(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    var chosen by remember { mutableStateOf(setOfNotNull(appState.roomId)) }
    val monday = appState.day.mondayOfWeek()
    var from by remember { mutableStateOf(monday.input()) }
    var to by remember { mutableStateOf(monday.plus(6, DateTimeUnit.DAY).input()) }
    var portrait by remember { mutableStateOf(false) }
    val layout = if (portrait) "A4 세로" else "A4 가로"
    var mono by remember { mutableStateOf(true) }
    var excludePending by remember { mutableStateOf(false) }
    val start = parseDate(from)
    val end = parseDate(to)
    val valid = start != null && end != null && start <= end
    val (ignored, holidays) = appState.dialogData("시간표 내보내기") {
        overlapIgnores().map { it.occupancyId1 to it.occupancyId2 }.toSet() to holidays().associate { it.date to it.name }
    } ?: return
    val rawBookings = appState.dialogData("시간표 내보내기", start, end) {
        if (valid) effectiveOccupanciesBetween(start, end) else emptyList()
    } ?: return
    val bookings = remember(rawBookings, excludePending) {
        filterExportBookings(rawBookings, excludePending).groupBy { it.classroomId }
    }
    val selected = rooms.filter { it.id in chosen }
    val empty = selected.filter { bookings[it.id].isNullOrEmpty() }
    val pages = remember(start, end, chosen, rooms) {
        if (valid) {
            val periods = printPeriods(start, end)
            selected.flatMap { room -> periods.map { PrintPage(room, it) } }
        } else emptyList()
    }
    var page by remember(start, end, chosen) { mutableStateOf(0) }

    @Composable
    fun sheet(item: PrintPage) {
        val list = bookings[item.room.id].orEmpty().filter { it.date in item.range }
        PrintSheet(item.room, item.range.start, list, ignored, "", "", if (mono) PrintPalette else ScreenPalette,
            last = item.range.endInclusive, portrait = portrait, holidays = holidays, excludePending = excludePending)
    }

    MSModal(1040.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically) {
            Txt("내보내기", MSType.title2, modifier = Modifier.weight(1f))
            Txt("Esc 닫기", MSType.caption, c.textSecondary)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {

                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("강의실", "${chosen.size}곳 선택됨")
                        Spacer(Modifier.weight(1f))
                        MSButton("모두 선택", { chosen = rooms.map { it.id }.toSet() }, kind = Btn.Plain, size = BtnSize.Sm)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                        rooms.forEach { r -> MSChip(r.name, r.id in chosen, { chosen = if (r.id in chosen) chosen - r.id else chosen + r.id }) }
                    }
                    if (valid && empty.isNotEmpty()) {
                        MSBannerText(Tone.Info, "선택한 기간에는 ${empty.joinToString(", ") { it.name }} 강의실 사용이 없으므로 빈 표가 출력됨")
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    SectionTitle("기간")
                    FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        DateField(from, { from = it })
                        Txt("–", MSType.table)
                        DateField(to, { to = it })
                        MSButton("선택 주", {
                            from = monday.input()
                            to = monday.plus(6, DateTimeUnit.DAY).input()
                        }, size = BtnSize.Sm)
                    }
                    if (!valid) Txt("시작일과 종료일을 확인하세요.", MSType.table, c.danger)
                    else Txt("시작일부터 7일씩 나누어 강의실별로 출력합니다.", MSType.caption, c.textSecondary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    SectionTitle("용지 방향")
                    MSSegmented(listOf("A4 가로", "A4 세로"), if (portrait) 1 else 0, { portrait = it == 1 })
                    MSCheckbox(mono, { mono = !mono }, "흑백 프린터용 색으로 변경")
                    MSCheckbox(excludePending, { excludePending = !excludePending }, "확정 전 예약 제외")
                }
            }
            // 우측 시간표 이미지로 내보내기 미리보기 영역
            Column(
                Modifier.width(460.dp).fillMaxHeight().verticalScroll(rememberScrollState()).background(c.surfaceWindow)
                    .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) }.padding(MSSpace.xxl),
                verticalArrangement = Arrangement.spacedBy(MSSpace.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth()) {
                    Txt("미리보기 · ${if (pages.isEmpty()) 0 else page + 1} / ${pages.size}", MSType.caption, c.textSecondary, Modifier.weight(1f))
                    Txt(layout, MSType.caption, c.textSecondary)
                }
                // 저장할 그림과 같은 방법으로 그려서 보여 준다.
                val room = pages.getOrNull(page)
                val preview = remember(room, mono, portrait, excludePending, bookings, ignored) { room?.let { r -> renderSheet(1f, portrait) { sheet(r) }.use { it.toComposeImageBitmap() } } }
                Box(Modifier.size(if (portrait) 294.dp else 420.dp, if (portrait) 416.dp else 297.dp).background(Color.White).border(MSStroke.thin, c.line)) {
                    if (preview != null) Image(preview, "주간표 미리보기", Modifier.fillMaxSize())
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    MSButton(null, { page = maxOf(0, page - 1) }, size = BtnSize.Sm, icon = Lucide.chevronLeft, enabled = page > 0, tooltip = "이전 장")
                    Txt("${if (pages.isEmpty()) 0 else page + 1} / ${pages.size}", MSType.table.tnum())
                    MSButton(null, { page = minOf(pages.size - 1, page + 1) }, size = BtnSize.Sm, icon = Lucide.chevronRight, enabled = page < pages.size - 1, tooltip = "다음 장")
                }
                Txt("블록에 다 들어가지 않는 긴 이름은 2줄에서 잘려요.", MSType.caption, c.textSecondary)
            }
        }
        MSDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt(appState.busy ?: "${pages.size}장 · $layout", MSType.table, c.textSecondary)
            Spacer(Modifier.weight(1f))
            // 그림을 그리고 파일을 쓰는 동안에는 창을 닫거나 다시 저장할 수 없다.
            val idle = appState.busy == null
            MSButton("닫기", { appState.sheet = null }, enabled = idle)
            MSButton("PDF 저장…", {
                val target = chooseExport("시간표_$start", "pdf") ?: return@MSButton
                appState.runLong("PDF ${pages.size}장 저장 중…", {
                    saveFile(target) { path ->
                        savePdf(path, pages.size, portrait) { i -> renderPng(portrait) { sheet(pages[i]) } }
                    }
                }) { result ->
                    result.onSuccess {
                        appState.toast = "PDF ${pages.size}장 저장 완료"
                        appState.sheet = null
                    }.onFailure { appState.error = "PDF 저장 실패 (${it.message})" }
                }
            }, enabled = pages.isNotEmpty() && idle)
            MSButton("PNG 저장…", {
                val target = chooseExport("시간표_$start", "png") ?: return@MSButton
                appState.runLong("시간표 ${pages.size}장 저장 중…", {
                    val paths = pages.mapIndexed { i, item ->
                        if (i == 0) target else target.resolveSibling(
                            target.fileName.toString().dropLast(4) + "_${i + 1}_${item.range.start}.png")
                    }
                    require(paths.drop(1).none { Files.exists(it) }) { "같은 이름의 PNG가 있습니다. 다른 파일 이름을 선택하세요." }
                    saveFiles(paths) { i, path -> Files.write(path, renderPng(portrait) { sheet(pages[i]) }) }
                }) { result ->
                    result.onSuccess {
                        appState.toast = "시간표 ${pages.size}장 저장 완료"
                        appState.sheet = null
                    }.onFailure { appState.error = "시간표 저장 실패 (${it.message})" }
                }
            }, kind = Btn.Primary, enabled = pages.isNotEmpty() && idle)
        }
    }
}

/** 인쇄용 시간표 한 장(A4, 여백 10mm). [palette]가 PrintPalette면 흑백. */
@Composable
fun PrintSheet(room: ClassroomDTO, monday: LocalDate, list: List<EffectiveOccupancyDTO>, ignored: Set<Pair<RoomOccupancyId, RoomOccupancyId>>, term: String, footnote: String, palette: MSPalette, last: LocalDate = monday.plus(6, DateTimeUnit.DAY), portrait: Boolean = false, holidays: Map<LocalDate, String> = LocalHolidays.current, excludePending: Boolean = false) {
    CompositionLocalProvider(LocalPalette provides palette, LocalHolidays provides holidays) {
        val c = palette
        val visible = filterExportBookings(list, excludePending)
        val days = (0..monday.daysUntil(last)).map { monday.plus(it, DateTimeUnit.DAY) }
        val hours = hourRange(visible)
        val hourHeight = ((if (portrait) 880f else 560f) / (hours.last - hours.first)).dp
        Column(Modifier.size(if (portrait) PageH.dp else PageW.dp, if (portrait) PageW.dp else PageH.dp).background(Color.White).padding(38.dp), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Txt("${room.name} · 사용현황", MSType.printTitle, c.text)
                    Txt("${if (term.isEmpty()) "" else "$term · "}정원 ${room.capacity}석 · ${room.campus.label}", MSType.printMeta, c.textSecondary)
                }
                Txt("${monday.input()} – ${last.input()}", MSType.printTitle.tnum(), c.text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                Legend(kinds = if (excludePending) LegendKinds - Kind.Reserved else LegendKinds, print = true)
                Txt("[중복] 겹친 사용 · [무시] 사유를 남긴 중복", MSType.printMeta, c.textSecondary)
            }
            Box(Modifier.fillMaxWidth().height(hourHeight * (hours.last - hours.first) + 64.dp).border(MSStroke.thin, c.lineStrong)) {
                WeekGrid(days, visible, ignored, selected = null, onSelect = null, hourHeight = hourHeight, print = true)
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
fun renderSheet(scale: Float, portrait: Boolean = false, content: @Composable () -> Unit): org.jetbrains.skia.Image {
    val scene = ImageComposeScene(((if (portrait) PageH else PageW) * scale).toInt(), ((if (portrait) PageW else PageH) * scale).toInt(), Density(scale), content = content)
    try {
        return scene.render()
    } finally {
        scene.close()
    }
}

/** 한 장을 PNG로(2배 해상도 ≈ 192dpi). */
fun renderPng(portrait: Boolean = false, content: @Composable () -> Unit): ByteArray =
    renderSheet(2f, portrait, content).use { image ->
        image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: error("PNG 변환 실패")
    }

internal fun chooseExport(name: String, extension: String): Path? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "내보내기", java.awt.FileDialog.SAVE)
    try {
        dialog.file = "$name.$extension"
        dialog.isVisible = true
        val file = dialog.file ?: return null
        return Path.of(dialog.directory, if (file.endsWith(".$extension", true)) file else "$file.$extension")
    } finally {
        dialog.dispose()
    }
}

internal fun saveFile(target: Path, replace: Boolean = true, write: (Path) -> Unit) {
    val temp = Files.createTempFile(target.toAbsolutePath().parent, ".pclect-", ".tmp")
    try {
        write(temp)
        if (replace) Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        else Files.move(temp, target)
    } finally {
        Files.deleteIfExists(temp)
    }
}

/**
 * 여러 파일을 한꺼번에 저장한다. 모두 임시 파일로 쓴 뒤에 제자리로 옮기므로, 쓰는 도중 실패하면(디스크가 가득 참 등)
 * 아무 파일도 생기거나 바뀌지 않는다. 첫 파일만 기존 파일을 바꿀 수 있고(저장 창에서 덮어쓰기를 확인한 파일) 나머지는 새 파일이어야 한다.
 * 옮기다 실패하면 이번에 만든 파일을 지운다. 기존 파일은 맨 마지막에 바꾸므로 그 전에 실패하면 그대로 남는다.
 */
internal fun saveFiles(targets: List<Path>, write: (Int, Path) -> Unit) {
    require(targets.isNotEmpty())
    val temps = mutableListOf<Path>()
    val placed = mutableListOf<Path>()
    try {
        targets.forEachIndexed { i, target ->
            val temp = Files.createTempFile(target.toAbsolutePath().parent, ".pclect-", ".tmp").also(temps::add)
            write(i, temp)
        }
        for (i in 1 until targets.size) {
            Files.move(temps[i], targets[i])
            placed.add(targets[i])
        }
        Files.move(temps[0], targets[0], StandardCopyOption.REPLACE_EXISTING)
    } catch (e: Exception) {
        placed.forEach { runCatching { Files.deleteIfExists(it) } }
        throw e
    } finally {
        temps.forEach { runCatching { Files.deleteIfExists(it) } }
    }
}

/** 미리보기와 같은 글꼴과 배치를 유지하도록 한 장씩 렌더링한다. */
internal fun savePdf(path: Path, count: Int, portrait: Boolean, render: (Int) -> ByteArray) {
    require(count > 0)
    PDDocument().use { document ->
        val a4 = PDRectangle.A4
        val size = if (portrait) a4 else PDRectangle(a4.height, a4.width)
        repeat(count) { i ->
            val page = PDPage(size)
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(document, render(i), "page-$i")
            PDPageContentStream(document, page).use { it.drawImage(image, 0f, 0f, size.width, size.height) }
        }
        document.save(path.toFile())
    }
}
