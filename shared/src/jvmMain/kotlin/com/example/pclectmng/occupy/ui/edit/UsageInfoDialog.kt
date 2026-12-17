package com.example.pclectmng.occupy.ui.edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.booking.BookingSheet

@Composable
fun UsageInfoDialog(appState: AppState, usageId: RoomUsageId, rooms: List<ClassroomDTO>) {
    val editing = remember(usageId) { appState.db.findUsage(usageId) } ?: return
    BookingSheet(appState, rooms, editing)
}
