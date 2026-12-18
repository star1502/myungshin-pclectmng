package com.example.pclectmng.occupy.ui.edit
import androidx.compose.runtime.Composable
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.booking.BookingSheet
import com.example.pclectmng.occupy.ui.common.dialogData

@Composable
fun UsageInfoDialog(appState: AppState, usageId: RoomUsageId, rooms: List<ClassroomDTO>) {
    val editing = appState.dialogData("사용 신청 수정", usageId) { selectedUsages(listOf(usageId)).single() } ?: return
    BookingSheet(appState, rooms, editing)
}
