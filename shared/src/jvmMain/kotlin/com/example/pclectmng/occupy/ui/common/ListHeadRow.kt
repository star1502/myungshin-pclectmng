package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp

@Composable
fun HeadRow(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = MSSpace.xxxl,
    divider: Boolean = true,
    content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(
        modifier.fillMaxWidth().height(TableHeadHeight)
            .thenIf(divider) { drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) } }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), content = content,
    )
}