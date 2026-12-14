package com.example.pclectmng.occupy.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.example.pclectmng.occupy.db.SaveResult
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.ui.common.nowTime
import com.example.pclectmng.occupy.ui.common.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import java.nio.file.Files
import java.nio.file.Path
import java.util.prefs.Preferences

enum class View(val title: String) {
    Overview("전체 현황"),
    List("사용 목록"),
    Conflicts("중복"),
    Week("강의실 시간표"),
    Rooms("강의실"),
    Programs("프로그램"),
    Semesters("학기"),
    About("프로그램 정보"),
}

/** 사이드 피크로 여는 대상: 사용 1건. 시간표에서 골랐다면 그 일정과 날짜도 함께. */
data class PeekTarget(val usageId: RoomUsageId, val occupancyId: RoomOccupancyId? = null, val date: LocalDate? = null)

/** 창 가운데에 뜨는 시트·대화상자. 한 번에 하나만 뜬다. */
sealed interface Sheet {
    data object NewBooking : Sheet
    data object Export : Sheet
    data class Edit(val target: PeekTarget) : Sheet
    data class EditInfo(val usageId: RoomUsageId) : Sheet
    data class Cancel(val target: PeekTarget) : Sheet
    data class BulkCancel(val usageIds: List<RoomUsageId>) : Sheet
}

/** 열린 파일 하나에 대한 화면 상태. 화면들은 [revision] 이 바뀔 때마다 DB 를 다시 읽는다. */
class AppState(val db: SqliteConnector, val file: Path) {
    var revision by mutableIntStateOf(0)
        private set
    var view by mutableStateOf(View.Week)
    var roomId by mutableStateOf<ClassroomId?>(null)

    /** 시간표·전체 현황이 보여 주는 날. 주간 보기는 이 날이 속한 주. */
    var day by mutableStateOf(today())
    var peek by mutableStateOf<PeekTarget?>(null)
    var sheet by mutableStateOf<Sheet?>(null)
    var sidebarCollapsed by mutableStateOf(false)
    var sidebarOverlay by mutableStateOf(false)
    var conflictPair by mutableStateOf<Pair<RoomOccupancyId, RoomOccupancyId>?>(null)
    var toast by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var savedAt by mutableStateOf(nowTime())

    init {
        roomId = db.classrooms().firstOrNull()?.id
        if (roomId == null) view = View.Rooms
    }

    fun go(to: View, room: ClassroomId? = roomId) {
        view = to
        roomId = room
        peek = null
        sidebarOverlay = false
    }

    /** 사용자 동작 1개 = 트랜잭션 1개. 성공하면 화면을 다시 읽고 [done] 을 토스트로 보여 준다. */
    fun <T> write(done: String? = null, block: SqliteConnector.() -> T): T? = try {
        db.transaction(block).also {
            revision++
            savedAt = nowTime()
            if (done != null) toast = done
        }
    } catch (e: Exception) {
        error = friendly(e)
        null
    }

    /**
     * 중복 경고가 있을 수 있는 저장. 새 중복이 생기면 전부 되돌리고 그 중복 목록을 돌려준다(사유를 받아 다시 부르면 된다).
     * 저장되면 빈 목록, 오류면 null.
     */
    fun save(done: String, block: SqliteConnector.() -> SaveResult<*>): List<ConflictView>? = try {
        db.transaction {
            val result = block()
            if (result is SaveResult.Conflicted) throw ConflictAbort(result.conflicts)
        }
        revision++
        savedAt = nowTime()
        toast = done
        emptyList()
    } catch (e: ConflictAbort) {
        e.conflicts
    } catch (e: Exception) {
        error = friendly(e)
        null
    }

    private class ConflictAbort(val conflicts: List<ConflictView>) : RuntimeException(null, null, false, false)

    fun toggleSidebar(wide: Boolean) {
        if (wide) sidebarCollapsed = !sidebarCollapsed else sidebarOverlay = !sidebarOverlay
    }

    /** 창 단축키. 처리했으면 true. */
    fun onKey(e: KeyEvent, wide: Boolean): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val ctrl = e.isCtrlPressed || e.isMetaPressed
        when {
            e.key == Key.Escape && sheet != null -> sheet = null
            e.key == Key.Escape && peek != null -> peek = null
            ctrl && e.key == Key.N -> sheet = Sheet.NewBooking
            ctrl && e.key == Key.P -> sheet = Sheet.Export
            ctrl && e.key == Key.Backslash -> toggleSidebar(wide)
            ctrl && e.key == Key.F -> go(View.List)
            sheet == null && view == View.Week && e.key == Key.DirectionLeft -> day = day.minus(7, DateTimeUnit.DAY)
            sheet == null && view == View.Week && e.key == Key.DirectionRight -> day = day.plus(7, DateTimeUnit.DAY)
            else -> return false
        }
        return true
    }

    fun close() = db.close()

    companion object {
        fun open(path: Path): AppState = AppState(SqliteConnector.open(path), path).also { Recent.add(path) }
    }
}

/** DB 오류를 화면 문장으로. 무엇이 어떻게 됐는지 + 어떻게 하면 되는지. */
fun friendly(e: Throwable): String {
    val m = e.message.orEmpty()
    return when {
        "FOREIGN KEY" in m -> "다른 기록이 이 항목을 쓰고 있어서 변경이 저장되지 않았어요. 그 기록을 먼저 정리해 주세요."
        "UNIQUE" in m -> "같은 이름이 이미 있어서 변경이 저장되지 않았어요. 다른 이름을 써 주세요."
        "within room_usage period" in m -> "일정 기간이 사용 기간 밖으로 나가서 변경이 저장되지 않았어요. 기간을 맞춰 주세요."
        "overlaps another exception" in m -> "이 날짜에는 이미 날짜별 변경이 있어요. 기존 변경을 먼저 지워 주세요."
        e is IllegalArgumentException || e is IllegalStateException -> m
        else -> "변경 내용이 파일에 저장되지 않았어요. ($m)"
    }
}

/** 최근에 연 파일 (시작 화면) */
object Recent {
    private val prefs = Preferences.userRoot().node("pclectmng")

    fun list(): List<Path> = prefs.get("recent", "").lines().filter { it.isNotBlank() }.map { Path.of(it) }

    fun add(path: Path) = save(listOf(path.toAbsolutePath()) + list().filter { it != path.toAbsolutePath() })

    fun remove(path: Path) = save(list().filter { it != path })

    fun exists(path: Path) = Files.exists(path)

    private fun save(paths: List<Path>) = prefs.put("recent", paths.take(8).joinToString("\n"))
}
