package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.ui.writeNow
import com.example.pclectmng.occupy.service.LocalOccupyApi

import com.example.pclectmng.occupy.model.EditScope

import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * 여러 문장을 실행하는 저장이 중간에 실패하면 전부 되돌아가는지 본다.
 * 실패 전후의 모든 테이블 내용을 다른 연결로 읽어(커밋된 것만 보인다) 비교하고,
 * 실패 뒤에도 연결이 자동 커밋 상태로 돌아와 다음 쓰기가 바로 커밋되는지 확인한다.
 */
class TransactionAtomicityTest {
    private lateinit var file: Path
    private lateinit var db: SqliteConnector
    private lateinit var sem: SemesterEntity
    private lateinit var room: ClassroomEntity
    private lateinit var python: ProgramEntity

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-atomic", ".db").also { Files.delete(it) }
        db = SqliteConnector.open(file)
        sem = db.insertSemester(
            SemesterEntity(
                name = "2026-1",
                regularStartDate = d("2026-03-02"), regularEndDate = d("2026-06-19"),
                seasonalStartDate = d("2026-06-25"), seasonalEndDate = d("2026-07-15"),
                vacationStartDate = d("2026-07-16"), vacationEndDate = d("2026-08-31"),
            ),
        )
        room = db.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40))
        python = db.insertProgram(ProgramEntity(name = "Python"))
    }

    @AfterTest
    fun tearDown() {
        db.close()
        Files.deleteIfExists(file)
    }

    /** 다른 연결로 모든 테이블의 내용을 읽는다. 커밋된 것만 보인다. */
    private fun snapshot(): String = DriverManager.getConnection("jdbc:sqlite:$file").use { c ->
        val tables = c.createStatement().use { st ->
            st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name")
                .use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
        tables.joinToString("\n") { table ->
            c.createStatement().use { st ->
                st.executeQuery("SELECT * FROM $table ORDER BY 1, 2").use { rs ->
                    val n = rs.metaData.columnCount
                    "$table: " + buildList { while (rs.next()) add((1..n).joinToString(",") { rs.getString(it) ?: "NULL" }) }
                }
            }
        }
    }

    private fun usage() = RoomUsageEntity(
        usageType = UsageType.REGULAR_CLASS, semesterId = sem.id, appliedOn = d("2026-02-10"), headcount = 30,
        usageName = "자료구조", userName = "홍길동", startDate = sem.regularStartDate, endDate = sem.regularEndDate,
    )

    private fun rule(day: DayOfWeek, start: LocalDate = sem.regularStartDate, roomId: ClassroomId = room.id) = RoomOccupancyEntity(
        usageId = RoomUsageId(0), days = setOf(day), startDate = start, endDate = sem.regularEndDate,
        classroomId = roomId, startTime = t("09:00"), endTime = t("10:30"),
    )

    private fun createUsage(vararg days: DayOfWeek, programs: Set<ProgramId> = emptySet()): RoomUsageId =
        assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(usage(), days.map { rule(it) }, programs)).value

    /** [action]이 실패하고, DB는 그대로이고, 연결은 다음 쓰기를 바로 커밋하는지. */
    private fun assertRolledBack(action: () -> Unit) {
        val before = snapshot()
        assertFails { action() }
        assertEquals(before, snapshot(), "실패한 저장의 일부가 DB 에 남았다")
        val next = db.insertProgram(ProgramEntity(name = "다음 쓰기"))
        assertEquals(true, snapshot().contains("${next.id.value},다음 쓰기"), "실패 뒤 다음 쓰기가 커밋되지 않았다")
    }

    @Test
    fun createUsageRollsBackWhenLaterOccupancyViolatesTrigger() = assertRolledBack {
        // 장소사용·프로그램·첫 세부내역을 넣은 뒤, 두 번째 세부내역이 사용 기간 밖이라 트리거에 걸린다.
        db.createUsage(usage(), listOf(rule(DayOfWeek.MONDAY), rule(DayOfWeek.TUESDAY, start = d("2026-02-02"))), setOf(python.id))
    }

    @Test
    fun createUsageRollsBackWhenProgramDoesNotExist() = assertRolledBack {
        db.createUsage(usage(), listOf(rule(DayOfWeek.MONDAY)), setOf(python.id, ProgramId(999)))
    }

    @Test
    fun createUsageRollsBackWhenLaterOccupancyRoomDoesNotExist() = assertRolledBack {
        db.createUsage(usage(), listOf(rule(DayOfWeek.MONDAY), rule(DayOfWeek.TUESDAY, roomId = ClassroomId(999))), setOf(python.id))
    }

    @Test
    fun updateUsageInfoRestoresProgramsWhenReplacingFails() {
        val id = createUsage(DayOfWeek.MONDAY, programs = setOf(python.id))
        // 필요한 프로그램을 지운 다음 다시 넣다가 외래 키에 걸린다.
        assertRolledBack { db.updateUsageInfo(db.findUsage(id)!!.copy(headcount = 5), setOf(ProgramId(999))) }
    }

    @Test
    fun editFromRollsBackNewRuleWhenMovingExceptionFails() {
        val mon = db.occupanciesOf(createUsage(DayOfWeek.MONDAY)).single()
        // 3/23 하루만 시작 10:00(끝은 원래 10:30)
        assertIs<SaveResult.Saved<Unit>>(db.editOccupancy(mon.id, EditScope.OnlyDate(d("2026-03-23")), ScheduleChange(startTime = t("10:00"))))
        // 3/16부터 끝을 09:30으로: 새 규칙을 넣은 뒤, 3/23 예외를 옮기는 UPDATE가 트리거에 걸린다(10:00 >= 09:30).
        assertRolledBack { db.editOccupancy(mon.id, EditScope.From(d("2026-03-16")), ScheduleChange(endTime = t("09:30"))) }
    }

    @Test
    fun outerTransactionFailureUndoesInnerSavepoints() = assertRolledBack {
        db.transaction {
            assertIs<SaveResult.Saved<RoomUsageId>>(createUsage(usage(), listOf(rule(DayOfWeek.MONDAY))))
            cancelUsage(RoomUsageId(999))
        }
    }

    @Test
    fun caughtInnerFailureKeepsOnlyTheSuccessfulPart() {
        val before = snapshot()
        db.transaction {
            assertIs<SaveResult.Saved<RoomUsageId>>(createUsage(usage(), listOf(rule(DayOfWeek.MONDAY))))
            runCatching { createUsage(usage(), listOf(rule(DayOfWeek.WEDNESDAY), rule(DayOfWeek.FRIDAY, roomId = ClassroomId(999)))) }
        }
        assertNotEquals(before, snapshot(), "성공한 사용은 커밋돼야 한다")
        assertEquals(1, db.usagesOf(sem.id, includeCanceled = true).size)
        assertEquals(listOf(setOf(DayOfWeek.MONDAY)), db.allOccupancies().map { it.days })
    }

    @Test
    fun appStateWriteRollsBackTheWholeUserAction() {
        val ok = createUsage(DayOfWeek.MONDAY)
        OccupyService.open(file).use { service ->
            val state = AppState(LocalOccupyApi(service), file)
            val before = snapshot()
            // 일괄 취소 중 하나가 실패하면 앞의 취소도 되돌아간다.
            assertNull(state.writeNow("취소됐어요") { cancelUsages(listOf(ok, RoomUsageId(999))) })
            assertNotNull(state.error)
            assertEquals(before, snapshot())
        }
    }
}
