package com.example.pclectmng.occupy.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 디자인 시스템 "강의실 사용관리"의 tokens.css 를 옮긴 값.
 * 화면용([ScreenPalette])과 흑백 인쇄용([PrintPalette]) 두 벌이 있고, 인쇄용은 내보내기에서만 쓴다.
 *
 * [boxedTiles] 가 false 면 사용 유형 타일(시간표 블록·태그)을 Apple 캘린더처럼 그린다: 테두리 없이 유형 바탕 + 왼쪽 3dp 세로 막대.
 * 흑백 인쇄는 종이에서 막대보다 상자가 잘 구분돼서 예전처럼 1dp 테두리 상자로 그린다.
 */
data class CrPalette(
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
    /** 고른 블록을 꽉 채우는 진한 색 (흰 글자) */
    val catRegularStrong: Color,
    val catExamBg: Color,
    val catExamFg: Color,
    val catExamLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색 (흰 글자) */
    val catExamStrong: Color,
    val catRentalBg: Color,
    val catRentalFg: Color,
    val catRentalLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색 (흰 글자) */
    val catRentalStrong: Color,
    val catReservedBg: Color,
    val catReservedFg: Color,
    val catReservedLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색 (흰 글자) */
    val catReservedStrong: Color,
    val catBlockBg: Color,
    val catBlockFg: Color,
    val catBlockLine: Color,
    /** 고른 블록을 꽉 채우는 진한 색 (흰 글자) */
    val catBlockStrong: Color,
    val conflictLine: Color,
    val gridLineHour: Color,
    val gridLineHalf: Color,
    val gridClosed: Color,
    val gridNow: Color,
)

val ScreenPalette = CrPalette(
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
    catRegularFg = Color(0xFFFA7D00),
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

/**
 * 글자 스타일. 디자인 시스템은 Pretendard 를 쓰지만 글꼴 파일이 아직 앱에 없어서 시스템 글꼴(맑은 고딕 등)로 그린다.
 * Pretendard 정적 굵기 4개를 리소스에 넣으면 [CrFont] 만 바꾸면 된다.
 */
val CrFont: FontFamily = FontFamily.Default

object CrType {
    private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
        fontFamily = CrFont,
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
