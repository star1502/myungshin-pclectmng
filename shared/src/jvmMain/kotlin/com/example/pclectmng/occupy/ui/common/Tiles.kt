package com.example.pclectmng.occupy.ui.common

import androidx.compose.ui.graphics.drawscope.clipRect

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalTime

// ---------------------------------------------------------------------------
//  사용 유형 타일: 시간표 블록·월 보기 띠·유형 태그를 같은 규칙으로 그린다.
// ---------------------------------------------------------------------------

/** 사용 유형 타일의 강조 단계 */
enum class TileMark {
    None,

    /** 누른 일정과 같은 신청의 다른 일정: 유형의 진한 색을 조금 섞은 바탕 + 1dp 테두리, 조금 더 진한 글자 */
    Related,

    /** 누른 일정: 유형의 진한 색으로 꽉 채운 바탕 + 2dp 테두리, 흰 글자 */
    Picked,
}

/** [TileMark.Related] 바탕에 섞는 유형 진한 색의 비율. 글자는 [RelatedTextDarken]만큼 어둡게 해서 대비 4.5:1 이상을 지킨다. */
private const val RelatedTint = 0.2f
private const val RelatedTextDarken = 0.2f

/**
 * 사용 유형 타일의 바탕.
 *
 * - 화면: Apple 캘린더처럼 테두리 없이 유형 바탕 + 왼쪽 3dp 세로 막대(유형 글자색).
 *   누른 일정([TileMark.Picked])은 유형의 진한 색으로 꽉 채우고, 같은 신청의 다른 일정([TileMark.Related])은 연하게 칠한다.
 *   강조하지 않은 타일 중 누를 수 있는 타일은 마우스를 올리면 글자색 1dp 안쪽 테두리가 생긴다.
 * - 흑백 인쇄([MSPalette.boxedTiles]): 예전 그대로 1dp 테두리 상자 + 회색 단계 바탕. 세로 막대와 강조는 그리지 않는다.
 *
 * 안쪽 여백은 [tilePaddingStart]를 쓰면 막대와 글자 사이가 맞는다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.kindTile(
    k: KindColors, mark: TileMark = TileMark.None, onClick: (() -> Unit)? = null,
    shape: Shape = MSShape.sm, onDoubleClick: (() -> Unit)? = null,
): Modifier {
    val c = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val click = when {
        onClick != null && onDoubleClick != null ->
            Modifier.pointerHoverIcon(PointerIcon.Hand).combinedClickable(source, null, onClick = onClick, onDoubleClick = onDoubleClick)
        onClick != null -> Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(source, null, onClick = onClick)
        else -> Modifier
    }
    if (c.boxedTiles) return clip(shape).background(k.bg).border(MSStroke.thin, k.line, shape).hoverable(source).then(click)
    val bg = when (mark) {
        TileMark.Picked -> k.strong
        TileMark.Related -> lerp(k.bg, k.strong, RelatedTint)
        TileMark.None -> k.bg
    }
    return clip(shape).background(bg)
        .thenIf(mark != TileMark.None) { border(if (mark == TileMark.Picked) MSStroke.thick else MSStroke.thin, c.brand, shape) }
        .drawBehind {
            // 확정 전 예약: 예약 바탕(파랑)과 원래 유형의 바탕을 45도 빗금으로 번갈아 칠한다. 누른 일정은 꽉 채운 색 그대로 둔다.
            if (k.stripe != null && mark != TileMark.Picked) {
                val band = 6.dp.toPx()
                val step = band * 2 * 1.4142135f
                clipRect {
                    var from = -size.height
                    while (from < size.width) {
                        drawLine(k.stripe, Offset(from, size.height), Offset(from + size.height, 0f), band)
                        from += step
                    }
                }
            }
            drawRect(if (mark == TileMark.None) k.line else k.strong, size = Size(3.dp.toPx(), size.height))
            if (hovered && onClick != null && mark == TileMark.None) {
                val w = 1.dp.toPx()
                drawRoundRect(k.line, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(4.dp.toPx() - w / 2), style = Stroke(w))
            }
        }
        .hoverable(source).then(click)
}

/** 타일 글자색(화면): 누른 일정은 흰 글자, 같은 신청의 다른 일정은 조금 더 진한 유형 글자색, 나머지는 유형 글자색 */
@Composable
fun tileText(k: KindColors, mark: TileMark = TileMark.None): Color {
    val c = LocalPalette.current
    if (c.boxedTiles) return k.fg
    return when (mark) {
        TileMark.Picked -> c.textOnAccent
        TileMark.Related -> lerp(k.fg, Color.Black, RelatedTextDarken)
        TileMark.None -> k.fg
    }
}

data class TileVisual(val kind: Kind, val colors: KindColors, val mark: TileMark, val textColor: Color)

@Composable
fun resolveTileStyle(usageType: UsageType, isPending: Boolean, mark: TileMark = TileMark.None): TileVisual {
    val kind = kindOf(usageType, isPending)
    val palette = LocalPalette.current
    // 확정 전 예약은 원래 유형의 바탕을 빗금으로 섞어, 어떤 유형의 예약인지 보이게 한다.
    val colors = palette.of(kind).let { if (isPending && kind == Kind.Reserved) it.copy(stripe = palette.of(kindOf(usageType, false)).bg) else it }
    return TileVisual(kind, colors, mark, tileText(colors, mark))
}

@Composable
fun resolveTileStyle(o: EffectiveOccupancyDTO, selected: PeekTarget? = null, static: Boolean = false): TileVisual =
    resolveTileStyle(o.usageType, o.isPending, if (static) TileMark.None else selected.markOf(o))

/** 막대 3dp 뒤에 글자를 두는 왼쪽 여백(인쇄 상자는 양쪽이 같다) */
@Composable
fun tilePaddingStart(apple: Dp = 9.dp, boxed: Dp = 6.dp): Dp = if (LocalPalette.current.boxedTiles) boxed else apple

/**
 * 사용 유형 태그(cr-tag): 타일과 같은 모양. [off]면 흐리게 + 취소선(범례 필터에서 숨긴 유형).
 * 범례([legend])는 예전처럼 모든 유형을 같은 굵기로 쓴다(흑백 인쇄물이 예전과 같게).
 */
@Composable
fun MSTag(kind: Kind, text: String = kind.tag, off: Boolean = false, legend: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val k = p.of(kind)
    Box(
        Modifier.height(20.dp).kindTile(if (off) k.copy(bg = p.surface, fg = p.textDisabled, line = p.line) else k, onClick = onClick)
            .padding(start = tilePaddingStart(), end = MSSpace.sm),
        contentAlignment = Alignment.Center,
    ) {
        Txt(
            text, MSType.caption.copy(fontWeight = if (kind == Kind.Regular && !legend) FontWeight.Bold else FontWeight.SemiBold),
            if (off) p.textDisabled else k.fg, maxLines = 1, decoration = if (off) TextDecoration.LineThrough else null,
        )
    }
}

// ---------------------------------------------------------------------------
//  현재 시각: 빨간 선과 알약(24시간제 HH:MM). 1분마다 갱신, 인쇄·내보내기에는 넣지 않는다.
// ---------------------------------------------------------------------------

/** 지금 시각(분 단위). 다음 정각 분에 맞춘 뒤 1분마다 바뀐다. */
@Composable
fun rememberNow(): LocalTime {
    var now by remember { mutableStateOf(nowTime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            now = nowTime()
        }
    }
    return now
}

/** 현재 시각 알약(cr-now-pill): 빨간 바탕, 흰 굵은 글자 14:20 */
@Composable
fun NowPill(time: LocalTime, modifier: Modifier = Modifier) {
    val c = LocalPalette.current
    Box(modifier.height(18.dp).clip(MSShape.pill).background(c.gridNow).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Txt(time.hm(), MSType.caption.copy(fontWeight = FontWeight.Bold).tnum(), c.textOnAccent, maxLines = 1)
    }
}
