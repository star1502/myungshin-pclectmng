package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.InstallType
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.db.entity.SemesterId
import com.example.pclectmng.occupy.db.entity.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.nio.file.Files
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SqliteConnectorTest {

    private lateinit var db: SqliteConnector
    private lateinit var semester: SemesterEntity
    private lateinit var room301: ClassroomEntity
    private lateinit var room302: ClassroomEntity
    private lateinit var python: ProgramEntity

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    @BeforeTest
    fun setUp() {
        db = SqliteConnector.openInMemory()
        semester = db.insertSemester(
            SemesterEntity(
                name = "2026-1",
                regularStartDate = d("2026-03-02"), regularEndDate = d("2026-06-19"),
                seasonalStartDate = d("2026-06-25"), seasonalEndDate = d("2026-07-15"),
                vacationStartDate = d("2026-06-20"), vacationEndDate = d("2026-08-31"),
            ),
        )
        room301 = db.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40))
        room302 = db.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "302", capacity = 30))
        python = db.insertProgram(ProgramEntity(name = "Python"))
        db.installProgram(ClassroomProgramEntity(room301.id, python.id, InstallType.USER_INSTALLED, d("2026-02-20"), "관리자"))
    }

    @AfterTest
    fun tearDown() = db.close()

    private fun usage(name: String, start: String = "2026-03-02", end: String = "2026-06-19", type: UsageType = UsageType.REGULAR_CLASS) =
        RoomUsageEntity(
            usageType = type, semesterId = semester.id, appliedOn = d("2026-02-10"), headcount = 30,
            usageName = name, userName = "홍길동", startDate = d(start), endDate = d(end),
        )

    private fun rule(day: DayOfWeek, room: ClassroomEntity, from: String, to: String, start: String = "2026-03-02", end: String = "2026-06-19") =
        RoomOccupancyEntity(usageId = RoomUsageId(0), dayOfWeek = day, startDate = d(start), endDate = d(end), classroomId = room.id, startTime = t(from), endTime = t(to))

    /** 월/수 09:00-12:00, 301호 */
    private fun createDbClass(): RoomUsageId {
        val result = db.createUsage(
            usage("데이터베이스"),
            listOf(rule(DayOfWeek.MONDAY, room301, "09:00", "12:00"), rule(DayOfWeek.WEDNESDAY, room301, "09:00", "12:00")),
            programIds = setOf(python.id),
        )
        return assertIs<SaveResult.Saved<RoomUsageId>>(result).value
    }

    @Test
    fun classroomCandidatesByProgramAndCapacity() {
        assertEquals(listOf(room301), db.classroomsHavingAll(setOf(python.id), minCapacity = 35))
        assertEquals(emptyList(), db.classroomsHavingAll(setOf(python.id), minCapacity = 41))
        assertEquals(listOf(room301, room302), db.classrooms(Campus.CAMPUS_1))
    }

    @Test
    fun createUsageAndWeeklyTimetable() {
        val usageId = createDbClass()
        assertEquals(setOf(python.id), db.requiredProgramIds(usageId))
        val week = db.weekEffectiveOccupancies(room301.id, d("2026-03-05"))
        assertEquals(listOf(d("2026-03-02"), d("2026-03-04")), week.map { it.date })
        assertEquals(16 + 16, db.effectiveOccupancies(room301.id, semester.regularStartDate, semester.regularEndDate).size)
    }

    @Test
    fun overlapIsWarnedAndCanBeIgnoredWithReason() {
        createDbClass()
        val exam = usage("중간고사", "2026-04-20", "2026-04-20", UsageType.EXAM_RENTAL)
        val examRule = listOf(rule(DayOfWeek.MONDAY, room301, "11:00", "13:00", "2026-04-20", "2026-04-20"))

        // 사유 없이 저장 → 경고, 아무것도 저장되지 않음
        val warned = assertIs<SaveResult.Conflicted>(db.createUsage(exam, examRule))
        assertEquals(1, warned.conflicts.size)
        assertEquals(d("2026-04-20"), warned.conflicts.single().date)
        assertEquals(1, db.usagesOf(semester.id).size)

        // 사유를 넣어 저장 → 저장 + 무시 기록
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(exam, examRule, overlapReason = "시험 시간에 수업 공동 진행"))
        assertEquals(1, saved.ignoredConflicts.size)
        assertEquals(emptyList(), db.conflicts())
        assertEquals("시험 시간에 수업 공동 진행", db.overlapIgnores().single().reason)

        // 장소사용 취소 → 사용현황에서 빠짐
        db.cancelUsage(saved.value)
        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-04-20")).none { it.usageId == saved.value })
    }

    @Test
    fun editOnlyOneDate() {
        val usageId = createDbClass()
        val wed = db.occupanciesOf(usageId).single { it.dayOfWeek == DayOfWeek.WEDNESDAY }

        db.editOccupancy(wed.id, EditScope.Only(d("2026-04-22")), ScheduleChange(classroomId = room302.id))
        db.cancelOccurrence(wed.id, d("2026-04-29"))

        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-04-22")).none { it.dayOfWeek == DayOfWeek.WEDNESDAY })
        val moved = db.weekEffectiveOccupancies(room302.id, d("2026-04-22")).single()
        assertTrue(moved.isModified)
        assertEquals(t("09:00"), moved.startTime)
        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-04-29")).none { it.dayOfWeek == DayOfWeek.WEDNESDAY })

        // 사용 날짜가 아닌 날은 바꿀 수 없다
        assertFailsWith<IllegalArgumentException> {
            db.editOccupancy(wed.id, EditScope.Only(d("2026-04-23")), ScheduleChange(startTime = t("10:00")))
        }
    }

    @Test
    fun oneDayEditReplacesTheExceptionAlreadyOnThatDate() {
        val usageId = createDbClass()
        val wed = db.occupanciesOf(usageId).single { it.dayOfWeek == DayOfWeek.WEDNESDAY }
        fun on(room: ClassroomEntity, date: String) = db.effectiveOccupancies(room.id, d(date), d(date)).filter { it.occupancyId == wed.id }

        // 302호로 옮긴 날의 시간을 다시 바꾸면 새 변경이 대신한다: 값은 규칙 기준이라 강의실은 301호로 돌아온다
        db.editOccupancy(wed.id, EditScope.Only(d("2026-04-22")), ScheduleChange(classroomId = room302.id))
        db.editOccupancy(wed.id, EditScope.Only(d("2026-04-22")), ScheduleChange(startTime = t("10:00")))
        assertEquals(emptyList(), on(room302, "2026-04-22"))
        assertEquals(t("10:00") to t("12:00"), on(room301, "2026-04-22").single().let { it.startTime to it.endTime })

        // 바뀐 날을 취소하면 취소가 대신한다
        db.cancelOccurrence(wed.id, d("2026-04-22"))
        assertEquals(emptyList(), on(room301, "2026-04-22"))
        assertEquals(listOf(ExceptionType.CANCEL), db.exceptionsOf(wed.id).map { it.type })

        // 되돌리면 규칙대로. 예외가 없는 날을 되돌려도 그대로다
        db.restoreOccurrence(wed.id, d("2026-04-22"))
        db.restoreOccurrence(wed.id, d("2026-04-29"))
        assertEquals(emptyList(), db.exceptionsOf(wed.id))
        assertEquals(t("09:00"), on(room301, "2026-04-22").single().startTime)
    }

    @Test
    fun oneDayEditCarvesItsDateOutOfAPeriodException() {
        val usageId = createDbClass()
        val mon = db.occupanciesOf(usageId).single { it.dayOfWeek == DayOfWeek.MONDAY }
        fun on(room: ClassroomEntity, date: String) = db.effectiveOccupancies(room.id, d(date), d(date)).filter { it.occupancyId == mon.id }
        // 4/27 ~ 5/11 세 번의 월요일을 302호로
        db.addException(RoomOccupancyDeltaEntity.modify(mon.id, d("2026-04-27"), d("2026-05-11"), newClassroomId = room302.id))

        // 가운데 5/4 만 취소: 앞뒤 날짜의 변경은 남는다
        db.cancelOccurrence(mon.id, d("2026-05-04"))
        assertEquals(
            listOf(
                Triple(ExceptionType.MODIFY, d("2026-04-27"), d("2026-05-03")),
                Triple(ExceptionType.CANCEL, d("2026-05-04"), d("2026-05-04")),
                Triple(ExceptionType.MODIFY, d("2026-05-05"), d("2026-05-11")),
            ),
            db.exceptionsOf(mon.id).map { Triple(it.type, it.startDate, it.endDate) },
        )
        assertEquals(1, on(room302, "2026-04-27").size)
        assertEquals(emptyList(), on(room302, "2026-05-04") + on(room301, "2026-05-04"))
        assertEquals(1, on(room302, "2026-05-11").size)

        // 기간의 첫날·끝날을 되돌리면 기간이 그만큼 줄어든다
        db.restoreOccurrence(mon.id, d("2026-04-27"))
        db.restoreOccurrence(mon.id, d("2026-05-11"))
        assertEquals(
            listOf(d("2026-04-28") to d("2026-05-03"), d("2026-05-04") to d("2026-05-04"), d("2026-05-05") to d("2026-05-10")),
            db.exceptionsOf(mon.id).map { it.startDate to it.endDate },
        )
        assertEquals(1, on(room301, "2026-04-27").size)
        assertEquals(1, on(room301, "2026-05-11").size)
    }

    @Test
    fun editFromDateSplitsRuleAndMovesExceptions() {
        val usageId = createDbClass()
        val mon = db.occupanciesOf(usageId).single { it.dayOfWeek == DayOfWeek.MONDAY }
        db.transaction {
            // 4/27~5/4 는 302호로(분할 지점에 걸침), 5/18 은 취소(분할 지점 이후)
            addException(RoomOccupancyDeltaEntity.modify(mon.id, d("2026-04-27"), d("2026-05-04"), newClassroomId = room302.id))
            cancelOccurrence(mon.id, d("2026-05-18"))
        }

        db.editOccupancy(mon.id, EditScope.From(d("2026-05-04")), ScheduleChange(startTime = t("10:00"), endTime = t("13:00")))

        val mondays = db.occupanciesOf(usageId).filter { it.dayOfWeek == DayOfWeek.MONDAY }
        assertEquals(2, mondays.size)
        val (before, after) = mondays
        assertEquals(d("2026-05-03"), before.endDate)
        assertEquals(t("09:00"), before.startTime)
        assertEquals(d("2026-05-04"), after.startDate)
        assertEquals(t("10:00"), after.startTime)
        assertEquals(listOf(d("2026-04-27")), db.exceptionsOf(before.id).map { it.startDate })
        assertEquals(listOf(d("2026-05-04"), d("2026-05-18")), db.exceptionsOf(after.id).map { it.startDate })

        val may4 = db.weekEffectiveOccupancies(room302.id, d("2026-05-04")).single()
        assertEquals(t("10:00") to t("13:00"), may4.startTime to may4.endTime)
        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-05-18")).none { it.dayOfWeek == DayOfWeek.MONDAY })
        assertEquals(t("10:00"), db.weekEffectiveOccupancies(room301.id, d("2026-05-11")).first().startTime)
        assertEquals(t("09:00"), db.weekEffectiveOccupancies(room301.id, d("2026-04-20")).first().startTime)
    }

    @Test
    fun editAllAndConflictingEditIsRolledBack() {
        val usageId = createDbClass()
        val wed = db.occupanciesOf(usageId).single { it.dayOfWeek == DayOfWeek.WEDNESDAY }
        db.editOccupancy(wed.id, EditScope.All, ScheduleChange(startTime = t("13:00"), endTime = t("15:00")))
        assertTrue(db.effectiveOccupancies(room301.id, semester.regularStartDate, semester.regularEndDate)
            .filter { it.dayOfWeek == DayOfWeek.WEDNESDAY }.all { it.startTime == t("13:00") })

        // 302호 화요일 수업을 301호 월요일로 옮기면 중복 → 사유 없으면 되돌림
        val other = assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(usage("운영체제"), listOf(rule(DayOfWeek.TUESDAY, room302, "10:00", "11:00"))),
        ).value
        val tue = db.occupanciesOf(other).single()
        val change = ScheduleChange(dayOfWeek = DayOfWeek.MONDAY, classroomId = room301.id)
        assertIs<SaveResult.Conflicted>(db.editOccupancy(tue.id, EditScope.All, change))
        assertEquals(tue, db.findOccupancy(tue.id))
        assertIs<SaveResult.Saved<Unit>>(db.editOccupancy(tue.id, EditScope.All, change, overlapReason = "합반"))
        assertEquals(emptyList(), db.conflicts())
    }

    @Test
    fun updateUsageInfoChangesOnlyBasicInfoAndPrograms() {
        val usageId = createDbClass()
        val before = db.findUsage(usageId)!!
        val office = db.insertProgram(ProgramEntity(name = "Office"))

        db.updateUsageInfo(
            before.copy(
                usageType = UsageType.NON_REGULAR_CLASS, isPending = true, headcount = 25, usageName = "데이터베이스 특강",
                userName = "김숙명", department = "컴퓨터과학전공", userContact = "02-710-9312", memo = "보강",
                // 아래 값은 바꾸지 않는다
                semesterId = semester.id, startDate = d("2026-04-01"), endDate = d("2026-04-30"), isCanceled = true,
            ),
            programIds = setOf(office.id),
        )

        val after = db.findUsage(usageId)!!
        assertEquals(UsageType.NON_REGULAR_CLASS, after.usageType)
        assertTrue(after.isPending)
        assertEquals(25, after.headcount)
        assertEquals("데이터베이스 특강", after.usageName)
        assertEquals("김숙명", after.userName)
        assertEquals("컴퓨터과학전공", after.department)
        assertEquals("02-710-9312", after.userContact)
        assertEquals("보강", after.memo)
        assertEquals(before.startDate to before.endDate, after.startDate to after.endDate)
        assertEquals(false, after.isCanceled)
        assertEquals(setOf(office.id), db.requiredProgramIds(usageId))
        assertEquals(32, db.effectiveOccupancies(room301.id, semester.regularStartDate, semester.regularEndDate).size)

        // 프로그램을 주지 않으면 그대로, 빈 집합이면 모두 뺀다
        db.updateUsageInfo(after.copy(department = null, memo = null))
        assertEquals(setOf(office.id), db.requiredProgramIds(usageId))
        assertEquals(null, db.findUsage(usageId)!!.department)
        db.updateUsageInfo(after, programIds = emptySet())
        assertEquals(emptySet(), db.requiredProgramIds(usageId))

        assertFailsWith<IllegalArgumentException> { db.updateUsageInfo(usage("새 사용")) }
        assertFailsWith<IllegalStateException> { db.updateUsageInfo(after.copy(id = RoomUsageId(999))) }
    }

    @Test
    fun confirmPendingUsage() {
        val result = db.createUsage(
            usage("송년 행사", "2026-04-20", "2026-04-20", UsageType.EXTERNAL_RENTAL).copy(isPending = true),
            listOf(rule(DayOfWeek.MONDAY, room302, "18:00", "20:00", "2026-04-20", "2026-04-20")),
        )
        val usageId = assertIs<SaveResult.Saved<RoomUsageId>>(result).value
        assertTrue(db.findUsage(usageId)!!.isPending)
        assertTrue(db.effectiveOccupancies(room302.id, d("2026-04-20"), d("2026-04-20")).single().isPending)

        db.confirmUsage(usageId)
        assertEquals(false, db.findUsage(usageId)!!.isPending)
        assertEquals(false, db.effectiveOccupancies(room302.id, d("2026-04-20"), d("2026-04-20")).single().isPending)
        db.confirmUsage(usageId) // 이미 확정된 건은 그대로

        db.cancelUsage(usageId)
        assertFailsWith<IllegalStateException> { db.confirmUsage(usageId) }
        assertFailsWith<NoSuchElementException> { db.confirmUsage(RoomUsageId(999)) }
    }

    @Test
    fun databaseRejectsInvalidRows() {
        val usageId = createDbClass()
        // 세부내역 기간이 장소사용 기간 밖 (트리거)
        val error = assertFailsWith<SQLException> {
            db.createUsage(
                usage("특강", "2026-04-01", "2026-04-30"),
                listOf(rule(DayOfWeek.FRIDAY, room302, "09:00", "10:00", "2026-04-01", "2026-05-29")),
            )
        }
        assertTrue("within room_usage period" in error.message.orEmpty())
        assertEquals(1, db.usagesOf(semester.id).size)

        // 엔티티 단계 검증: 기간 안에 해당 요일이 없음 / 취소 예외에 변경값
        assertFailsWith<IllegalArgumentException> { rule(DayOfWeek.TUESDAY, room301, "09:00", "10:00", "2026-03-02", "2026-03-02") }
        assertFailsWith<IllegalArgumentException> {
            RoomOccupancyDeltaEntity(occupancyId = RoomOccupancyId(1), type = ExceptionType.CANCEL,
                startDate = d("2026-03-02"), endDate = d("2026-03-02"), newClassroomId = room302.id)
        }
        // FK: 존재하지 않는 강의실로는 바꿀 수 없다
        assertFailsWith<SQLException> {
            db.editOccupancy(db.occupanciesOf(usageId).first().id, EditScope.All, ScheduleChange(classroomId = ClassroomId(999)))
        }
    }

    @Test
    fun fileDatabaseKeepsSchemaAndData() {
        val dir = Files.createTempDirectory("pclectmng")
        val file = dir.resolve("test.db")
        SqliteConnector.open(file).use { it.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_2, name = "101", capacity = 20)) }
        SqliteConnector.open(file).use { assertEquals(listOf("101"), it.classrooms(Campus.CAMPUS_2).map { c -> c.name }) }
        file.toFile().delete()
        dir.toFile().delete()
    }

    @Test
    fun foreignSqliteFileIsRejectedAndLeftUntouched() {
        val dir = Files.createTempDirectory("pclectmng")
        val file = dir.resolve("other-app.db")
        val url = "jdbc:sqlite:${file.toAbsolutePath()}"
        fun objects() = DriverManager.getConnection(url).use { c ->
            c.createStatement().use { st ->
                st.executeQuery("SELECT name FROM sqlite_master ORDER BY name").use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
            }
        }
        try {
            // 다른 프로그램의 DB: user_version 은 0 이지만 테이블이 있다
            DriverManager.getConnection(url).use { c -> c.createStatement().use { it.executeUpdate("CREATE TABLE notes (id INTEGER PRIMARY KEY, body TEXT)") } }

            assertFailsWith<IllegalStateException> { SqliteConnector.open(file) }
            assertEquals(listOf("notes"), objects())
        } finally {
            Files.deleteIfExists(file)
            dir.toFile().delete()
        }
    }

    @Test
    fun schemaVersion1DatabaseIsMigrated() {
        val dir = Files.createTempDirectory("pclectmng")
        val file = dir.resolve("v1.db")
        val url = "jdbc:sqlite:${file.toAbsolutePath()}"
        SqliteConnector.open(file).use { it.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40)) }
        // 스키마 1 처럼 만든다: 뷰 이름이 v_occurrence 이고 user_version = 1.
        DriverManager.getConnection(url).use { c ->
            c.createStatement().use {
                it.executeUpdate(
                    """DROP VIEW v_conflict; DROP VIEW v_effective_occupancy;
                       CREATE VIEW v_occurrence AS SELECT 1 AS x;
                       PRAGMA user_version = 1;""",
                )
            }
        }

        SqliteConnector.open(file).use { assertEquals(listOf("301"), it.classrooms(Campus.CAMPUS_1).map { c -> c.name }) }

        DriverManager.getConnection(url).use { c ->
            c.createStatement().use { st ->
                assertEquals(SqliteConnector.SCHEMA_VERSION, st.executeQuery("PRAGMA user_version").use { it.getInt(1) })
                val views = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'view' ORDER BY name")
                    .use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
                assertEquals(listOf("v_conflict", "v_effective_occupancy"), views)
            }
        }
        file.toFile().delete()
        dir.toFile().delete()
    }

    @Test
    fun schemaVersion2DatabaseGetsBlockTypeAndKeepsData() {
        val dir = Files.createTempDirectory("pclectmng")
        val file = dir.resolve("v2.db")
        val url = "jdbc:sqlite:${file.toAbsolutePath()}"
        data class Snapshot(val occurrences: Any, val ignores: Any, val programs: Any, val exceptions: Any)
        fun SqliteConnector.snapshot() = Snapshot(
            effectiveOccupanciesBetween(d("2026-03-01"), d("2026-06-30")), overlapIgnores(), usagePrograms(), allExceptions(),
        )

        // 스키마 3 으로 만들고 사용·세부내역·예외·필요한 프로그램·중복 무시를 넣는다.
        val before = SqliteConnector.open(file).use { f ->
            val sem = f.insertSemester(semester.copy(id = SemesterId(0)))
            val room = f.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40))
            val prog = f.insertProgram(ProgramEntity(name = "Python"))
            fun u(name: String) = usage(name).copy(semesterId = sem.id)
            val a = assertIs<SaveResult.Saved<RoomUsageId>>(
                f.createUsage(u("데이터베이스"), listOf(rule(DayOfWeek.MONDAY, room, "09:00", "12:00")), setOf(prog.id)),
            ).value
            assertIs<SaveResult.Saved<RoomUsageId>>(
                f.createUsage(u("특강"), listOf(rule(DayOfWeek.MONDAY, room, "11:00", "13:00")), overlapReason = "합반"),
            )
            f.cancelOccurrence(f.occupanciesOf(a).single().id, d("2026-03-09"))
            f.snapshot()
        }
        // 스키마 2 로 되돌린다: room_usage 의 CHECK 에서 'BLOCK' 을 빼고 user_version = 2.
        DriverManager.getConnection(url).use { c ->
            c.createStatement().use {
                it.execute("PRAGMA writable_schema = ON")
                it.executeUpdate("UPDATE sqlite_schema SET sql = replace(sql, '''BLOCK''', '''EXTERNAL_RENTAL''') WHERE type = 'table' AND name = 'room_usage'")
                it.execute("PRAGMA writable_schema = OFF")
                it.execute("PRAGMA user_version = 2")
            }
        }
        DriverManager.getConnection(url).use { c ->
            val e = assertFailsWith<SQLException> {
                c.createStatement().use { it.executeUpdate("UPDATE room_usage SET usage_type = 'BLOCK'") }
            }
            assertTrue("CHECK" in e.message.orEmpty(), "스키마 2 에서는 BLOCK 이 거부되어야 합니다: ${e.message}")
        }

        SqliteConnector.open(file).use { f ->
            assertEquals(before, f.snapshot(), "올린 뒤에도 사용·예외·중복 무시·프로그램이 그대로여야 합니다")
            val sem = f.semesters().single()
            val room = f.classrooms().single()
            assertIs<SaveResult.Saved<RoomUsageId>>(
                f.createUsage(
                    usage("[대여불가] 입학시험", start = "2026-03-02", end = "2026-03-02", type = UsageType.BLOCK).copy(semesterId = sem.id),
                    listOf(rule(DayOfWeek.MONDAY, room, "13:00", "22:00", start = "2026-03-02", end = "2026-03-02")),
                ),
            )
            assertEquals(UsageType.BLOCK, f.effectiveOccupancies(room.id, d("2026-03-02"), d("2026-03-02")).last().usageType)
            // 외래 키가 다시 켜졌다: 없는 사용을 가리키는 세부내역은 거부된다.
            assertFailsWith<SQLException> {
                f.createUsage(usage("없는 학기").copy(semesterId = SemesterId(999)), listOf(rule(DayOfWeek.TUESDAY, room, "09:00", "10:00")))
            }
        }
        DriverManager.getConnection(url).use { c ->
            c.createStatement().use { st ->
                assertEquals(SqliteConnector.SCHEMA_VERSION, st.executeQuery("PRAGMA user_version").use { it.getInt(1) })
                assertEquals("ok", st.executeQuery("PRAGMA integrity_check").use { it.getString(1) })
            }
        }
        file.toFile().delete()
        dir.toFile().delete()
    }
}
