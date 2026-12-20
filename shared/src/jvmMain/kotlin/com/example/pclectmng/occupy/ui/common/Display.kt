package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
//  표시
// ---------------------------------------------------------------------------

enum class Badge { Warning, Neutral, Muted, Danger, Info }

@Composable
fun MSBadge(text: String, style: Badge, icon: ImageVector? = null, count: Boolean = false) {
    val c = LocalPalette.current
    val (bg, fg, line) = when (style) {
        Badge.Warning -> Triple(c.warning, c.onWarning, Color.Transparent)
        Badge.Neutral -> Triple(c.surface, c.textSecondary, c.lineStrong)
        Badge.Muted -> Triple(c.surfaceWindow, c.textSecondary, c.line)
        Badge.Danger -> Triple(c.surface, c.danger, c.danger)
        Badge.Info -> Triple(c.surfaceSelectedMuted, c.textLink, c.accent)
    }
    val shape = if (count) MSShape.pill else MSShape.sm
    Row(
        Modifier.height(if (count) 18.dp else 20.dp).widthIn(min = if (count) 18.dp else 0.dp)
            .clip(shape).background(bg).border(MSStroke.thin, line, shape)
            .padding(horizontal = if (count) 5.dp else MSSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xs, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Ic(icon, fg, size = 12.dp)
        Txt(
            text,
            MSType.caption.copy(
                fontSize = if (count) 11.sp else 12.sp,
                lineHeight = if (count) 14.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
            ).tnum(),
            fg,
            maxLines = 1,
        )
    }
}

enum class Tone { Info, Warning, Danger }

@Composable
fun MSBanner(tone: Tone, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    val (bg, line, icon) = when (tone) {
        Tone.Info -> Triple(c.surfaceSelectedMuted, c.accent, c.textLink)
        Tone.Warning -> Triple(c.warningTint, c.warningStrong, c.warningStrong)
        Tone.Danger -> Triple(c.dangerTint, c.danger, c.danger)
    }
    Row(
        modifier.fillMaxWidth().clip(MSShape.lg).background(bg)
            .border(MSStroke.thin, line, MSShape.lg).padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic(if (tone == Tone.Info) Lucide.info else Lucide.triangleAlert, icon, size = 16.dp)
        content()
    }
}

@Composable
fun MSBannerText(tone: Tone, text: String, modifier: Modifier = Modifier) {
    MSBanner(tone, modifier) { Txt(text, MSType.table, modifier = Modifier.weight(1f)) }
}

/** 설명 목록 한 줄(cr-dl) */
@Composable
fun DlRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    DlRow(label) { Txt(value, MSType.table.tnum(), valueColor) }
}

@Composable
fun DlRow(label: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.Top) {
        Txt(label, MSType.table.copy(lineHeight = 20.sp), LocalPalette.current.textSecondary, Modifier.width(84.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun MSPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPalette.current
    Column(
        modifier.clip(MSShape.lg).background(c.surface).border(MSStroke.thin, c.line, MSShape.lg),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Txt(text, MSType.title3)
        if (trailing != null) Txt(trailing, MSType.table, LocalPalette.current.textSecondary)
    }
}

@Composable
fun MSEmpty(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Lucide.calendarRange,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalPalette.current
    Column(
        modifier.padding(horizontal = MSSpace.xxxl, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        if (icon != null) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(c.surfaceWindow).border(MSStroke.thin, c.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Ic(icon, c.textSecondary, size = 20.dp) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt(title, MSType.title3, align = TextAlign.Center)
            Txt(description, MSType.table, c.textSecondary, Modifier.widthIn(max = 360.dp), align = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Box(Modifier.padding(top = MSSpace.xs)) {
                MSButton(actionLabel, onAction, kind = Btn.Primary, icon = Lucide.plus)
            }
        }
    }
}

@Composable
fun Head(text: String, modifier: Modifier, align: TextAlign = TextAlign.Start) {
    Txt(text, MSType.caption.copy(fontWeight = FontWeight.SemiBold), LocalPalette.current.textSecondary, modifier, 1, align = align)
}

@Composable
fun ConflictCard(title: String, suppressed: Boolean = false, content: @Composable () -> Unit) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Column(Modifier.fillMaxWidth().background(c.surface, shape).border(MSStroke.thin, if (suppressed) c.line else c.warningStrong, shape)) {
        Row(
            Modifier.fillMaxWidth().background(if (suppressed) c.surfaceWindow else c.warningTint, RoundedCornerShape(topStart = MSRadius.lg, topEnd = MSRadius.lg))
                .padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ic(Lucide.triangleAlert, if (suppressed) c.textSecondary else c.warningStrong)
            Txt(title, MSType.bodyStrong, modifier = Modifier.weight(1f))
        }
        Column(Modifier.padding(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) { content() }
    }
}
