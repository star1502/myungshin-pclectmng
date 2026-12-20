package com.example.pclectmng.occupy.service

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Rule
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class UsageRevivalTest {
    @get:Rule val ui = OnUiThread()

    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var semester: SemesterDTO
    private lateinit var room101: ClassroomDTO

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
        semester = service.insertSemester(
            SemesterDTO(
                name = "2026-2",
                regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
            ),
        )
        room101 = service.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "101", capacity = 40, programs = emptyList()))
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun createMondayUsage(name: String, type: UsageType = UsageType.NON_REGULAR_CLASS, from: String = "2026-10-05", to: String = "2026-10-19"): RoomUsageId {
        val saved = service.createUsage(
            RoomUsageDTO(
                usageType = type, semesterId = semester.id, appliedOn = d("2026-09-01"), headcount = 20,
                usageName = name, userName = "홍길동", startDate = d(from), endDate = d(to),
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY),
                        startDate = d(from), endDate = d(to),
                        classroomId = room101.id, startTime = t("10:00"), endTime = t("12:00"), deltas = emptyList(),
                    ),
                ),
                usingPrograms = emptyList(),
            ),
        )
        return assertIs<SaveResult.Saved<RoomUsageId>>(saved).value
    }

    @Test
    fun canceledUsageCanBeRevivedDirectlyOrWithConflictApprovalWhenSlotWasTaken() {
        val firstId = createMondayUsage("파이썬 특강")
        api.cancelUsages(listOf(firstId))
        assertTrue(api.findUsage(firstId)!!.isCanceled)
        assertEquals(0, api.effectiveOccupancies(room101.id, d("2026-10-05"), d("2026-10-19")).size)

        // 충돌이 없을 때는 사유 없이 바로 취소 해제된다.
        assertIs<SaveResult.Saved<Unit>>(api.restoreUsage(firstId, seen = api.findUsage(firstId)))
        assertFalse(api.findUsage(firstId)!!.isCanceled)
        assertEquals(3, api.effectiveOccupancies(room101.id, d("2026-10-05"), d("2026-10-19")).size)

        // 다시 취소한 사이에 같은 시간대에 새 대여가 들어오면 중복 경고가 뜨고, 사유를 적으면 무시하고 복원된다.
        api.cancelUsages(listOf(firstId))
        val otherId = createMondayUsage("대체 세미나", from = "2026-10-12", to = "2026-10-12")
        val seen = api.findUsage(firstId)!!
        val conflicted = assertIs<SaveResult.Conflicted>(api.restoreUsage(firstId, seen = seen))
        assertEquals(listOf(d("2026-10-12")), conflicted.conflicts.map { it.date })
        assertTrue(api.findUsage(firstId)!!.isCanceled)

        assertIs<SaveResult.Saved<Unit>>(
            api.restoreUsage(firstId, approval = ConflictApproval(conflicted.conflicts, "분반 공동 사용"), seen = seen),
        )
        assertFalse(api.findUsage(firstId)!!.isCanceled)
        assertEquals(setOf(firstId, otherId), api.effectiveOccupancies(room101.id, d("2026-10-12"), d("2026-10-12")).map { it.usageId }.toSet())
        assertEquals(listOf("분반 공동 사용"), api.suppressDuplicateOccupancies().map { it.reason })

        // 이미 활성 상태인 신청에 다시 restoreUsage를 부르면 거절된다.
        val err = assertFailsWith<ApiException> { api.restoreUsage(firstId) }
        assertEquals(ApiError.INVALID, err.error)
    }

    @Test
    fun suspendedDayAndPeriodCanBeRevivedWithConflictCheckAndDialogsRenderCleanly() {
        val classId = createMondayUsage("데이터베이스", type = UsageType.REGULAR_CLASS)
        val rule0 = api.findUsage(classId)!!.roomOccupancies.single()
        api.deleteOccupancy(rule0.id, EditScope.Period(d("2026-10-05"), d("2026-10-12")), seen = rule0)
        assertEquals(listOf(d("2026-10-19")), api.effectiveOccupancies(room101.id, d("2026-10-05"), d("2026-10-19")).map { it.date })

        // 휴강한 10/12에 다른 대여 등록
        createMondayUsage("임시 보강", from = "2026-10-12", to = "2026-10-12")

        // 상세 패널과 휴강 해제 대화상자 렌더링 검증
        val state = AppState(api, Path.of("revive-test.db"))
        state.day = d("2026-10-05")
        state.peekWhat = PeekTarget(classId)
        state.sheet = Sheet.RestoreCanceled(classId, rule0.id, d("2026-10-05"), d("2026-10-12"))
        val scene = ImageComposeScene(1440, 900, Density(1f)) { App(state, {}) }
        try {
            assertTrue(scene.render().width > 0)
        } finally {
            scene.close()
        }

        val seen = api.findUsage(classId)!!.roomOccupancies.single()
        val conflicted = assertIs<SaveResult.Conflicted>(
            api.restoreCanceledOccurrence(seen.id, d("2026-10-05"), d("2026-10-12"), seen = seen),
        )
        assertEquals(listOf(d("2026-10-12")), conflicted.conflicts.map { it.date })

        assertIs<SaveResult.Saved<Unit>>(
            api.restoreCanceledOccurrence(
                seen.id, d("2026-10-05"), d("2026-10-12"), seen = seen,
                approval = ConflictApproval(conflicted.conflicts, "합반 진행"),
            ),
        )
        assertEquals(emptyList(), api.findUsage(classId)!!.roomOccupancies.single().deltas)
        assertEquals(
            listOf(d("2026-10-05"), d("2026-10-12"), d("2026-10-19")),
            api.effectiveOccupancies(room101.id, d("2026-10-05"), d("2026-10-19")).filter { it.usageId == classId }.map { it.date },
        )
    }
}
