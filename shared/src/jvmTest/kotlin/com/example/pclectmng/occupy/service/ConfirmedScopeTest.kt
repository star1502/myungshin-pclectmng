package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.export.saveFiles
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 화면에서 확인한 것과 실제로 저장·삭제되는 것이 같은지. 확인한 뒤 다른 곳에서 자료가 바뀌면
 * 확인하지 않은 범위까지 지우거나 무시하지 않고 거절한다. ‘다른 곳’의 변경은 같은 저장소에 직접 쓴 것으로 대신한다.
 */
class ConfirmedScopeTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var semester: SemesterDTO
    private lateinit var room: ClassroomDTO

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
        semester = api.saveSemester(
            SemesterDTO(
                name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
            ),
        )
        room = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "101", capacity = 40, programs = emptyList()), emptyList())
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun oneDay(name: String, day: String, start: String, end: String) = BookingRequest(
        type = UsageType.EXTERNAL_RENTAL, semesterId = semester.id, name = name, headcount = "10", user = "담당자",
        weekly = false, dates = mapOf(d(day) to listOf(BookingByEachDate(start, end, room.id))),
    )

    /** 12월의 화요일마다 09:00~10:00 */
    private fun tuesdays(name: String) = BookingRequest(
        type = UsageType.EXTERNAL_RENTAL, semesterId = semester.id, name = name, headcount = "10", user = "담당자",
        weekly = true, from = "2026-12-01", to = "2026-12-29",
        rules = listOf(BookingByWeeklyPeriodicalRule(days = setOf(DayOfWeek.TUESDAY), startDate = "09:00", endDate = "10:00", rooms = listOf(room.id))),
    )

    private fun saved(request: BookingRequest): RoomUsageId = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(request)).value

    private fun rejected(block: () -> Unit): Pair<ApiError, String> = assertFailsWith<ApiException> { block() }.let { it.error to it.message }

    private fun daysOf(id: RoomUsageId) = service.effectiveOccupanciesBetween(d("2026-12-01"), d("2026-12-31")).filter { it.usageId == id }.map { it.date }

    @Test
    fun aScheduleExtendedAfterTheDeleteDialogOpenedIsNotDeleted() {
        val id = saved(oneDay("하루 대여", "2026-12-01", "09:00", "10:00"))
        // 삭제 창을 연다: 12월 1일 하루뿐인 일정이다.
        val seen = api.findUsage(id)!!.roomOccupancies.single()
        val review = api.reviewDeleteOccupancy(seen.id, EditScope.All)
        // 그 뒤 다른 곳에서 같은 일정을 12월 29일까지 매주 반복하도록 늘린다.
        val usage = api.findUsage(id)!!
        assertIs<SaveResult.Saved<*>>(service.replaceUsage(usage.copy(endDate = d("2026-12-29"), roomOccupancies = listOf(seen.copy(endDate = d("2026-12-29"))))))
        assertEquals(5, daysOf(id).size)

        assertEquals(
            ApiError.INVALID to "신청의 일정이 변경되었습니다. 삭제 범위를 다시 확인하세요.",
            rejected { api.deleteOccupancy(seen.id, EditScope.All, review, seen) },
        )
        assertEquals(5, daysOf(id).size, "확인한 1회보다 많은 5회가 지워지지 않는다")

        // 다시 열어 늘어난 일정을 확인한 뒤에는 지워진다.
        val reopened = api.findUsage(id)!!.roomOccupancies.single()
        api.deleteOccupancy(reopened.id, EditScope.All, api.reviewDeleteOccupancy(reopened.id, EditScope.All), reopened)
        assertNull(api.findUsage(id))
    }

    @Test
    fun onlyTheConflictsShownOnScreenAreSuppressed() {
        val a = saved(oneDay("A", "2026-12-01", "08:00", "09:00"))
        val b = oneDay("B", "2026-12-01", "08:00", "12:00")
        // B의 양식에는 A와의 중복 1건이 보인다.
        val shown = api.reviewBooking(b).conflicts
        assertEquals(1, shown.size)
        // 그 뒤 다른 곳에서 C가 등록된다.
        val c = saved(oneDay("C", "2026-12-01", "10:00", "11:00"))

        // A와의 중복만 확인하고 사유를 썼다. C와의 중복은 본 적이 없으므로 저장하지 않고 두 건을 다시 보여 준다.
        val again = assertIs<SaveResult.Conflicted>(api.saveBooking(b, ConflictApproval(shown, "합반")))
        assertEquals(setOf(a, c), again.conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.filter { it == a || it == c }.toSet())
        assertEquals(emptyList(), api.suppressDuplicateOccupancies())
        assertEquals(listOf("A", "C"), api.allUsages().map { it.usageName }.sorted())

        // 두 건을 모두 확인하면 저장되고, 확인한 두 쌍만 무시된다.
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(b, ConflictApproval(again.conflicts, "합반"))).value
        assertEquals(2, api.suppressDuplicateOccupancies().size)
        assertTrue(api.suppressDuplicateOccupancies().all { it.reason == "합반" })
        assertEquals(emptyList(), api.conflicts())
        assertEquals("B", api.findUsage(id)!!.usageName)
    }

    @Test
    fun conflictsConfirmedOnScreenAreSavedWithTheReason() {
        saved(oneDay("A", "2026-12-01", "08:00", "09:00"))
        val b = oneDay("B", "2026-12-01", "08:00", "12:00")
        // 사유가 없으면 저장하지 않는다.
        val found = assertIs<SaveResult.Conflicted>(api.saveBooking(b))
        assertIs<SaveResult.Conflicted>(api.saveBooking(b, ConflictApproval(found.conflicts, " ")))
        assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(b, ConflictApproval(found.conflicts, "합반")))
        assertEquals(listOf("합반"), api.suppressDuplicateOccupancies().map { it.reason })
    }

    @Test
    fun aProgramInUseIsNotDeleted() {
        val program = api.addProgram("Stata")
        // 삭제 확인 창을 연 사이, 다른 곳에서 강의실에 설치하고 신청의 필요한 프로그램으로 넣는다.
        api.saveClassroom(room, listOf(ClassroomProgramDTO(room.id, program.id, InstallType.DEFAULT)))
        val id = saved(oneDay("통계 실습", "2026-12-01", "09:00", "10:00").copy(requiredPrograms = setOf(program.id)))

        val (error, message) = rejected { api.deleteProgram(program.id) }
        assertEquals(ApiError.IN_USE, error)
        assertTrue(message.startsWith("이 프로그램을 설치한 강의실이나 필요로 하는 사용이 있으므로 삭제할 수 없습니다."), message)
        assertEquals(listOf(program.id), api.classroomPrograms().map { it.programId })
        assertEquals(listOf(program.id), api.findUsage(id)!!.usingPrograms.map { it.id })

        // 설치만 해제해도 신청에서 필요로 하는 동안은 지워지지 않는다.
        api.saveClassroom(room, emptyList())
        assertEquals(ApiError.IN_USE, rejected { api.deleteProgram(program.id) }.first)
        api.deleteUsages(listOf(id))
        api.deleteProgram(program.id)
        assertEquals(emptyList(), api.programs())
    }

    @Test
    fun aChangeSavedAfterTheRestoreDialogOpenedIsNotRemoved() {
        val id = saved(tuesdays("세미나"))
        val day = d("2026-12-08")
        fun rule() = api.findUsage(id)!!.roomOccupancies.single()
        fun changeTo(end: LocalTime, reason: String) = assertIs<SaveResult.Saved<Unit>>(
            service.saveScheduleEdit(rule(), EditScope.OnlyDate(day), LocalTime(9, 0), end, room.id, moveReason = reason),
        )
        changeTo(LocalTime(10, 30), "연장")
        // [원래대로] 확인 창을 연다: 종료 10:30, 사유 ‘연장’이 보인다.
        val seen = rule()
        // 그 뒤 다른 곳에서 종료를 09:30으로 바꾸고 새 사유를 적는다.
        changeTo(LocalTime(9, 30), "단축")

        assertEquals(
            ApiError.INVALID to "일정이 변경되었습니다. 변경 내역을 다시 확인하세요.",
            rejected { api.restoreOccurrence(seen.id, day, seen) },
        )
        assertEquals(listOf(LocalTime(9, 30) to "단축"), rule().deltas.map { it.newEndTime to it.reason }, "나중에 저장한 변경과 사유가 남아 있다")

        assertIs<SaveResult.Saved<Unit>>(api.restoreOccurrence(seen.id, day, rule()))
        assertEquals(emptyList(), rule().deltas)
    }

    @Test
    fun aCanceledDayStaysCanceledWhenTheScheduleIsEditedFromThatDay() {
        val id = saved(tuesdays("세미나"))
        fun rules() = api.findUsage(id)!!.roomOccupancies
        val canceledDay = d("2026-12-08")
        api.deleteOccupancy(rules().single().id, EditScope.OnlyDate(canceledDay))
        assertEquals(4, daysOf(id).size)

        // 12월 15일 블록에서 ‘지정한 날부터 수정’을 고르고, 적용 시작일에 휴강한 12월 8일을 적는다.
        assertIs<SaveResult.Saved<Unit>>(service.saveScheduleEdit(rules().single(), EditScope.From(canceledDay), LocalTime(13, 0), LocalTime(14, 0), room.id))

        val after = service.effectiveOccupanciesBetween(d("2026-12-01"), d("2026-12-31")).filter { it.usageId == id }
        assertEquals(listOf(d("2026-12-01"), d("2026-12-15"), d("2026-12-22"), d("2026-12-29")), after.map { it.date }, "휴강한 날은 되살아나지 않는다")
        assertEquals(listOf(LocalTime(9, 0), LocalTime(13, 0), LocalTime(13, 0), LocalTime(13, 0)), after.map { it.startTime })
        assertEquals(listOf(canceledDay), rules().flatMap { it.deltas }.filter { it.type == ExceptionType.CANCEL }.map { it.startDate })
    }

    @Test
    fun pagesAreSavedAllOrNothing() {
        val dir = Files.createTempDirectory("pclectmng-pages")
        try {
            val targets = listOf("시간표.png", "시간표_2.png", "시간표_3.png").map { dir.resolve(it) }
            Files.writeString(targets[0], "지난번 파일")

            // 둘째 장을 쓰다가 실패한다(디스크가 가득 참 등).
            assertFailsWith<IOException> {
                saveFiles(targets) { i, path -> if (i == 1) throw IOException("No space left on device") else Files.writeString(path, "장 ${i + 1}") }
            }
            assertEquals(listOf("시간표.png"), Files.list(dir).use { s -> s.map { it.fileName.toString() }.toList() }, "새 파일도 임시 파일도 남지 않는다")
            assertEquals("지난번 파일", Files.readString(targets[0]), "기존 파일은 그대로다")

            // 새 파일 자리에 이미 다른 파일이 있으면 덮어쓰지 않고, 먼저 옮긴 파일도 치운다.
            Files.writeString(targets[2], "남의 파일")
            assertFailsWith<IOException> { saveFiles(targets) { i, path -> Files.writeString(path, "장 ${i + 1}") } }
            assertEquals(listOf("지난번 파일", null, "남의 파일"), targets.map { if (Files.exists(it)) Files.readString(it) else null })
            Files.delete(targets[2])

            saveFiles(targets) { i, path -> Files.writeString(path, "장 ${i + 1}") }
            assertEquals(listOf("장 1", "장 2", "장 3"), targets.map { Files.readString(it) })
            assertEquals(3L, Files.list(dir).use { it.count() })
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
