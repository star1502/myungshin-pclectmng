package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.LocalDate

/*
 * 2027-1학기 데이터: 학기, 2027년 공휴일, 강의실·프로그램, 정규수업.
 *
 * 출처:
 *  - 정규수업 시간표 PDF(2026-12-18 출력, 실습실 11곳 12쪽). 제목은 ‘2026학년도 2학기 시간표’이고
 *    강좌·요일·시간·담당 교수가 [Semester2026_2.REGULAR]의 53개와 같다.
 *  - 2027년도 월력요항([PublicHolidays.YEAR_2027]).
 *
 * 사용자와 정한 것(2026-12-18):
 *  - 학기는 3/2 개강, 16주 수업 뒤 6/21 종강, 계절학기 6/22~7/12, 방학 7/13~8/31.
 *  - PDF의 수업을 요일·시간·강의실·담당 교수 그대로 2027-1학기 수업으로 넣는다. 기간은 개강일~종강일이다.
 *  - 강의실(이름·캠퍼스·정원)과 설치 프로그램은 2026-2 예시와 같다. PDF의 수용인원(50·60·50…)은 쓰지 않는다.
 *  - 공휴일은 파일에 넣는다(2027년 24일, 토·일요일과 겹치는 9일 포함). 수업은 공휴일에도 매주 반복 그대로 둔다.
 *
 * 2026-2 예시의 규칙을 그대로 따른 것:
 *  - 인원을 모르므로 1명으로 넣고 메모에 ‘인원 미기재’. 메모에 학수번호와 분반을 적는다.
 *  - 백주년 504 토요일 수업 2개씩 겹침은 PDF에 함께 적혀 있으므로 사유를 달아 무시한다.
 *
 * 정하지 않고 넣은 것: 신청 날짜는 PDF를 받아 넣은 날(2026-12-18)이다.
 */
object Semester2027_1 {

    val SEMESTER = SemesterDTO(
        name = "2027-1",
        regularStartDate = date("2027-03-02"), regularEndDate = date("2027-06-21"),
        seasonalStartDate = date("2027-06-22"), seasonalEndDate = date("2027-07-12"),
        vacationStartDate = date("2027-07-13"), vacationEndDate = date("2027-08-31"),
    )

    val HOLIDAYS: List<HolidayDTO> = PublicHolidays.YEAR_2027

    private val APPLIED: LocalDate = date("2026-12-18")

    private const val SATURDAY_DOUBLE = "시간표 PDF에 백주년 504 토요일 수업이 2개씩 함께 적혀 있음"

    /** PDF의 수업. 2026-2 예시의 정규수업과 요일·시간·강의실이 같고 기간만 이 학기의 개강일~종강일이다. */
    val REGULAR: List<UsageSeed> = Semester2026_2.REGULAR.map { seed ->
        seed.copy(
            applied = APPLIED,
            slots = seed.slots.map { it.copy(from = SEMESTER.regularStartDate, to = SEMESTER.regularEndDate) },
            overlapReason = seed.overlapReason?.let { SATURDAY_DOUBLE },
        )
    }

    /** 빈 DB에 2027-1학기 데이터를 넣는다. 하나의 트랜잭션이다. */
    fun load(db: OccupyService): SeedReport = db.transaction {
        val semester = insertSemester(SEMESTER)
        HOLIDAYS.forEach { insertHoliday(it) }
        val loader = SeedLoader(this, semester, Semester2026_2.insertRooms(this), Semester2026_2.insertPrograms(this))
        Semester2026_2.installPrograms(this)
        REGULAR.forEach(loader::create)
        loader.report()
    }
}
