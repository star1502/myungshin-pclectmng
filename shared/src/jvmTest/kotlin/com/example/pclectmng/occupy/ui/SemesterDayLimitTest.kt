package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.LocalDate
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 전체 현황·수업 목록·강의실 시간표에서는 날짜를 선택된 학기(개강일~방학 종료일) 밖으로 옮길 수 없다. */
class SemesterDayLimitTest {
    private fun d(s: String) = LocalDate.parse(s)

    /** 2026-2(2026-09-01~2027-02-28)와 2027-1(2027-03-02~2027-08-31). 2027-03-01은 어느 학기에도 들지 않는다. */
    private fun withState(test: AppState.(fall: SemesterDTO, spring: SemesterDTO) -> Unit) = OccupyService.openInMemory().use { db ->
        val api = LocalOccupyApi(db)
        val fall = api.saveSemester(SemesterDTO(name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"), seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"), vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28")))
        val spring = api.saveSemester(SemesterDTO(name = "2027-1", regularStartDate = d("2027-03-02"), regularEndDate = d("2027-06-21"), seasonalStartDate = d("2027-06-22"), seasonalEndDate = d("2027-07-13"), vacationStartDate = d("2027-07-14"), vacationEndDate = d("2027-08-31")))
        AppState(api, Path.of("test.db")).apply { selectSemester(fall) }.test(fall, spring)
    }

    @Test
    fun steppingStopsAtBothEndsOfTheSemester() = withState { fall, _ ->
        fun check(from: String, forward: Boolean, big: Boolean, to: String) {
            day = d(from)
            step(forward, big)
            assertEquals(d(to), day, "$view $from forward=$forward big=$big")
            assertEquals(fall.id, semesterId)
        }
        // 전체 현황: 하루·한 주
        go(View.Overview)
        check("2027-02-27", forward = true, big = false, to = "2027-02-28")
        check("2027-02-28", forward = true, big = false, to = "2027-02-28")
        check("2027-02-25", forward = true, big = true, to = "2027-02-28")
        check("2026-09-01", forward = false, big = false, to = "2026-09-01")
        // 주간 시간표: 다음 주가 학기 밖이면 그대로, 개강일이 든 주까지는 간다.
        go(View.Week)
        check("2027-02-24", forward = true, big = false, to = "2027-02-24")
        check("2026-09-07", forward = false, big = false, to = "2026-09-01")
        check("2027-02-10", forward = true, big = true, to = "2027-02-28")
        // 월 보기: 한 달·한 해
        timetableMode = TimetableMode.MONTH
        check("2027-02-10", forward = true, big = false, to = "2027-02-10")
        // 수업 목록: 이 학기에 저장할 수 있는 범위(직전 방학 또는 개강 2개월 전부터)까지만 넘어간다.
        go(View.Classes)
        check("2026-09-15", forward = false, big = false, to = "2026-08-15")
        check("2026-07-15", forward = false, big = false, to = "2026-07-15")
        check("2026-12-10", forward = true, big = true, to = "2027-02-28")
    }

    @Test
    fun pickingADateOutsideTheSemesterDoesNothing() = withState { fall, spring ->
        listOf(View.Overview, View.Classes, View.Week, View.Conflicts).forEach { from ->
            day = d("2026-12-15")
            go(from)
            datePicker = true
            jumpTo(d("2027-03-02"))
            assertEquals(from, view)
            assertEquals(d("2026-12-15"), day)
            assertEquals(fall.id, semesterId)
            assertTrue(datePicker)
            // 목록은 직전 방학(여기서는 개강 2개월 전)까지 갈 수 있다.
            assertFalse(moveTo(if (from == View.Classes) d("2026-06-30") else d("2026-08-31")))
        }
        // 학기 선택으로는 넘어간다.
        selectSemester(spring)
        assertTrue(moveTo(d("2027-03-02")))
    }

    @Test
    fun usageListStaysInTheSemesterAndTheTimetableOpensInsideIt() = withState { fall, spring ->
        go(View.List)
        val limit = dayLimit(listOf(fall, spring))!!
        assertEquals(d("2026-07-01") to d("2027-02-28"), limit.start to limit.endInclusive)
        // 목록에서는 다른 학기로 넘어가지 않는다.
        day = d("2026-12-15")
        jumpTo(d("2027-04-01"))
        assertEquals(fall.id, semesterId)
        assertEquals(d("2026-12-15"), day)
        jumpTo(d("2026-08-03"))
        assertEquals(d("2026-08-03"), day)
        go(View.Week)
        assertEquals(d("2026-09-01"), day)
    }

    @Test
    fun goingBackKeepsTheNewlySelectedSemester() = withState { _, spring ->
        day = d("2026-12-15")
        go(View.Overview)
        go(View.Week)
        selectSemester(spring)
        assertFalse(moveTo(returnTo!!.day))
        assertEquals(spring.id, semesterId)
    }
}
