package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.model.RuleViolation

import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.RuleEdit
import com.example.pclectmng.occupy.model.ruleEditOf

import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.db.entity.HolidayEntity
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.Statement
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
                vacationStartDate = d("2026-07-16"), vacationEndDate = d("2026-08-31"),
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

    private fun rule(days: Set<DayOfWeek>, room: ClassroomEntity, from: String, to: String, start: String = "2026-03-02", end: String = "2026-06-19") =
        RoomOccupancyEntity(usageId = RoomUsageId(0), days = days, startDate = d(start), endDate = d(end), classroomId = room.id, startTime = t(from), endTime = t(to))

    private fun rule(day: DayOfWeek, room: ClassroomEntity, from: String, to: String, start: String = "2026-03-02", end: String = "2026-06-19") =
        rule(setOf(day), room, from, to, start, end)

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
    fun replacementChecksTheNewRulesEvenOutsideTheOriginalPeriod() {
        createDbClass()
        val first = "2026-03-02"
        val last = "2026-06-15"
        val original = rule(DayOfWeek.MONDAY, room302, "10:00", "11:00", first, first)
        val saved = db.createUsage(usage("옮길 신청", first, first), listOf(original))
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(saved).value
        val old = db.findUsage(id)!!
        val oldRule = db.occupanciesOf(id).single()
        val moved = listOf(oldRule.copy(classroomId = room301.id, startDate = d(last), endDate = d(last)))
        val preview = db.previewReplacement(old, moved, emptySet())
        assertEquals(listOf(d(last)), preview.map { it.date })
        val result = db.replaceUsage(old, moved, emptySet())
        assertEquals(preview, assertIs<SaveResult.Conflicted>(result).conflicts)
        assertEquals(oldRule, db.occupanciesOf(id).single())
    }

    @Test
    fun batchedPartsReadOnlySelectedUsagesWithTheirExceptionsAndPrograms() {
        val id = createDbClass()
        val rules = db.occupanciesOf(id)
        db.cancelOccurrence(rules.first().id, rules.first().firstOccurrence)
        db.createUsage(usage("다른 신청"), listOf(rule(DayOfWeek.FRIDAY, room302, "13:00", "15:00")), setOf(python.id))
        val parts = db.usageParts((1000L..2000L).map(::RoomUsageId) + id)
        assertEquals(rules.toSet(), parts.rules.toSet())
        assertEquals(db.exceptionsOfUsage(id), parts.deltas)
        assertEquals(listOf(id to python.id), parts.programs.map { it.usageId to it.programId })
        assertEquals(emptyList(), db.usages(d("2026-07-01")..d("2026-07-31")))
        assertEquals(2, db.usages(d("2026-06-19")..d("2026-07-01")).size)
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
    fun duplicateIsWarnedAndCanBeSuppressedWithReason() {
        createDbClass()
        val exam = usage("중간고사", "2026-04-20", "2026-04-20", UsageType.EXAM_RENTAL)
        val examRule = listOf(rule(DayOfWeek.MONDAY, room301, "11:00", "13:00", "2026-04-20", "2026-04-20"))

        // 사유 없이 저장 → 경고, 아무것도 저장되지 않음
        val warned = assertIs<SaveResult.Conflicted>(db.createUsage(exam, examRule))
        assertEquals(1, warned.conflicts.size)
        assertEquals(d("2026-04-20"), warned.conflicts.single().date)
        assertEquals(1, db.usagesOf(semester.id).size)

        // 사유를 넣어 저장 → 저장 + 무시 기록
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(exam, examRule, suppressReason = "시험 시간에 수업 공동 진행"))
        assertEquals(1, saved.suppressedConflicts.size)
        assertEquals(emptyList(), db.conflicts())
        assertEquals("시험 시간에 수업 공동 진행", db.suppressDuplicateOccupancies().single().reason)

        // 장소사용 취소 → 사용현황에서 빠짐
        db.cancelUsage(saved.value)
        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-04-20")).none { it.usageId == saved.value })
    }

    @Test
    fun editOnlyOneDate() {
        val usageId = createDbClass()
        val wed = db.occupanciesOf(usageId).single { DayOfWeek.WEDNESDAY in it.days }

        db.editOccupancy(wed.id, EditScope.OnlyDate(d("2026-04-22")), ScheduleChange(classroomId = room302.id))
        db.cancelOccurrence(wed.id, d("2026-04-29"))

        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-04-22")).none { it.dayOfWeek == DayOfWeek.WEDNESDAY })
        val moved = db.weekEffectiveOccupancies(room302.id, d("2026-04-22")).single()
        assertTrue(moved.isModified)
        assertEquals(t("09:00"), moved.startTime)
        assertTrue(db.weekEffectiveOccupancies(room301.id, d("2026-04-29")).none { it.dayOfWeek == DayOfWeek.WEDNESDAY })

        // 사용 날짜가 아닌 날은 바꿀 수 없다.
        assertFailsWith<IllegalArgumentException> {
            db.editOccupancy(wed.id, EditScope.OnlyDate(d("2026-04-23")), ScheduleChange(startTime = t("10:00")))
        }
    }

    @Test
    fun oneDayEditReplacesTheExceptionAlreadyOnThatDate() {
        val usageId = createDbClass()
        val wed = db.occupanciesOf(usageId).single { DayOfWeek.WEDNESDAY in it.days }
        fun on(room: ClassroomEntity, date: String) = db.effectiveOccupancies(room.id, d(date), d(date)).filter { it.occupancyId == wed.id }

        // 302호로 옮긴 날의 시간을 다시 바꾸면 새 변경이 대신한다: 값은 규칙 기준이라 강의실은 301호로 돌아온다.
        db.editOccupancy(wed.id, EditScope.OnlyDate(d("2026-04-22")), ScheduleChange(classroomId = room302.id))
        db.editOccupancy(wed.id, EditScope.OnlyDate(d("2026-04-22")), ScheduleChange(startTime = t("10:00")))
        assertEquals(emptyList(), on(room302, "2026-04-22"))
        assertEquals(t("10:00") to t("12:00"), on(room301, "2026-04-22").single().let { it.startTime to it.endTime })

        // 바뀐 날을 취소하면 취소가 대신한다.
        db.cancelOccurrence(wed.id, d("2026-04-22"))
        assertEquals(emptyList(), on(room301, "2026-04-22"))
        assertEquals(listOf(ExceptionType.CANCEL), db.exceptionsOf(wed.id).map { it.type })

        // 되돌리면 규칙대로. 예외가 없는 날을 되돌려도 그대로다.
        db.restoreOccurrence(wed.id, d("2026-04-22"))
        db.restoreOccurrence(wed.id, d("2026-04-29"))
        assertEquals(emptyList(), db.exceptionsOf(wed.id))
        assertEquals(t("09:00"), on(room301, "2026-04-22").single().startTime)
    }

    @Test
    fun oneDayEditCarvesItsDateOutOfAPeriodException() {
        val usageId = createDbClass()
        val mon = db.occupanciesOf(usageId).single { DayOfWeek.MONDAY in it.days }
        fun on(room: ClassroomEntity, date: String) = db.effectiveOccupancies(room.id, d(date), d(date)).filter { it.occupancyId == mon.id }
        // 4/27~5/11 세 번의 월요일을 302호로
        db.addException(RoomOccupancyDeltaEntity.modify(mon.id, d("2026-04-27"), d("2026-05-11"), newClassroomId = room302.id))

        // 가운데 5/4만 취소: 앞뒤 날짜의 변경은 남는다.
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

        // 첫날·끝 날을 되돌리면 양쪽에 월요일이 남지 않아 가운데 휴강만 남는다.
        db.restoreOccurrence(mon.id, d("2026-04-27"))
        db.restoreOccurrence(mon.id, d("2026-05-11"))
        assertEquals(
            listOf(d("2026-05-04") to d("2026-05-04")),
            db.exceptionsOf(mon.id).map { it.startDate to it.endDate },
        )
        assertEquals(1, on(room301, "2026-04-27").size)
        assertEquals(1, on(room301, "2026-05-11").size)
    }

    @Test
    fun splitAndShortenKeepOnlyPeriodsWithScheduledWeekdays() {
        val id = createDbClass()
        val mon = db.occupanciesOf(id).first { DayOfWeek.MONDAY in it.days }
        val start = d("2026-03-03")
        val sunday = d("2026-03-08")
        assertFailsWith<RuleViolation> { db.addException(RoomOccupancyDeltaEntity.cancel(mon.id, start, sunday)) }
        assertFailsWith<RuleViolation> { db.cancelOccurrences(mon.id, start, sunday) }
        db.cancelOccurrences(mon.id, start, d("2026-03-09"))
        val original = db.exceptionsOf(mon.id).single()
        db.editOccupancy(mon.id, EditScope.From(d("2026-03-06")), ScheduleChange(classroomId = room302.id))
        val after = db.occupanciesOf(id).single { it.startDate == d("2026-03-06") }
        assertTrue(db.exceptionsOf(mon.id).isEmpty())
        assertEquals(original.copy(occupancyId = after.id, startDate = after.startDate), db.exceptionsOf(after.id).single())

        db.cancelOccurrences(after.id, d("2026-03-10"), d("2026-03-16"))
        db.deleteOccupancy(after.id, EditScope.From(d("2026-03-16")))
        assertEquals(listOf(d("2026-03-09")), db.exceptionsOf(after.id).map { it.endDate })
    }

    @Test
    fun emptyLegacyExceptionDoesNotBlockAChangeOfTime() = withTempDb("legacy-delta.db") { file, url ->
        val ruleId = SqliteConnector.open(file).use { store ->
            store.insertSemester(semester.copy(id = SemesterId(0)))
            store.insertClassroom(room301.copy(id = ClassroomId(0)))
            val monday = rule(DayOfWeek.MONDAY, room301, "09:00", "11:00")
            val id = assertIs<SaveResult.Saved<RoomUsageId>>(store.createUsage(usage("월 수업"), listOf(monday))).value
            store.occupanciesOf(id).single().id
        }
        DriverManager.getConnection(url).use { c ->
            c.createStatement().use { it.executeUpdate("""
                INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date, new_start_time)
                VALUES (${ruleId.value}, 'MODIFY', '2026-03-03', '2026-03-08', '10:00')
            """.trimIndent()) }
        }
        SqliteConnector.open(file).use { store ->
            assertEquals(1, store.exceptionsOf(ruleId).size)
            val change = ScheduleChange(startTime = t("08:00"), endTime = t("10:00"))
            assertIs<SaveResult.Saved<Unit>>(store.editOccupancy(ruleId, EditScope.All, change))
            assertTrue(store.exceptionsOf(ruleId).isEmpty())
        }
    }

    @Test
    fun editFromDateSplitsRuleAndMovesExceptions() {
        val usageId = createDbClass()
        val mon = db.occupanciesOf(usageId).single { DayOfWeek.MONDAY in it.days }
        db.transaction {
            // 4/27~5/4는 302호로(분할 지점에 걸침), 5/18은 취소(분할 지점 이후)
            addException(RoomOccupancyDeltaEntity.modify(mon.id, d("2026-04-27"), d("2026-05-04"), newClassroomId = room302.id))
            cancelOccurrence(mon.id, d("2026-05-18"))
        }

        db.editOccupancy(mon.id, EditScope.From(d("2026-05-04")), ScheduleChange(startTime = t("10:00"), endTime = t("13:00")))

        val mondays = db.occupanciesOf(usageId).filter { DayOfWeek.MONDAY in it.days }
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
        val wed = db.occupanciesOf(usageId).single { DayOfWeek.WEDNESDAY in it.days }
        db.editOccupancy(wed.id, EditScope.All, ScheduleChange(startTime = t("13:00"), endTime = t("15:00")))
        assertTrue(db.effectiveOccupancies(room301.id, semester.regularStartDate, semester.regularEndDate)
            .filter { it.dayOfWeek == DayOfWeek.WEDNESDAY }.all { it.startTime == t("13:00") })

        // 302호 화요일 수업을 301호 월요일로 옮기면 중복 → 사유 없으면 되돌림
        val other = assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(usage("운영체제"), listOf(rule(DayOfWeek.TUESDAY, room302, "10:00", "11:00"))),
        ).value
        val tue = db.occupanciesOf(other).single()
        val change = ScheduleChange(days = setOf(DayOfWeek.MONDAY), classroomId = room301.id)
        assertIs<SaveResult.Conflicted>(db.editOccupancy(tue.id, EditScope.All, change))
        assertEquals(tue, db.findOccupancy(tue.id))
        assertIs<SaveResult.Saved<Unit>>(db.editOccupancy(tue.id, EditScope.All, change, suppressReason = "합반"))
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
                // 아래 값은 바꾸지 않는다.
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

        // 프로그램을 주지 않으면 그대로, 빈 집합이면 모두 뺀다.
        db.updateUsageInfo(after.copy(department = null, memo = null))
        assertEquals(setOf(office.id), db.requiredProgramIds(usageId))
        assertEquals(null, db.findUsage(usageId)!!.department)
        db.updateUsageInfo(after, programIds = emptySet())
        assertEquals(emptySet(), db.requiredProgramIds(usageId))

        assertFailsWith<IllegalArgumentException> { db.updateUsageInfo(usage("새 사용")) }
        assertFailsWith<NoSuchElementException> { db.updateUsageInfo(after.copy(id = RoomUsageId(999))) }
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
        assertFailsWith<RuleViolation> { db.confirmUsage(usageId) }
        assertFailsWith<NoSuchElementException> { db.confirmUsage(RoomUsageId(999)) }
    }

    @Test
    fun databaseRejectsInvalidRows() {
        val usageId = createDbClass()
        // 세부내역 기간이 장소사용 기간 밖(트리거)
        val error = assertFailsWith<SQLException> {
            db.createUsage(
                usage("특강", "2026-04-01", "2026-04-30"),
                listOf(rule(DayOfWeek.FRIDAY, room302, "09:00", "10:00", "2026-04-01", "2026-05-29")),
            )
        }
        assertTrue("within room_usage period" in error.message.orEmpty())
        assertIs<ConstraintViolation.OccupancyOutsideUsage>(error)
        assertEquals(1, db.usagesOf(semester.id).size)

        // 엔티티 단계 검증: 기간 안에 해당 요일이 없음 / 취소 예외에 변경값
        assertFailsWith<IllegalArgumentException> { rule(DayOfWeek.TUESDAY, room301, "09:00", "10:00", "2026-03-02", "2026-03-02") }
        assertFailsWith<IllegalArgumentException> {
            RoomOccupancyDeltaEntity(occupancyId = RoomOccupancyId(1), type = ExceptionType.CANCEL,
                startDate = d("2026-03-02"), endDate = d("2026-03-02"), newClassroomId = room302.id)
        }
        // FK: 존재하지 않는 강의실로는 바꿀 수 없다.
        assertFailsWith<ConstraintViolation.ForeignKey> {
            db.editOccupancy(db.occupanciesOf(usageId).first().id, EditScope.All, ScheduleChange(classroomId = ClassroomId(999)))
        }
    }

    @Test
    fun constraintViolationsAreTyped() {
        val usageId = createDbClass()
        // UNIQUE: 프로그램 이름은 대소문자 무시, 강의실은 (캠퍼스, 이름)
        val unique = assertFailsWith<ConstraintViolation.Unique> { db.insertProgram(ProgramEntity(name = "python")) }
        assertTrue("UNIQUE" in unique.message.orEmpty(), "원래 메시지를 그대로 가져야 합니다: ${unique.message}")
        assertIs<SQLException>(unique.cause)
        assertFailsWith<ConstraintViolation.Unique> { db.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 10)) }
        // FK(RESTRICT): 사용이 남은 학기·강의실은 지울 수 없다. SQLite에서는 이 경우가 SQLITE_CONSTRAINT_TRIGGER로 나온다.
        assertFailsWith<ConstraintViolation.ForeignKey> { db.deleteSemester(semester.id) }
        assertFailsWith<ConstraintViolation.ForeignKey> { db.deleteClassroom(room301.id) }
        // 트리거: 같은 세부내역의 예외 기간은 겹칠 수 없다.
        val rule = db.occupanciesOf(usageId).first()
        db.addException(RoomOccupancyDeltaEntity(occupancyId = rule.id, type = ExceptionType.CANCEL, startDate = d("2026-03-02"), endDate = d("2026-03-16")))
        val overlap = assertFailsWith<ConstraintViolation.ExceptionOverlap> {
            db.addException(RoomOccupancyDeltaEntity(occupancyId = rule.id, type = ExceptionType.CANCEL, startDate = d("2026-03-09"), endDate = d("2026-03-09")))
        }
        assertTrue("overlaps another exception" in overlap.message.orEmpty())
        // 그 밖의 트리거 오류는 SQLException 그대로
        val other = assertFailsWith<SQLException> {
            db.addException(RoomOccupancyDeltaEntity(occupancyId = rule.id, type = ExceptionType.CANCEL, startDate = d("2026-06-15"), endDate = d("2026-06-30")))
        }
        assertTrue(other !is ConstraintViolation, "분류하지 않는 오류: ${other.message}")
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
            // 다른 프로그램의 DB: user_version은 0이지만 테이블이 있다.
            DriverManager.getConnection(url).use { c -> c.createStatement().use { it.executeUpdate("CREATE TABLE notes (id INTEGER PRIMARY KEY, body TEXT)") } }

            assertFailsWith<IllegalStateException> { SqliteConnector.open(file) }
            assertEquals(listOf("notes"), objects())
        } finally {
            Files.deleteIfExists(file)
            dir.toFile().delete()
        }
    }

    // ---------------------------------------------------------------------
    //  이전 버전 DB 올리기. 옛 DB는 테스트 리소스의 스키마 3 사본(/db/schema_v3.sql)으로 만든다.
    // ---------------------------------------------------------------------

    /** [file]에 스키마 3 DB를 만들고 [setup]으로 데이터를 넣는다(외래 키는 꺼진 연결). */
    private fun createV3Database(file: Path, setup: Statement.() -> Unit = {}) {
        val schema = checkNotNull(javaClass.getResource("/db/schema_v3.sql")).readText()
        DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}").use { c ->
            c.createStatement().use { it.executeUpdate(schema); it.setup() }
        }
    }

    /** 임시 폴더의 [name] 파일 DB로 [block]을 실행하고 지운다. [block]에는 파일과 JDBC URL이 전달된다. */
    private fun withTempDb(name: String, block: (Path, String) -> Unit) {
        val dir = Files.createTempDirectory("pclectmng")
        val file = dir.resolve(name)
        try {
            block(file, "jdbc:sqlite:${file.toAbsolutePath()}")
        } finally {
            Files.deleteIfExists(file)
            dir.toFile().delete()
        }
    }

    private fun rows(url: String, sql: String): List<List<Any?>> = DriverManager.getConnection(url).use { c ->
        c.createStatement().use { st ->
            st.executeQuery(sql).use { rs -> buildList { while (rs.next()) add((1..rs.metaData.columnCount).map { rs.getObject(it) }) } }
        }
    }

    /** 날짜별 사용(예외 적용)과 중복 경고. 세부내역 id는 바뀔 수 있으므로 장소사용으로 적는다. */
    private fun schedule(url: String) = rows(
        url,
        """SELECT usage_id, occurrence_date, classroom_id, start_time, end_time, exception_id IS NOT NULL
             FROM v_effective_occupancy ORDER BY 1, 2, 3, 4, 5""",
    ) to rows(
        url,
        """SELECT classroom_id, occurrence_date, min(usage_id_1, usage_id_2), max(usage_id_1, usage_id_2), start_time_1, start_time_2
             FROM v_conflict ORDER BY 1, 2, 3, 4, 5, 6""",
    )

    @Test
    fun schemaVersion6DatabaseKeepsTheHolidayListThatWasBuiltIn() = withTempDb("v6.db") { file, url ->
        // 새 파일에는 공휴일이 없다.
        SqliteConnector.open(file).use {
            assertEquals(emptyList(), it.holidays())
            it.insertHoliday(HolidayEntity(d("2028-01-01"), "신정"))
            assertIs<ConstraintViolation.Unique>(assertFailsWith<SQLException> { it.insertHoliday(HolidayEntity(d("2028-01-01"), "임시공휴일")) })
        }
        assertFailsWith<SQLException> { DriverManager.getConnection(url).use { c -> c.createStatement().use { it.executeUpdate("INSERT INTO holiday VALUES ('2028-02-30', '없는 날짜')") } } }
        assertFailsWith<SQLException> { DriverManager.getConnection(url).use { c -> c.createStatement().use { it.executeUpdate("INSERT INTO holiday VALUES (NULL, '날짜 없음')") } } }

        // 스키마 6으로 되돌린다: holiday 테이블이 없고, 중복 무시 테이블과 뷰가 옛 이름(overlap_ignore·v_overlap)이며 user_version = 6.
        DriverManager.getConnection(url).use { c ->
            c.createStatement().use {
                it.executeUpdate(
                    """DROP TABLE holiday;
                       DROP VIEW v_conflict;
                       DROP VIEW v_duplicate;
                       DROP INDEX idx_suppress_duplicate_occupancy_second;
                       ALTER TABLE suppress_duplicate_occupancy RENAME TO overlap_ignore;
                       CREATE INDEX idx_overlap_ignore_second ON overlap_ignore (occupancy_id_2);
                       PRAGMA user_version = 6;""",
                )
            }
        }

        SqliteConnector.open(file).use { db ->
            val holidays = db.holidays()
            // 스키마 6까지 코드에 들어 있던 2026·2027년 목록(토·일요일과 겹치는 날 포함)
            assertEquals(mapOf(2026 to 22, 2027 to 24), holidays.groupingBy { it.holidayDate.year }.eachCount())
            assertEquals(holidays.sortedBy { it.holidayDate }, holidays)
            val names = holidays.associate { "${it.holidayDate}" to it.name }
            assertEquals("추석 연휴", names["2026-09-24"])
            assertEquals("대체공휴일(개천절)", names["2026-10-05"])
            assertEquals("대체공휴일(설날)", names["2027-02-09"])
            assertEquals("대체공휴일(노동절)", names["2027-05-03"])
            assertEquals("대체공휴일(기독탄신일)", names["2027-12-27"])
            // 옮긴 뒤에도 고칠 수 있다.
            db.deleteHoliday(d("2027-12-27"))
            assertFailsWith<MissingTargetException> { db.deleteHoliday(d("2027-12-27")) }
        }
        assertEquals(listOf(listOf<Any?>(SqliteConnector.SCHEMA_VERSION)), rows(url, "PRAGMA user_version"))
    }

    @Test
    fun migratedDatabaseKeepsItsNumbersAndStopsReusingThem() = withTempDb("v3-ids.db") { file, url ->
        createV3Database(file) {
            executeUpdate(
                """INSERT INTO semester VALUES (1, '2026-1', '2026-03-02', '2026-06-19', '2026-06-25', '2026-07-15', '2026-06-20', '2026-08-31');
                   INSERT INTO classroom VALUES (3, 'CAMPUS_1', '301', 40), (5, 'CAMPUS_1', '302', 30);
                   INSERT INTO room_usage (id, usage_type, semester_id, applied_on, headcount, usage_name, user_name, start_date, end_date)
                   VALUES (2, 'REGULAR_CLASS', 1, '2026-02-10', 30, '자료구조', '김교수', '2026-03-02', '2026-06-19'),
                          (9, 'REGULAR_CLASS', 1, '2026-02-10', 30, '운영체제', '이교수', '2026-03-02', '2026-06-19');
                   INSERT INTO room_occupancy VALUES
                       (4, 2, 2, '2026-03-02', '2026-06-19', 3, '10:30', '11:45'),
                       (7, 9, 2, '2026-03-02', '2026-06-19', 3, '11:00', '12:00');
                   INSERT INTO room_occupancy_delta (id, occupancy_id, exception_type, start_date, end_date, new_start_time, new_end_time, new_classroom_id)
                   VALUES (6, 4, 'MODIFY', '2026-04-21', '2026-04-21', NULL, NULL, 5);
                   INSERT INTO overlap_ignore VALUES (4, 7, '합반');""",
            )
        }
        val before = schedule(url)

        SqliteConnector.open(file).use { f ->
            // 번호와 내용은 그대로다.
            assertEquals(listOf(3L, 5L), f.classrooms().map { it.id.value })
            assertEquals(listOf(2L, 9L), f.usagesOf(SemesterId(1)).map { it.id.value })
            assertEquals(listOf(4L), f.occupanciesOf(RoomUsageId(2)).map { it.id.value })
            assertEquals(listOf(6L), f.exceptionsOf(RoomOccupancyId(4)).map { it.id.value })
            assertEquals(listOf(Triple(4L, 7L, "합반")), f.suppressDuplicateOccupancies().map { Triple(it.occupancyId1.value, it.occupancyId2.value, it.reason) })

            // 가장 큰 번호를 지워도 새 행이 그 번호를 이어받지 않는다.
            f.deleteUsage(RoomUsageId(9))
            val created = f.createUsage(
                usage("새 신청"), listOf(rule(DayOfWeek.FRIDAY, ClassroomEntity(id = ClassroomId(5), campus = Campus.CAMPUS_1, name = "302", capacity = 30), "09:00", "10:00")),
            )
            assertEquals(10L, assertIs<SaveResult.Saved<RoomUsageId>>(created).value.value)
            assertEquals(listOf(8L), f.occupanciesOf(RoomUsageId(10)).map { it.id.value })
            f.deleteClassroom(f.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "303", capacity = 10)).id)
            assertEquals(7L, f.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "304", capacity = 10)).id.value)
        }

        // 구조는 새로 만든 파일과 같다(테이블·색인·트리거·뷰의 이름).
        val objects = "SELECT type, name FROM sqlite_master WHERE name NOT LIKE 'sqlite_autoindex%' ORDER BY 1, 2"
        withTempDb("fresh.db") { fresh, freshUrl ->
            SqliteConnector.open(fresh).use { }
            assertEquals(rows(freshUrl, objects), rows(url, objects))
        }
        assertEquals(6, rows(url, "SELECT name FROM sqlite_master WHERE type = 'table' AND sql LIKE '%AUTOINCREMENT%'").size)
        assertEquals(listOf(listOf<Any?>("ok")), rows(url, "PRAGMA integrity_check"))
        assertEquals(emptyList(), rows(url, "PRAGMA foreign_key_check"))
        assertEquals(listOf(listOf<Any?>(SqliteConnector.SCHEMA_VERSION)), rows(url, "PRAGMA user_version"))
    }

    @Test
    fun schemaVersion1DatabaseIsMigrated() = withTempDb("v1.db") { file, url ->
        // 스키마 1처럼 만든다: 뷰 이름이 v_occurrence이고 user_version = 1.
        createV3Database(file) {
            executeUpdate(
                """INSERT INTO classroom (campus, name, capacity) VALUES ('CAMPUS_1', '301', 40);
                   DROP VIEW v_conflict; DROP VIEW v_effective_occupancy;
                   CREATE VIEW v_occurrence AS SELECT 1 AS x;
                   PRAGMA user_version = 1;""",
            )
        }

        SqliteConnector.open(file).use { assertEquals(listOf("301"), it.classrooms(Campus.CAMPUS_1).map { c -> c.name }) }

        assertEquals(listOf(listOf<Any?>(SqliteConnector.SCHEMA_VERSION)), rows(url, "PRAGMA user_version"))
        assertEquals(
            listOf(listOf<Any?>("v_conflict"), listOf("v_duplicate"), listOf("v_effective_occupancy")),
            rows(url, "SELECT name FROM sqlite_master WHERE type = 'view' ORDER BY name"),
        )
    }

    @Test
    fun schemaVersion2DatabaseGetsBlockTypeAndKeepsData() = withTempDb("v2.db") { file, url ->
        // 중복 무시 테이블은 스키마 10에서 overlap_ignore → suppress_duplicate_occupancy로 이름이 바뀌었다.
        fun snapshot(suppressTable: String = "suppress_duplicate_occupancy") = listOf(
            schedule(url),
            rows(url, "SELECT * FROM $suppressTable ORDER BY 1, 2"),
            rows(url, "SELECT * FROM room_usage_program ORDER BY 1, 2"),
            rows(url, "SELECT id, occupancy_id, exception_type, start_date, end_date, new_start_time, new_end_time, new_classroom_id FROM room_occupancy_delta ORDER BY 1"),
        )

        // 스키마 3 DB에 사용·세부내역·예외·필요한 프로그램·중복 무시를 넣는다.
        createV3Database(file) {
            executeUpdate(
                """INSERT INTO semester VALUES (1, '2026-1', '2026-03-02', '2026-06-19', '2026-06-25', '2026-07-15', '2026-06-20', '2026-08-31');
                   INSERT INTO classroom VALUES (1, 'CAMPUS_1', '301', 40);
                   INSERT INTO program VALUES (1, 'Python');
                   INSERT INTO room_usage (id, usage_type, semester_id, applied_on, headcount, usage_name, user_name, start_date, end_date)
                   VALUES (1, 'REGULAR_CLASS', 1, '2026-02-10', 30, '데이터베이스', '홍길동', '2026-03-02', '2026-06-19'),
                          (2, 'REGULAR_CLASS', 1, '2026-02-10', 30, '특강', '홍길동', '2026-03-02', '2026-06-19');
                   INSERT INTO room_usage_program VALUES (1, 1);
                   INSERT INTO room_occupancy VALUES (1, 1, 1, '2026-03-02', '2026-06-19', 1, '09:00', '12:00'),
                                                     (2, 2, 1, '2026-03-02', '2026-06-19', 1, '11:00', '13:00');
                   INSERT INTO overlap_ignore VALUES (1, 2, '합반');
                   INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date) VALUES (1, 'CANCEL', '2026-03-09', '2026-03-09');""",
            )
        }
        val before = snapshot("overlap_ignore")
        // 스키마 2로 되돌린다: room_usage의 CHECK에서 'BLOCK'을 빼고 user_version = 2.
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
            val sem = f.semesters().single()
            val room = f.classrooms().single()
            val block = assertIs<SaveResult.Saved<RoomUsageId>>(
                f.createUsage(
                    usage("[대여불가] 입학시험", start = "2026-03-02", end = "2026-03-02", type = UsageType.BLOCK).copy(semesterId = sem.id),
                    listOf(rule(DayOfWeek.MONDAY, room, "13:00", "22:00", start = "2026-03-02", end = "2026-03-02")),
                ),
            ).value
            assertEquals(UsageType.BLOCK, f.effectiveOccupancies(room.id, d("2026-03-02"), d("2026-03-02")).last().usageType)
            // 외래 키가 다시 켜졌다: 없는 사용을 가리키는 세부내역은 거부된다.
            assertFailsWith<SQLException> {
                f.createUsage(usage("없는 학기").copy(semesterId = SemesterId(999)), listOf(rule(DayOfWeek.TUESDAY, room, "09:00", "10:00")))
            }
            assertFailsWith<RuleViolation> { f.cancelUsage(block) }
            assertEquals(UsageType.BLOCK, f.findUsage(block)?.usageType)
            f.deleteUsage(block)
        }
        assertEquals(before, snapshot(), "올린 뒤에도 사용·예외·중복 무시·프로그램이 그대로여야 합니다")
        assertEquals(listOf(listOf<Any?>(SqliteConnector.SCHEMA_VERSION)), rows(url, "PRAGMA user_version"))
        assertEquals(listOf(listOf<Any?>("ok")), rows(url, "PRAGMA integrity_check"))
    }

    @Test
    fun schemaVersion3DatabaseMergesWeekdaysOfTheSameSchedule() = withTempDb("v3.db") { file, url ->
        // 옛 행: 한 행 = 한 요일(day_of_week 1=월 … 7=일)
        createV3Database(file) {
            executeUpdate(
                """INSERT INTO semester VALUES (1, '2026-1', '2026-03-02', '2026-06-19', '2026-06-25', '2026-07-15', '2026-06-20', '2026-08-31');
                   INSERT INTO classroom VALUES (1, 'CAMPUS_1', '301', 40), (2, 'CAMPUS_1', '302', 30);
                   INSERT INTO room_usage (id, usage_type, semester_id, applied_on, headcount, usage_name, user_name, start_date, end_date)
                   VALUES (1, 'REGULAR_CLASS', 1, '2026-02-10', 30, '자료구조', '김교수', '2026-03-02', '2026-06-19'),
                          (2, 'REGULAR_CLASS', 1, '2026-02-10', 30, '운영체제', '이교수', '2026-03-02', '2026-06-19'),
                          (3, 'REGULAR_CLASS', 1, '2026-02-10', 30, '웹프로그래밍', '박교수', '2026-03-02', '2026-06-19'),
                          (4, 'NON_REGULAR_CLASS', 1, '2026-02-10', 30, '특강', '최교수', '2026-03-02', '2026-06-19'),
                          (5, 'REGULAR_CLASS', 1, '2026-02-10', 30, '알고리즘', '정교수', '2026-03-02', '2026-06-19'),
                          (6, 'REGULAR_CLASS', 1, '2026-02-10', 30, '중복 입력', '한교수', '2026-03-02', '2026-06-19');
                   INSERT INTO room_occupancy VALUES
                       -- 1) 화·목 같은 시간 → 모은다. 요일마다 걸린 변경·취소는 모은 행으로 옮긴다.
                       (1, 1, 2, '2026-03-02', '2026-06-19', 1, '10:30', '11:45'),
                       (2, 1, 4, '2026-03-02', '2026-06-19', 1, '10:30', '11:45'),
                       -- 2) 1) 과 화·목 모두 겹치고 두 쌍 다 무시 → 모으고 무시도 한 쌍으로
                       (3, 2, 2, '2026-03-02', '2026-06-19', 1, '10:00', '11:00'),
                       (4, 2, 4, '2026-03-02', '2026-06-19', 1, '10:00', '11:00'),
                       -- 3) 월·수 겹침 중 월요일 쌍만 무시 → 모으면 수요일 중복이 가려지므로 둘 다 그대로
                       (5, 3, 1, '2026-03-02', '2026-06-19', 2, '13:00', '15:00'),
                       (6, 3, 3, '2026-03-02', '2026-06-19', 2, '13:00', '15:00'),
                       (7, 4, 1, '2026-03-02', '2026-06-19', 2, '14:00', '15:00'),
                       (8, 4, 3, '2026-03-02', '2026-06-19', 2, '14:00', '15:00'),
                       -- 4) 월요일 행의 기간 변경(4/6~4/17)에 금요일이 들어 있음 → 그대로
                       (9, 5, 1, '2026-03-02', '2026-06-19', 1, '16:00', '18:00'),
                       (10, 5, 5, '2026-03-02', '2026-06-19', 1, '16:00', '18:00'),
                       -- 5) 같은 요일이 두 번 → 그대로
                       (11, 6, 2, '2026-03-02', '2026-06-19', 2, '18:00', '19:00'),
                       (12, 6, 2, '2026-03-02', '2026-06-19', 2, '18:00', '19:00');
                   INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date, new_start_time, new_end_time, new_classroom_id) VALUES
                       (1, 'MODIFY', '2026-04-21', '2026-04-21', NULL, NULL, 2),
                       (2, 'CANCEL', '2026-04-23', '2026-04-23', NULL, NULL, NULL),
                       (9, 'MODIFY', '2026-04-06', '2026-04-17', '15:00', NULL, NULL);
                   INSERT INTO overlap_ignore VALUES (1, 3, '합반'), (2, 4, '합반'), (5, 7, '월요일만 공동 진행');""",
            )
        }
        val before = schedule(url)

        SqliteConnector.open(file).use { f ->
            fun rules(usage: Long) = f.occupanciesOf(RoomUsageId(usage)).map { it.id.value to it.days }
            val tueThu = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
            assertEquals(listOf(1L to tueThu), rules(1))
            assertEquals(listOf(3L to tueThu), rules(2))
            assertEquals(listOf(5L to setOf(DayOfWeek.MONDAY), 6L to setOf(DayOfWeek.WEDNESDAY)), rules(3))
            assertEquals(listOf(7L to setOf(DayOfWeek.MONDAY), 8L to setOf(DayOfWeek.WEDNESDAY)), rules(4))
            assertEquals(listOf(9L to setOf(DayOfWeek.MONDAY), 10L to setOf(DayOfWeek.FRIDAY)), rules(5))
            assertEquals(listOf(11L to setOf(DayOfWeek.TUESDAY), 12L to setOf(DayOfWeek.TUESDAY)), rules(6))

            assertEquals(listOf(d("2026-04-21"), d("2026-04-23")), f.exceptionsOf(RoomOccupancyId(1)).map { it.startDate })
            assertEquals(
                listOf(Triple(1L, 3L, "합반"), Triple(5L, 7L, "월요일만 공동 진행")),
                f.suppressDuplicateOccupancies().map { Triple(it.occupancyId1.value, it.occupancyId2.value, it.reason) },
            )
            // 모은 규칙도 여느 규칙처럼 하루만 취소하고 되돌릴 수 있다.
            f.cancelOccurrence(RoomOccupancyId(1), d("2026-03-05"))
            assertIs<SaveResult.Conflicted>(f.restoreOccurrence(RoomOccupancyId(1), d("2026-03-05")))
            assertIs<SaveResult.Saved<Unit>>(f.restoreOccurrence(RoomOccupancyId(1), d("2026-03-05"), "합반"))
        }

        assertEquals(before, schedule(url), "날짜별 사용과 중복 경고는 올리기 전과 같아야 합니다")
        assertEquals(listOf(listOf<Any?>("0101000")), rows(url, "SELECT days FROM room_occupancy WHERE id = 1"))
        assertEquals(listOf(listOf<Any?>("ok")), rows(url, "PRAGMA integrity_check"))
        assertEquals(emptyList(), rows(url, "PRAGMA foreign_key_check"))
        assertEquals(listOf(listOf<Any?>(SqliteConnector.SCHEMA_VERSION)), rows(url, "PRAGMA user_version"))
    }

    @Test
    fun databaseRejectsInvalidWeekdays() = withTempDb("days.db") { file, url ->
        SqliteConnector.open(file).use { f ->
            val sem = f.insertSemester(semester.copy(id = SemesterId(0)))
            val room = f.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40))
            f.createUsage(usage("자료구조").copy(semesterId = sem.id), listOf(rule(DayOfWeek.MONDAY, room, "09:00", "10:00")))
        }
        fun insert(days: String, start: String = "2026-03-02", end: String = "2026-06-19") = DriverManager.getConnection(url).use { c ->
            c.createStatement().use {
                it.executeUpdate(
                    "INSERT INTO room_occupancy (usage_id, days, start_date, end_date, classroom_id, start_time, end_time) " +
                        "VALUES (1, '$days', '$start', '$end', 1, '11:00', '12:00')",
                )
            }
        }
        insert("0101000")
        insert("0010000", "2026-03-04", "2026-03-04") // 3/4는 수요일
        listOf("0000000", "010100", "01010000", "0102000").forEach { assertFailsWith<SQLException>(it) { insert(it) } }
        // 3/2(월)~3/3(화)에는 수요일이 없다.
        assertFailsWith<SQLException> { insert("0010000", "2026-03-02", "2026-03-03") }
    }

    @Test
    fun ruleWithSeveralWeekdays() {
        val tueThu = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
        val usageId = assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(usage("자료구조"), listOf(rule(tueThu, room301, "12:00", "13:15"))),
        ).value
        val rule = db.occupanciesOf(usageId).single()
        assertEquals(tueThu, rule.days)
        assertEquals(listOf(d("2026-03-03"), d("2026-03-05")), db.weekEffectiveOccupancies(room301.id, d("2026-03-04")).map { it.date })
        assertEquals(32, rule.occurrenceDates().count())
        assertEquals(32, db.effectiveOccupancies(room301.id, semester.regularStartDate, semester.regularEndDate).size)

        // 하루만 취소·변경하면 그 날짜에만 걸린다.
        db.cancelOccurrence(rule.id, d("2026-03-05"))
        db.editOccupancy(rule.id, EditScope.OnlyDate(d("2026-03-10")), ScheduleChange(classroomId = room302.id))
        assertEquals(listOf(d("2026-03-03")), db.weekEffectiveOccupancies(room301.id, d("2026-03-04")).map { it.date })
        assertEquals(listOf(d("2026-03-12")), db.weekEffectiveOccupancies(room301.id, d("2026-03-11")).map { it.date })
        assertEquals(listOf(d("2026-03-10")), db.weekEffectiveOccupancies(room302.id, d("2026-03-11")).map { it.date })

        // 3/16부터 월·수·금으로: 규칙이 둘로 나뉜다.
        val mwf = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        db.editOccupancy(rule.id, EditScope.From(d("2026-03-16")), ScheduleChange(days = mwf))
        val (before, after) = db.occupanciesOf(usageId)
        assertEquals(tueThu to d("2026-03-15"), before.days to before.endDate)
        assertEquals(mwf to d("2026-03-16"), after.days to after.startDate)
        assertEquals(listOf(d("2026-03-16"), d("2026-03-18"), d("2026-03-20")), db.weekEffectiveOccupancies(room301.id, d("2026-03-16")).map { it.date })

        // 하루치 변경으로는 요일을 옮길 수 없고, 기간에 없는 요일 묶음은 만들 수 없다.
        assertFailsWith<IllegalArgumentException> {
            db.editOccupancy(after.id, EditScope.OnlyDate(d("2026-03-16")), ScheduleChange(days = setOf(DayOfWeek.TUESDAY)))
        }
        assertFailsWith<IllegalArgumentException> { rule(tueThu, room301, "09:00", "10:00", "2026-03-02", "2026-03-02") }
        assertFailsWith<IllegalArgumentException> { rule(emptySet(), room301, "09:00", "10:00") }
    }

    @Test
    fun deleteFromTruncatesAllWeekdaysAndKeepsOtherRooms() {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(usage("반복"), listOf(
            rule(days, room301, "09:00", "11:00"), rule(days, room302, "09:00", "11:00")
        ))).value
        val a = db.occupanciesOf(id).first { it.classroomId == room301.id }
        db.addException(RoomOccupancyDeltaEntity.modify(a.id, d("2026-03-09"), d("2026-03-23"), newEndTime = t("10:00")))
        db.cancelOccurrence(a.id, d("2026-04-01"))
        db.deleteOccupancy(a.id, EditScope.From(d("2026-03-16")))
        assertEquals(d("2026-03-15"), db.findOccupancy(a.id)!!.endDate)
        assertEquals(d("2026-03-15"), db.exceptionsOf(a.id).single().endDate)
        assertEquals(0, db.weekEffectiveOccupancies(room301.id, d("2026-03-16")).size)
        assertEquals(2, db.weekEffectiveOccupancies(room302.id, d("2026-03-16")).size)
        db.deleteOccupancy(a.id, EditScope.All)
        assertEquals(1, db.occupanciesOf(id).size)
        db.deleteOccupancy(db.occupanciesOf(id).single().id, EditScope.All)
        assertEquals(null, db.findUsage(id))
    }

    @Test
    fun reopeningRemovesTheOldSingleChangeRestriction() = withTempDb("combined.db") { file, url ->
        SqliteConnector.open(file).close()
        DriverManager.getConnection(url).use { c ->
            c.createStatement().use { it.executeUpdate("""
                CREATE TRIGGER trg_delta_change_kind_insert BEFORE INSERT ON room_occupancy_delta
                BEGIN SELECT RAISE(ABORT, 'change room or time, not both'); END;
            """.trimIndent()) }
        }
        SqliteConnector.open(file).close()
        assertTrue(rows(url, "SELECT name FROM sqlite_master WHERE name = 'trg_delta_change_kind_insert'").isEmpty())
    }

    @Test
    fun movingOneDateDoesNotSilentlyRestoreAnOccupiedRoom() {
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(usage("A"), listOf(rule(DayOfWeek.MONDAY,room301,"09:00","11:00")))).value
        val r = db.occupanciesOf(id).single()
        val date = d("2026-03-09")
        db.editOccupancy(r.id, EditScope.OnlyDate(date), ScheduleChange(classroomId=room302.id, reason="공사"))
        assertEquals("공사", db.exceptionsOf(r.id).single().reason)
        val b = rule(DayOfWeek.MONDAY, room301, "09:00","10:00","2026-03-09","2026-03-09")
        assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(usage("B"), listOf(b)))
        assertIs<SaveResult.Conflicted>(db.restoreOccurrence(r.id,date))
        assertEquals("공사", db.exceptionsOf(r.id).single().reason)
        assertEquals(r.id, db.effectiveOccupancies(room302.id,date,date).single().occupancyId)
        assertIs<SaveResult.Saved<Unit>>(db.editOccupancy(r.id, EditScope.OnlyDate(date),
            ScheduleChange(classroomId = room302.id, endTime = t("10:30"))))
        assertEquals(t("10:30"), db.effectiveOccupancies(room302.id, date, date).single().endTime)
        assertEquals(emptyList(),db.conflicts())
    }

    @Test
    fun blockDeletionNeverLeavesCancellationRecords() {
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(usage("금지",type=UsageType.BLOCK),
            listOf(rule(DayOfWeek.MONDAY,room301,"08:00","18:00")))).value
        val a = db.occupanciesOf(id).single()
        assertFailsWith<IllegalArgumentException> { db.cancelOccurrence(a.id, d("2026-03-09")) }
        assertFailsWith<IllegalArgumentException> { db.addException(RoomOccupancyDeltaEntity.cancel(a.id, d("2026-03-09"))) }
        db.deleteOccupancy(a.id,EditScope.OnlyDate(d("2026-03-09")))
        assertEquals(emptyList(),db.allExceptions())
        assertEquals(0,db.weekEffectiveOccupancies(room301.id,d("2026-03-09")).size)
        assertEquals(1,db.weekEffectiveOccupancies(room301.id,d("2026-03-16")).size)
        // 취소 요청으로는 지워지지 않는다. 대여불가는 삭제 요청으로만 없앤다.
        assertFailsWith<RuleViolation> { db.cancelUsage(id) }
        assertEquals(UsageType.BLOCK, db.findUsage(id)?.usageType)
        db.deleteUsage(id)
        assertEquals(null,db.findUsage(id))
    }

    private class Undo : RuntimeException()

    /** [block]을 트랜잭션 안에서 해 보고 결과만 남긴 채 바꾼 것을 모두 되돌린다. */
    private fun <T> tryAndUndo(block: () -> T): T {
        var result: T? = null
        try {
            db.transaction { result = block(); throw Undo() }
        } catch (_: Undo) {
        }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** 삭제 전 경고(신청까지 지워지는지)가 모든 일정과 범위에서 실제 삭제 결과와 같다. */
    @Test
    fun deleteWarningMatchesWhatDeleteDoes() {
        val monWed = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        val cases = listOf(
            usage("반복 하나") to listOf(rule(monWed, room301, "09:00", "10:00", "2026-03-02", "2026-03-18")),
            usage("한 번", type = UsageType.EXAM_RENTAL) to listOf(rule(DayOfWeek.WEDNESDAY, room301, "11:00", "12:00", "2026-03-04", "2026-03-04")),
            usage("[대여불가] 공사", type = UsageType.BLOCK) to listOf(rule(DayOfWeek.MONDAY, room301, "13:00", "14:00", "2026-03-02", "2026-03-16")),
            usage("일정 둘") to listOf(
                rule(DayOfWeek.TUESDAY, room302, "09:00", "10:00", "2026-03-03", "2026-03-17"),
                rule(DayOfWeek.THURSDAY, room302, "09:00", "10:00", "2026-03-05", "2026-03-05"),
            ),
        )
        var checked = 0
        for ((u, rules) in cases) {
            val usageId = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(u, rules)).value
            for (r in db.occupanciesOf(usageId)) {
                val dates = r.occurrenceDates().toList()
                val scopes = dates.map { EditScope.OnlyDate(it) } + dates.map { EditScope.From(it) } +
                    EditScope.From(d("2026-03-01")) + EditScope.All
                for (scope in scopes) {
                    val warned = db.deleteOccupancyRemovesUsage(r.id, scope)
                    val removed = tryAndUndo { db.deleteOccupancy(r.id, scope); db.findUsage(usageId) == null }
                    assertEquals(removed, warned, "${u.usageName} $scope")
                    checked++
                }
            }
            assertEquals(rules.size, db.occupanciesOf(usageId).size, "${u.usageName}: 해 본 삭제는 모두 되돌려져야 함")
        }
        assertTrue(checked > 30)
    }

    /**
     * 일정 수정 뒤 바뀐 일정 값을 따르는 날짜별 변경이, 저장 전 검사에서 쓰는 [RuleEdit.followingParts]의 예측과 같다.
     * 모든 범위와 적용 시작일, 일시 변경 통일·그날 변경 걷기의 모든 조합에서 비교한다.
     */
    @Test
    fun scheduleEditMovesDateChangesAsPredicted() {
        val usageId = assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(usage("월 수업"), listOf(rule(DayOfWeek.MONDAY, room301, "09:00", "12:00", "2026-03-02", "2026-04-27"))),
        ).value
        val r = db.occupanciesOf(usageId).single()
        db.addException(RoomOccupancyDeltaEntity.modify(r.id, d("2026-03-09"), newEndTime = t("11:00")))
        db.addException(RoomOccupancyDeltaEntity.modify(r.id, d("2026-03-23"), d("2026-04-06"), newEndTime = t("10:30")))
        db.cancelOccurrence(r.id, d("2026-04-20"))
        val deltas = db.exceptionsOf(r.id)
        val froms = r.occurrenceDates().toList() + d("2026-03-03") + d("2026-03-24")
        val scopes = listOf(EditScope.All, EditScope.OnlyDate(d("2026-03-16"))) + froms.map { EditScope.From(it) }
        var checked = 0
        for (scope in scopes) for (align in listOf(false, true)) for (reset in listOf(false, true)) {
            // 저장할 때와 같이 휴강한 날은 걷을 변경이 있는 사용일로 보지 않는다.
            val held = { day: LocalDate -> r.occursOn(day) && deltas.none { it.type == ExceptionType.CANCEL && day >= it.startDate && day <= it.endDate } }
            val plan = ruleEditOf(scope, r.firstOccurrence, held, align, reset)
            val predicted = deltas.flatMap { x ->
                plan.followingParts(x.startDate..x.endDate, x.type).map { Triple(x.type, it.start, it.endInclusive) }
            }.toSet()
            val actual = tryAndUndo {
                val change = if (scope is EditScope.OnlyDate) ScheduleChange(classroomId = room302.id) else ScheduleChange(startTime = t("08:00"))
                assertIs<SaveResult.Saved<Unit>>(db.editOccupancy(r.id, scope, change, alignModified = align, resetFirst = reset))
                // 하루만 수정은 일정의 값이 그대로이므로 새 값을 따르는 규칙이 없다.
                db.occupanciesOf(usageId).filter { it.startTime == t("08:00") }
                    .flatMap { db.exceptionsOf(it.id) }.map { Triple(it.type, it.startDate, it.endDate) }.toSet()
            }
            assertEquals(predicted, actual, "$scope align=$align reset=$reset")
            checked++
        }
        assertEquals(scopes.size * 4, checked)
        assertEquals(deltas, db.exceptionsOf(r.id), "해 본 수정은 모두 되돌려져야 함")
    }

    /** 지울 사용일이 없는 범위는 경고와 삭제에서 같은 문장으로 거절된다. */
    @Test
    fun deleteWarningRefusesLikeDelete() {
        val usageId = createDbClass()
        val monday = db.occupanciesOf(usageId).first()
        for (scope in listOf(EditScope.OnlyDate(d("2026-03-03")), EditScope.From(d("2026-06-20")))) {
            val warned = assertFailsWith<RuleViolation> { db.deleteOccupancyRemovesUsage(monday.id, scope) }
            val deleted = assertFailsWith<RuleViolation> { db.deleteOccupancy(monday.id, scope) }
            assertEquals(deleted.message, warned.message)
        }
    }

    @Test
    fun previewAndSaveCheckEveryOccurrenceAndAdjacentTimes() {
        createDbClass()
        val duplicate = rule(DayOfWeek.MONDAY, room301, "11:55", "12:10")
        val preview = db.previewUsageConflicts(usage("미리보기"), listOf(duplicate))
        assertEquals(16, preview.size)
        assertEquals(1, db.usagesOf(semester.id).size)
        val conflict = assertIs<SaveResult.Conflicted>(db.createUsage(usage("실제"), listOf(duplicate)))
        assertEquals(preview.map { it.date }.sorted(), conflict.conflicts.map { it.date }.sorted())
        val adjacent = rule(DayOfWeek.MONDAY, room301, "12:00", "13:00")
        assertTrue(db.previewUsageConflicts(usage("연속"), listOf(adjacent)).isEmpty())
        assertEquals(1, db.usagesOf(semester.id).size)
        assertIs<SaveResult.Saved<*>>(db.createUsage(usage("연속"), listOf(adjacent)))
    }

    @Test
    fun replaceUsagePreviewAndLateFailureRollBackMetadataProgramsRulesAndExceptions() {
        val id = createDbClass()
        val original = db.findUsage(id)!!
        val rules = db.occupanciesOf(id)
        val first = rules.first()
        db.editOccupancy(first.id, EditScope.OnlyDate(first.firstOccurrence), ScheduleChange(classroomId = room302.id))
        val exceptions = db.allExceptions()
        val updated = original.copy(usageName = "수정", memo = "메모")
        val newRules = rules.map { it.copy(endTime = t("11:00")) }
        assertTrue(db.previewReplacement(updated, newRules, emptySet()).isEmpty())
        assertEquals(original, db.findUsage(id))
        assertFailsWith<SQLException> {
            db.replaceUsage(updated, newRules + rules.last().copy(id = RoomOccupancyId(0), classroomId = ClassroomId(999)), emptySet())
        }
        assertEquals(original, db.findUsage(id))
        assertEquals(rules, db.occupanciesOf(id))
        assertEquals(setOf(python.id), db.requiredProgramIds(id))
        assertEquals(exceptions, db.allExceptions())
        assertIs<SaveResult.Saved<*>>(db.replaceUsage(updated, newRules, emptySet()))
        assertEquals(updated, db.findUsage(id))
        assertEquals(newRules, db.occupanciesOf(id))
        assertEquals(exceptions, db.allExceptions())
        assertTrue(db.requiredProgramIds(id).isEmpty())
    }

    @Test
    fun suppressedPairStillWarnsOnNewTimeAndKeepsOriginalApproval() {
        createDbClass()
        val exam = rule(DayOfWeek.MONDAY, room301, "11:00", "13:00")
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(
            usage("시험"), listOf(exam), suppressReason = "합반"
        )).value
        val rule = db.occupanciesOf(id).single()
        val date = d("2026-04-06")
        val result = db.editOccupancy(rule.id, EditScope.OnlyDate(date), ScheduleChange(startTime = t("10:15")))
        assertEquals(date, assertIs<SaveResult.Conflicted>(result).conflicts.single().date)
        assertEquals("합반", db.suppressDuplicateOccupancies().single().reason)
        assertTrue(db.exceptionsOf(rule.id).isEmpty())
        db.suppressDuplicate(db.suppressDuplicateOccupancies().single().copy(reason = "공동 시험"))
        assertEquals("공동 시험", db.suppressDuplicateOccupancies().single().reason)
    }

    @Test
    fun cannotSaveVacationOverlappingSeasonalTerm() {
        assertFailsWith<IllegalArgumentException> {
            db.updateSemester(semester.copy(vacationStartDate = semester.seasonalEndDate))
        }
        assertEquals(semester, db.findSemester(semester.id))
    }

    @Test
    fun cancelingUsageRemovesOnlyItsSuppressDuplicates() {
        createDbClass()
        val exam = assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(usage("시험"), listOf(rule(DayOfWeek.MONDAY, room301, "11:00", "13:00")), suppressReason = "합반"),
        ).value
        assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(usage("특강"), listOf(rule(DayOfWeek.WEDNESDAY, room301, "11:00", "13:00")), suppressReason = "공동 진행"),
        )
        assertEquals(listOf("합반", "공동 진행"), db.suppressDuplicateOccupancies().map { it.reason })

        db.cancelUsage(exam)
        // 취소한 신청의 무시 기록만 지워지고, 일정과 다른 쌍의 무시 기록은 남는다.
        assertEquals(listOf("공동 진행"), db.suppressDuplicateOccupancies().map { it.reason })
        assertEquals(1, db.occupanciesOf(exam).size)
        assertEquals(emptyList(), db.conflicts())
    }

    @Test
    fun deletingOneDayOfBlockKeepsItsDuplicatesSuppressed() {
        createDbClass()
        // 월요일 3/2·3/9·3/16·3/23·3/30, 수업(09:00~12:00)과 매번 겹친다.
        val block = assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(
                usage("[대여불가] 공사", "2026-03-02", "2026-03-30", UsageType.BLOCK),
                listOf(rule(DayOfWeek.MONDAY, room301, "11:00", "13:00", "2026-03-02", "2026-03-30")),
                suppressReason = "공사 중 수업 진행",
            ),
        ).value
        // 3/2 하루만 대여불가와 겹치는 시험
        assertIs<SaveResult.Saved<RoomUsageId>>(
            db.createUsage(
                usage("시험", "2026-03-02", "2026-03-02", UsageType.EXAM_RENTAL),
                listOf(rule(DayOfWeek.MONDAY, room301, "12:00", "14:00", "2026-03-02", "2026-03-02")),
                suppressReason = "시험 감독",
            ),
        )
        val first = db.occupanciesOf(block).single()
        assertEquals(listOf("공사 중 수업 진행", "시험 감독"), db.suppressDuplicateOccupancies().map { it.reason })

        // 가운데 날짜 삭제: 규칙이 둘로 나뉘고, 뒤쪽 규칙에는 여전히 겹치는 수업과의 무시 기록만 이어진다.
        db.deleteOccupancy(first.id, EditScope.OnlyDate(d("2026-03-16")))
        val later = db.occupanciesOf(block).single { it.id != first.id }
        assertEquals(emptyList(), db.conflicts())
        assertEquals(listOf("공사 중 수업 진행", "공사 중 수업 진행", "시험 감독"), db.suppressDuplicateOccupancies().map { it.reason }.sorted())
        assertEquals(listOf("공사 중 수업 진행"), db.suppressDuplicateOccupancies().filter { later.id in listOf(it.occupancyId1, it.occupancyId2) }.map { it.reason })

        // 첫 날짜 삭제: 앞쪽 규칙은 지워지고 3/9만 남은 새 규칙에 수업과의 무시 기록이 이어진다.
        db.deleteOccupancy(first.id, EditScope.OnlyDate(d("2026-03-02")))
        assertEquals(null, db.findOccupancy(first.id))
        assertEquals(emptyList(), db.conflicts())
        assertEquals(listOf("공사 중 수업 진행", "공사 중 수업 진행"), db.suppressDuplicateOccupancies().map { it.reason })
    }

    @Test
    fun sameDateWithSeveralRoomsAndBackToBackTimes() {
        val day = "2026-04-06"
        fun once(room: ClassroomEntity, from: String, to: String) =
            rule(DayOfWeek.MONDAY, room, from, to, day, day)
        val rules = listOf(once(room301, "09:00", "10:00"), once(room301, "10:00", "11:00"), once(room302, "09:00", "10:00"))
        val u = usage("실습", day, day)
        assertEquals(2, db.previewUsageConflicts(u, rules + once(room301, "09:30", "10:30")).size)
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(db.createUsage(u, rules)).value
        assertEquals(3, db.occupanciesOf(id).size)
        val target = db.occupanciesOf(id).first { it.classroomId == room302.id }
        assertIs<SaveResult.Conflicted>(db.editOccupancy(target.id, EditScope.OnlyDate(d(day)), ScheduleChange(classroomId = room301.id)))
        assertEquals(1, db.effectiveOccupancies(room302.id, d(day), d(day)).size)
        db.deleteOccupancy(target.id, EditScope.OnlyDate(d(day)))
        assertEquals(null, db.findOccupancy(target.id))
        assertEquals(2, db.occupanciesOf(id).size)
    }
}
