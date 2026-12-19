package com.example.pclectmng.occupy.ui.settings

import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.ui.common.interactive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.TableRowHeight
import com.example.pclectmng.occupy.ui.common.TableHeadHeight

// ---------------------------------------------------------------------------
//  공통 틀: 머리 + 목록 | 상세
// ---------------------------------------------------------------------------

@Composable
internal fun SettingsHeader(title: String, sub: String, actions: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.xs, bottom = MSSpace.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Txt(title, MSType.title1)
        Txt(sub, MSType.table, c.textSecondary, Modifier.weight(1f).padding(start = MSSpace.xs))
        actions()
    }
    MSDivider(color = c.line)
}

@Composable
internal fun DetailFooter(dirty: Int, onRevert: () -> Unit, onSave: () -> Unit, saveLabel: String = "저장", canSave: Boolean = dirty > 0, lead: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    MSDivider()
    Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xl, vertical = MSSpace.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        lead()
        Spacer(Modifier.weight(1f))
        if (dirty > 0) {
            HelpText("저장하지 않은 변경 ${dirty}개가 있습니다.", c.warningText, Lucide.circleAlert)
            MSButton("되돌리기", onRevert)
        }
        MSButton(saveLabel, onSave, kind = Btn.Primary, enabled = canSave)
    }
}

@Composable
internal fun Cell(text: String, modifier: Modifier, strong: Boolean = false, align: TextAlign = TextAlign.Start, muted: Boolean = false) {
    Txt(text, (if (strong) MSType.tableStrong else MSType.table).tnum(), if (muted) LocalPalette.current.textSecondary else LocalPalette.current.text, modifier, 1, align = align)
}

/** 목록 한 줄. [onClick]이 null이면 고를 수 없는 줄이라 마우스를 올려도 색이 바뀌지 않는다. */
@Composable
internal fun ListRow(index: Int, selected: Boolean, onClick: (() -> Unit)?, content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(TableRowHeight)
            .interactive(onClick, RectangleShape, if (selected) c.surfaceSelectedMuted else if (index % 2 == 1) c.surfaceRowAlt else c.surface)
            .drawBehind { drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = MSSpace.xxxl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
        content = content,
    )
}

@Composable
internal fun HeadRow(content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(TableHeadHeight).drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = MSSpace.xxxl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
        content = content,
    )
}

internal fun Modifier.leftLine(color: androidx.compose.ui.graphics.Color) = drawBehind { drawLine(color, Offset(0f, 0f), Offset(0f, size.height), 1f) }
