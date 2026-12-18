package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 디자인 시스템 "강의실 사용관리"의 tokens.css를 옮긴 값.
 * 화면용([ScreenPalette])과 흑백 인쇄용([PrintPalette]) 두 벌이 있고, 인쇄용은 내보내기에서만 쓴다.
 *
 * [boxedTiles]가 false면 사용 유형 타일(시간표 블록·태그)을 Apple 캘린더처럼 그린다: 테두리 없이 유형 바탕 + 왼쪽 3dp 세로 막대.
 * 흑백 인쇄는 종이에서 막대보다 상자가 잘 구분돼서 예전처럼 1dp 테두리 상자로 그린다.
 */
data class MSPalette(
    val boxedTiles: Boolean,
    val surface: Color,
    val surfaceWindow: Color,
    val surfaceRowAlt: Color,
    val surfaceHover: Color,
    val surfacePressed: Color,
    val surfaceSelected: Color,
    val surfaceSelectedMuted: Color,
    val scrim: Color,
    val lineSubtle: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val textSecondary: Color,
    val textPlaceholder: Color,
    val textDisabled: Color,
    val textOnAccent: Color,
    val textLink: Color,
    val brand: Color,
    val accent: Color,
    val accentHover: Color,
    val accentPressed: Color,
    val accentOnDark: Color,
    val warning: Color,
    val onWarning: Color,
    val warningStrong: Color,
    val warningText: Color,
    val warningTint: Color,
    val danger: Color,
    val dangerHover: Color,
    val dangerTint: Color,
    val catRegularBg: Color,
    val catRegularFg: Color,
    val catRegularLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색(흰 글자) */
    val catRegularStrong: Color,
    val catExamBg: Color,
    val catExamFg: Color,
    val catExamLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색(흰 글자) */
    val catExamStrong: Color,
    val catRentalBg: Color,
    val catRentalFg: Color,
    val catRentalLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색(흰 글자) */
    val catRentalStrong: Color,
    val catReservedBg: Color,
    val catReservedFg: Color,
    val catReservedLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색(흰 글자) */
    val catReservedStrong: Color,
    val catBlockBg: Color,
    val catBlockFg: Color,
    val catBlockLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색(흰 글자) */
    val catBlockStrong: Color,
    val conflictLine: Color,
    val gridLineHour: Color,
    val gridLineHalf: Color,
    val gridClosed: Color,
    val gridNow: Color,
)

val ScreenPalette = MSPalette(
    boxedTiles = false,
    surface = Color(0xFFFFFFFF),
    surfaceWindow = Color(0xFFEEF0F2),
    surfaceRowAlt = Color(0xFFF3F4F6),
    surfaceHover = Color(0xFFE6E8EB),
    surfacePressed = Color(0xFFDCDFE3),
    surfaceSelected = Color(0xFF0072CE),
    surfaceSelectedMuted = Color(0xFFD3E5F7),
    scrim = Color(0x661D1E20),
    lineSubtle = Color(0xFFE3E5E8),
    line = Color(0xFFD9D9D6),
    lineStrong = Color(0xFF7A7C80),
    text = Color(0xFF1D1E20),
    textSecondary = Color(0xFF636569),
    textPlaceholder = Color(0xFF6E7074),
    textDisabled = Color(0xFF97999B),
    textOnAccent = Color(0xFFFFFFFF),
    textLink = Color(0xFF005FB0),
    brand = Color(0xFF003087),
    accent = Color(0xFF0072CE),
    accentHover = Color(0xFF0063B5),
    accentPressed = Color(0xFF004F98),
    accentOnDark = Color(0xFF8CC4F2),
    warning = Color(0xFFFF7D01),
    onWarning = Color(0xFF1D1E20),
    warningStrong = Color(0xFFD96500),
    warningText = Color(0xFFA64B00),
    warningTint = Color(0xFFFFEBD6),
    danger = Color(0xFFC8261E),
    dangerHover = Color(0xFFA61F18),
    dangerTint = Color(0xFFFBE9E8),
    catRegularBg = Color(0xFFF2F2F2),
    catRegularFg = Color(0xFF994600),
    catRegularLine = Color(0xFFFA7D00),
    catRegularStrong = Color(0xFFB35400),
    catExamBg = Color(0xFFC6EFCE),
    catExamFg = Color(0xFF006100),
    catExamLine = Color(0xFF006100),
    catExamStrong = Color(0xFF006100),
    catRentalBg = Color(0xFFFFEB9C),
    catRentalFg = Color(0xFF9C5700),
    catRentalLine = Color(0xFF9C5700),
    catRentalStrong = Color(0xFF9C5700),
    catReservedBg = Color(0xFFDDEBF7),
    catReservedFg = Color(0xFF1F4E78),
    catReservedLine = Color(0xFF1F4E78),
    catReservedStrong = Color(0xFF1F4E78),
    catBlockBg = Color(0xFFFFC7CE),
    catBlockFg = Color(0xFF9C0006),
    catBlockLine = Color(0xFF9C0006),
    catBlockStrong = Color(0xFF9C0006),
    conflictLine = Color(0xFF1D1E20),
    gridLineHour = Color(0xFFD9D9D6),
    gridLineHalf = Color(0xFFECEEF0),
    gridClosed = Color(0xFFEEF0F2),
    gridNow = Color(0xFFC8261E),
)

val PrintPalette = ScreenPalette.copy(
    boxedTiles = true,
    lineStrong = Color.Black,
    text = Color.Black,
    textSecondary = Color(0xFF333333),
    brand = Color.Black,
    warning = Color.Black,
    onWarning = Color.White,
    warningStrong = Color.Black,
    warningText = Color.Black,
    warningTint = Color.White,
    danger = Color.Black,
    catRegularBg = Color.White,
    catRegularFg = Color.Black,
    catRegularLine = Color.Black,
    catRegularStrong = Color.Black,
    catExamBg = Color(0xFFD9D9D9),
    catExamFg = Color.Black,
    catExamLine = Color.Black,
    catExamStrong = Color.Black,
    catRentalBg = Color(0xFFBFBFBF),
    catRentalFg = Color.Black,
    catRentalLine = Color.Black,
    catRentalStrong = Color.Black,
    catReservedBg = Color(0xFF6E6E6E),
    catReservedFg = Color.White,
    catReservedLine = Color.Black,
    catReservedStrong = Color.Black,
    catBlockBg = Color.Black,
    catBlockFg = Color.White,
    catBlockLine = Color.Black,
    catBlockStrong = Color.Black,
    conflictLine = Color.Black,
    gridLineHour = Color(0xFF9E9E9E),
    gridLineHalf = Color(0xFFD0D0D0),
    gridClosed = Color(0xFFF0F0F0),
    gridNow = Color.Black,
)

val LocalPalette = staticCompositionLocalOf { ScreenPalette }

/** 앱에 넣은 Pretendard Variable 1.3.9. 라이선스(SIL OFL 1.1)는 같은 폴더의 LICENSE-Pretendard.txt. */
const val PretendardResource = "/fonts/PretendardVariable.ttf"

/** 굵기마다 한 번씩 호출된다. 파일이 6.7MB라 바이트를 메모리에 남기지 않고 호출될 때마다 리소스에서 읽는다. */
private fun pretendardBytes(): ByteArray =
    MSType::class.java.getResourceAsStream(PretendardResource)?.use { it.readAllBytes() }
        ?: error("글꼴 리소스 없음: $PretendardResource")

/**
 * 글자 스타일의 글꼴. 디자인 시스템과 같은 Pretendard를 앱에 넣어서 PC마다 글꼴이 달라지지 않는다.
 * 가변 글꼴 한 파일에서 굵기 축(wght, 45~930)을 100~900으로 고정해 굵기 9개로 등록한다.
 * 굵기마다 처음 쓰일 때 불러오므로 쓰지 않는 굵기는 메모리에 올라가지 않는다.
 * 기울임꼴은 Pretendard에 없어서 기울임을 요청하면 보통 글자를 비스듬히 기울여 그린다. 없는 글자(이모지 등)는 시스템 글꼴로 그려진다.
 */
val MSFont: FontFamily = FontFamily(
    (100..900 step 100).map { w ->
        Font(
            identity = "PretendardVariable",
            getData = ::pretendardBytes,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w)),
        )
    },
)

object MSType {
    private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
        fontFamily = MSFont,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = spacing.sp,
    )

    val title1 = style(22, 30, FontWeight.Bold, -0.2)
    val title2 = style(18, 26, FontWeight.Bold, -0.1)
    val title3 = style(15, 22, FontWeight.SemiBold)
    val body = style(14, 22, FontWeight.Normal)
    val bodyStrong = style(14, 22, FontWeight.SemiBold)
    val table = style(13, 20, FontWeight.Normal)
    val tableStrong = style(13, 20, FontWeight.SemiBold)
    val caption = style(12, 16, FontWeight.Medium)

    /** 가장 작은 글자: 주차·요일 머리, 개수 배지, 달력 타일의 시각 */
    val micro = style(11, 14, FontWeight.SemiBold)
    val blockTitle = style(12, 15, FontWeight.SemiBold)
    val blockMeta = style(12, 15, FontWeight.Normal)
    val printTitle = style(18, 24, FontWeight.Bold)
    val printBlock = style(10, 13, FontWeight.SemiBold)
    val printMeta = style(10, 13, FontWeight.Normal)
}

/** 숫자 열에 쓰는 고정폭 숫자. */
fun TextStyle.tnum() = copy(fontFeatureSettings = "tnum")

val SidebarWidth = 216.dp
val PeekWidth = 380.dp
val TopbarHeight = 44.dp
val GridHour = 52.dp

/** 표 머리 줄 높이 */
val TableHeadHeight = 32.dp

/** 표·목록의 한 줄 높이 */
val TableRowHeight = 36.dp

/** 입력란·선택 상자·메뉴 항목 높이([BtnSize.Md]와 같다) */
val ControlHeight = 32.dp

/** 목록 위 검색란 너비 */
val SearchFieldWidth = 220.dp

/**
 * 간격 단위. 여백(padding)과 요소 사이 간격(spacedBy·Spacer)에 쓴다. 크기·위치 값에는 쓰지 않는다.
 * 1·3·5dp 같은 미세 보정과 한 곳에서만 쓰는 값은 그 자리에 숫자로 둔다.
 */
object MSSpace {
    /** 2dp: 글자와 붙은 아이콘, 타일 안쪽처럼 거의 붙는 간격 */
    val xxs = 2.dp

    /** 4dp: 한 덩어리 안의 촘촘한 간격(제목과 설명, 태그 안쪽) */
    val xs = 4.dp

    /** 6dp: 아이콘과 글자, 작은 컨트롤 안쪽 */
    val sm = 6.dp

    /** 8dp: 기본 간격. 나란한 컨트롤 사이, 메뉴·칸 안쪽 */
    val md = 8.dp

    /** 10dp: 작은 버튼의 좌우 안쪽, 한 줄에 놓인 라벨과 입력 사이 */
    val ml = 10.dp

    /** 12dp: 입력란 사이, 카드 안쪽 */
    val lg = 12.dp

    /** 16dp: 구역 안의 묶음 사이, 패널 안쪽 */
    val xl = 16.dp

    /** 20dp: 시트 안의 구역 사이 */
    val xxl = 20.dp

    /** 24dp: 화면·시트의 바깥 여백 */
    val xxxl = 24.dp
}

/** 모서리 곡률. 네 모서리가 같으면 [MSShape]를 쓴다. */
object MSRadius {
    /** 3dp: 16dp짜리 작은 표시 */
    val xs = 3.dp

    /** 4dp: 타일·태그·체크 상자 */
    val sm = 4.dp

    /** 6dp: 버튼·입력란 등 컨트롤 */
    val md = 6.dp

    /** 8dp: 카드·패널·배너 */
    val lg = 8.dp

    /** 12dp: 대화상자·시트 */
    val xl = 12.dp
}

/** [MSRadius]로 만든 모양 */
object MSShape {
    val xs = RoundedCornerShape(MSRadius.xs)
    val sm = RoundedCornerShape(MSRadius.sm)
    val md = RoundedCornerShape(MSRadius.md)
    val lg = RoundedCornerShape(MSRadius.lg)
    val xl = RoundedCornerShape(MSRadius.xl)

    /** 양 끝이 완전히 둥근 알약 */
    val pill = RoundedCornerShape(percent = 50)
}

/** 테두리 두께 */
object MSStroke {
    val thin = 1.dp

    /** 선택·강조 */
    val thick = 2.dp
}
