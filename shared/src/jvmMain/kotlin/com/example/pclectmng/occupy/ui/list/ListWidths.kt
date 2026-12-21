package com.example.pclectmng.occupy.ui.list

import androidx.compose.ui.unit.dp

// 수업·사용 목록(ListScreen)의 폭. 머리 행과 각 행(ListScreenRowItem)이 같은 값을 써야 칸이 맞는다.

// ---- 위쪽 막대 ----

/** 화면 제목 */
internal val LSTitleWidth = 160.dp

/** 학기 선택 */
internal val LSSemesterSelectWidth = 220.dp

/** ‘목록에서 찾기’ 입력칸 */
internal val LSSearchWidth = 260.dp

// ---- 표의 칸: 고정 폭(dp) ----

internal val LSCheckboxWidth = 40.dp
internal val LSTypeWidth = 96.dp
internal val LSPeriodWidth = 150.dp

/** 주말·공휴일 사용 포함. 머리 칸의 ‘주말·공휴일’ 글자가 잘리지 않는 폭 */
internal val LSRestDayWidth = 80.dp

internal val LSHeadcountWidth = 40.dp
internal val LSStatusWidth = 96.dp

// ---- 표의 칸: 남은 폭을 나누는 비율(Modifier.weight) ----

internal const val LSUsageNameWidth = 2.2f
internal const val LSUserWidth = 1.4f
internal const val LSRoomWidth = 1.2f
internal const val LSScheduleWidth = 1.6f
