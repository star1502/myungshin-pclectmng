package com.example.pclectmng.occupy.ui.settings

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.ScreenActions
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.*
import com.example.pclectmng.occupy.ui.settings.holidays.HolidaysScreen
import com.example.pclectmng.occupy.ui.settings.programs.ProgramsScreen
import com.example.pclectmng.occupy.ui.settings.rooms.RoomsScreen
import com.example.pclectmng.occupy.ui.settings.semesters.SemestersScreen

/**
 * 설정의 탭(디자인 ‘설정 — 한 곳에 탭으로’). 사이드바의 ‘설정’ 하나로 들어와 이 탭으로 오간다.
 * 탭마다 화면([View])이 따로 있어서 다른 화면에서 바로 그 탭으로 갈 수 있다. 프로그램 정보와 AI 사용 등록은 탭에 넣지 않는다.
 */
val SettingsTabs = listOf(View.Rooms, View.Programs, View.Semesters, View.Holidays)

/** 설정: 보고 있는 탭([AppState.view])의 화면. 탭마다 머리 줄은 [SettingsHeader]로 같다. */
@Composable
fun SettingsScreen(appState: AppState, rooms: List<ClassroomDTO>) = when (appState.view) {
    View.Programs -> ProgramsScreen(appState, rooms)
    View.Semesters -> SemestersScreen(appState)
    View.Holidays -> HolidaysScreen(appState)
    else -> RoomsScreen(appState)
}

/**
 * 설정 탭의 머리 줄(cr-toolbar). 왼쪽부터 ‘설정’ 제목, 탭, 그 탭의 건수([count]),
 * 오른쪽 끝에 그 탭의 찾기·추가([actions])와 사용 등록.
 */
@Composable
fun SettingsHeader(appState: AppState, count: String, actions: @Composable RowScope.() -> Unit = {}) {
    val c = LocalPalette.current
    ScreenHeader(
        "설정",
        controls = {
            Box(Modifier.tourTarget(appState, "settings-tabs")) {
                MSSegmented(SettingsTabs.map { it.title }, SettingsTabs.indexOf(appState.view), { appState.leaveForm { appState.go(SettingsTabs[it]) } }, large = true)
            }
            Txt(count, MSType.table.tnum(), c.textSecondary, maxLines = 1)
        },
        trailing = {
            actions()
            ScreenActions(appState)
        },
    )
}
