package com.example.pclectmng.occupy.ui.settings.rooms

import androidx.compose.ui.unit.dp

// 설정 → 강의실(RoomsScreen)의 폭. 머리 행과 각 행이 같은 값을 써야 칸이 맞는다.

// ---- 강의실 목록 ----

internal val RSCampusWidth = 64.dp
internal val RSCapacityWidth = 72.dp

/** 설치된 프로그램 수 */
internal val RSProgramCountWidth = 64.dp

/** 미완료 사용 수 */
internal val RSUpcomingWidth = 88.dp

// ---- 오른쪽 상세 ----

internal val RSDetailWidth = 600.dp

/** 새 강의실 창. 안쪽 칸이 상세와 같은 폭이 된다. */
internal val RSAddDialogWidth = 600.dp

/** ‘정원’ 입력칸 */
internal val RSCapacityFieldWidth = 100.dp

/** ‘고장 PC’ 입력칸 */
internal val RSBrokenFieldWidth = 100.dp

// ---- 상세의 프로그램 추가 줄 ----

internal val RSProgramSelectWidth = 164.dp
internal val RSInstallDateFieldWidth = 148.dp

/** ‘설치한 사람’ 입력칸 */
internal val RSInstallerFieldWidth = 100.dp

// ---- 상세의 설치된 프로그램 표 ----

internal val RSInstallTypeWidth = 84.dp
internal val RSInstalledOnWidth = 96.dp
internal val RSInstallerWidth = 84.dp

/** 행의 ‘목록에서 빼기’ 단추 자리. 머리 행은 같은 폭의 빈칸을 둔다. */
internal val RSInstallRemoveWidth = 28.dp
