package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.service.OccupyService
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** 업무일지에서 옮긴 예약과 변경([Semester2026_2WorkLog])이 시간표에 그대로 나타나는지 확인한다. */
class Semester2026_2WorkLogTest {
    private val db = OccupyService.openInMemory()
    private val base = Semester2026_2.load(db)
    private val before = db.conflicts().toSet()
    private val report = Semester2026_2WorkLog.load(db, base)

    @AfterTest
    fun tearDown() = db.close()

    private fun on(room: String, day: String) =
        db.effectiveOccupancies(db.classrooms().single { it.name == room }.id, date(day), date(day))
            .map { "${it.usageName} ${it.startTime}-${it.endTime}" }.sorted()

    private fun has(room: String, day: String, name: String) = on(room, day).count { it.startsWith(name) }

    @Test
    fun bookingsAreAdded() {
        assertEquals(emptyList(), report.unexpected.map { it.first.name })
        assertEquals(Semester2026_2WorkLog.BOOKINGS.size, report.created.size)
        assertEquals(listOf("약대 모의고사 08:00-18:00"), on(Semester2026_2.C113A, "2026-12-24"))
        listOf("2027-01-27", "2027-01-28").forEach { assertEquals(listOf("직원인사팀 13:00-17:00"), on(Semester2026_2.M103, it), it) }
        listOf("2027-01-04", "2027-01-05").forEach { assertEquals(listOf("미래교육원 교학팀 09:00-17:00"), on(Semester2026_2.C113B, it), it) }
        assertEquals(listOf("사회복지학과 13:00-19:00"), on(Semester2026_2.J201, "2027-01-09"))
    }

    @Test
    fun classesMoveOnTheDaysInTheLog() {
        with(Semester2026_2WorkLog) {
            assertEquals(listOf(1, 1, 1), listOf(has(Semester2026_2.C112, "2026-10-02", HANKUKHWA), has(Semester2026_2.M105, "2026-10-02", CRAFT_CAD),
                has(Semester2026_2.M103, "2026-10-02", "화학공장설계 보충수업")))
            assertEquals(listOf(1, 0), listOf("2026-10-09", "2026-10-16").map { has(Semester2026_2.P203, it, CRAFT_CAD) })
            assertEquals(listOf(0, 1, 1), listOf("2026-10-09", "2026-10-16", "2026-12-18").map { has(Semester2026_2.M105, it, CRAFT_CAD) })
        }
        val fusion = "청년취업사관학교 AI 융합과정"
        assertEquals(listOf(0, 1), listOf(Semester2026_2.C113A, Semester2026_2.C113B).map { has(it, "2026-12-01", fusion) })
        assertEquals(1, has(Semester2026_2.C113A, "2026-12-03", fusion))
    }

    @Test
    fun winterRoomsReplaceTheOldOnes() {
        fun rooms(day: String) = db.effectiveOccupanciesBetween(date(day), date(day)).filter { it.usageName.startsWith("청년취업사관학교 ") }
            .map { u -> u.usageName.removePrefix("청년취업사관학교 ") to db.classrooms().single { it.id == u.classroomId }.name }.toSet()
        val winter = setOf("AI 핵심과정" to Semester2026_2.S217, "대학특성화분야 과정" to Semester2026_2.M104, "AI 융합과정" to Semester2026_2.M105)
        listOf("2026-12-22", "2026-12-24", "2027-02-03").forEach { assertEquals(winter, rooms(it), it) }
        assertEquals(emptySet(), rooms("2027-02-04"))
    }

    @Test
    fun newConflictsAreOnlyTheKnownOnes() {
        val usages = db.allUsages().associateBy { it.id }
        fun text(c: com.example.pclectmng.occupy.DTO.ConflictDTO) =
            "${c.date} " + listOf(c.usageId1, c.usageId2).map { usages.getValue(it).usageName }.sorted().joinToString(" × ")
        val old = before.map(::text).toSet()
        assertEquals(
            listOf(
                "2026-10-16 ${Semester2026_2WorkLog.CRAFT_CAD} × 스노우챗 활용교육",
                "2026-11-27 ${Semester2026_2WorkLog.CRAFT_CAD} × 전체시간 대여불가 (입학시험)",
                "2026-12-29 ${Semester2026_2WorkLog.SEASONAL} × 실무 AI TOOL 특강",
            ),
            db.conflicts().map(::text).filter { it !in old }.sorted(),
        )
        // 10/2에 프라임관을 비워 입학시험 대여불가와 겹치던 세 건이 없어진다.
        assertEquals(3, (old - db.conflicts().map(::text).toSet()).size)
        assertEquals(2, db.suppressDuplicateOccupancies().size, "무시한 중복은 백주년 504 토요일 수업뿐")
    }

    @Test
    fun typesFollowTheTimetable() {
        assertEquals(mapOf(UsageType.NON_REGULAR_CLASS to 4, UsageType.REGULAR_CLASS to 1),
            report.created.values.map { db.findUsage(it)!!.usageType }.groupingBy { it }.eachCount())
    }
}
