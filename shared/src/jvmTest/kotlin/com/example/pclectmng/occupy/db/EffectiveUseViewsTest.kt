package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.LocalDate
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 앱은 실제 사용일과 겹침을 Kotlin 한 곳([com.example.pclectmng.occupy.model.effectiveDates])에서 계산하고,
 * 스키마의 뷰 v_effective_occupancy·v_duplicate·v_conflict는 같은 내용을 SQL로 들여다보는 용도로만 남아 있다.
 * 둘이 어긋나면 SQL로 본 것과 앱이 보여 주는 것이 달라지므로, 2026-2 예시 데이터 전체에서 결과가 같은지 대조한다.
 */
class EffectiveUseViewsTest {
    private lateinit var file: Path
    private lateinit var db: SqliteConnector

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-views", ".db").also(Files::delete)
        OccupyService.open(file).use { Semester2026_2.load(it) }
        craftEdgeCases()
        db = SqliteConnector.open(file)
    }

    /**
     * 경계가 되는 자료를 앱의 저장 경로를 거치지 않고 SQL로 직접 넣는다. 앱의 저장은 같은 계산으로 중복을 걸러 내므로,
     * 그 경로로만 만든 자료에서는 계산이 틀려도 두 결과가 같이 틀릴 수 있다.
     * 같은 강의실·같은 날(2027-03-08 월)에: 맞닿는 두 사용, 그 둘째와 겹치는 사용, 겹치지만 취소된 신청,
     * 매주 반복 중 하루는 휴강하고 하루는 시간을 옮겨 맞닿게 한 사용.
     */
    private fun craftEdgeCases() = DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}").use { c ->
        c.createStatement().use { st ->
            fun id(sql: String) = st.executeQuery(sql).use { rs -> rs.next(); rs.getLong(1) }
            val semester = id("SELECT id FROM semester LIMIT 1")
            val room = id("SELECT id FROM classroom ORDER BY id LIMIT 1")
            fun usage(name: String, from: String, to: String, canceled: Int = 0): Long {
                st.executeUpdate(
                    """INSERT INTO room_usage (usage_type, is_pending, semester_id, applied_on, headcount, usage_name, user_name, start_date, end_date, is_canceled)
                       VALUES ('NON_REGULAR_CLASS', 0, $semester, '2027-03-01', 10, '$name', '시험', '$from', '$to', $canceled)""",
                )
                return id("SELECT last_insert_rowid()")
            }
            fun rule(usage: Long, days: String, from: String, to: String, start: String, end: String): Long {
                st.executeUpdate(
                    """INSERT INTO room_occupancy (usage_id, days, start_date, end_date, classroom_id, start_time, end_time)
                       VALUES ($usage, '$days', '$from', '$to', $room, '$start', '$end')""",
                )
                return id("SELECT last_insert_rowid()")
            }
            val monday = "1000000"
            rule(usage("맞닿음 앞", "2027-03-08", "2027-03-08"), monday, "2027-03-08", "2027-03-08", "09:00", "10:00")
            rule(usage("맞닿음 뒤", "2027-03-08", "2027-03-08"), monday, "2027-03-08", "2027-03-08", "10:00", "11:00")
            rule(usage("겹침", "2027-03-08", "2027-03-08"), monday, "2027-03-08", "2027-03-08", "10:30", "11:30")
            rule(usage("취소된 겹침", "2027-03-08", "2027-03-08", canceled = 1), monday, "2027-03-08", "2027-03-08", "09:30", "10:30")
            val weekly = rule(usage("반복", "2027-03-08", "2027-03-29"), monday, "2027-03-08", "2027-03-29", "13:00", "14:00")
            st.executeUpdate("INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date) VALUES ($weekly, 'CANCEL', '2027-03-15', '2027-03-15')")
            st.executeUpdate("INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date, new_start_time, new_end_time) VALUES ($weekly, 'MODIFY', '2027-03-08', '2027-03-08', '11:30', '12:30')")
            val other = id("SELECT id FROM classroom WHERE id <> $room ORDER BY id LIMIT 1")
            st.executeUpdate("INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date, new_classroom_id) VALUES ($weekly, 'MODIFY', '2027-03-22', '2027-03-22', $other)")
        }
    }

    @AfterTest
    fun tearDown() {
        db.close()
        Files.deleteIfExists(file)
    }

    /** 뷰의 모든 행을 [columns] 값의 줄로 읽는다. */
    private fun view(name: String, vararg columns: String): Set<List<String?>> =
        DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}").use { c ->
            c.createStatement().use { st ->
                st.executeQuery("SELECT ${columns.joinToString()} FROM $name").use { rs ->
                    buildSet { while (rs.next()) add(columns.map { rs.getString(it) }) }
                }
            }
        }

    private fun hm(t: kotlinx.datetime.LocalTime) = "%02d:%02d".format(t.hour, t.minute)

    @Test
    fun effectiveUsesMatchTheView() {
        val fromView = view(
            "v_effective_occupancy", "occupancy_id", "usage_id", "occurrence_date", "classroom_id", "start_time", "end_time",
            "exception_id", "usage_type", "usage_name", "user_name", "department", "headcount", "is_pending",
        )
        val fromApp = db.effectiveOccupanciesBetween(kotlinx.datetime.LocalDate(2000, 1, 1), kotlinx.datetime.LocalDate(2100, 1, 1)).map {
            listOf(
                "${it.occupancyId.value}", "${it.usageId.value}", "${it.date}", "${it.classroomId.value}", hm(it.startTime), hm(it.endTime),
                it.exceptionId?.value?.toString(), it.usageType.name, it.usageName, it.userName, it.department, "${it.headcount}", if (it.isPending) "1" else "0",
            )
        }
        assertTrue(fromView.size > 1000, "예시 데이터가 충분히 들어 있어야 한다: ${fromView.size}")
        assertEquals(fromView.size, fromApp.size, "같은 사용이 두 번 나오면 안 된다")
        assertEquals(fromView, fromApp.toSet())
    }

    @Test
    fun rangeAndRoomFiltersKeepBoundaryDaysAndTemporaryMoves() {
        val start = LocalDate(2027, 3, 8)
        val moved = LocalDate(2027, 3, 22)
        val end = LocalDate(2027, 3, 29)
        val all = db.effectiveOccupanciesBetween(start, end)
        val home = all.single { it.date == end && it.usageName == "반복" }.classroomId
        val away = all.single { it.date == moved && it.usageName == "반복" }.classroomId
        assertTrue(home != away)
        for (room in listOf(home, away)) {
            assertEquals(all.filter { it.classroomId == room && it.date == moved }, db.effectiveOccupancies(room, moved, moved))
            assertEquals(all.filter { it.classroomId == room }, db.effectiveOccupancies(room, start, end))
        }
        assertTrue(db.effectiveOccupanciesBetween(end, start).isEmpty())
        val conflicts = db.conflicts()
        assertEquals(conflicts.filter { it.date >= start }, db.conflicts(from = start))
        assertEquals(conflicts.filter { it.date <= start }, db.conflicts(to = start))
        assertEquals(conflicts.filter { it.date == start && it.classroomId == home }, db.conflicts(home, start, start))
    }

    @Test
    fun duplicatesAndConflictsMatchTheViews() {
        val columns = arrayOf(
            "classroom_id", "occurrence_date", "occupancy_id_1", "usage_id_1", "start_time_1", "end_time_1",
            "occupancy_id_2", "usage_id_2", "start_time_2", "end_time_2",
        )
        fun rows(list: List<com.example.pclectmng.occupy.db.entity.ConflictView>) = list.map {
            listOf<String?>(
                "${it.classroomId.value}", "${it.date}", "${it.occupancyId1.value}", "${it.usageId1.value}", hm(it.startTime1), hm(it.endTime1),
                "${it.occupancyId2.value}", "${it.usageId2.value}", hm(it.startTime2), hm(it.endTime2),
            )
        }
        val duplicates = rows(db.allDuplicates())
        val conflicts = rows(db.conflicts())
        assertTrue(duplicates.isNotEmpty() && conflicts.size < duplicates.size, "겹침과 무시한 겹침이 모두 있어야 한다: ${duplicates.size}, ${conflicts.size}")
        assertEquals(view("v_duplicate", *columns), duplicates.toSet())
        assertEquals(view("v_conflict", *columns), conflicts.toSet())
        assertEquals(duplicates.size, duplicates.toSet().size)
    }
}
