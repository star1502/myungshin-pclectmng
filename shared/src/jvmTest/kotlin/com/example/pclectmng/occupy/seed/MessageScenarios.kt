package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.UsageType.BLOCK
import com.example.pclectmng.occupy.model.UsageType.EXAM_RENTAL
import com.example.pclectmng.occupy.model.UsageType.EXTERNAL_RENTAL
import com.example.pclectmng.occupy.model.UsageType.NON_REGULAR_CLASS
import com.example.pclectmng.occupy.model.UsageType.REGULAR_CLASS
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.on
import com.example.pclectmng.occupy.seed.Semester2026_2.time
import com.example.pclectmng.occupy.seed.Semester2026_2.weekly
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/*
 * 여러 조건이 겹쳐야 보이는 오류 메시지를 띄워 보는 예제 데이터. 실제 자료가 아니라 지어낸 것이다.
 *
 * 시나리오는 docs/message-scenarios-complex.md에 있다. 사용 이름 앞의 H01·T01이 그 문서의 시나리오 번호다.
 *  - H: 창 하나로 재현한다.
 *  - T: 같은 파일을 연 창이 둘 있어야 재현된다.
 *
 * 넣은 방식:
 *  - 학기는 2026-2 예시와 같다. 강의실·프로그램·사용은 모두 가짜다.
 *  - 블록을 눌러야 하는 시나리오는 2026년 11월 2일(월)~7일(토) 한 주에 모았다.
 *  - 사용 유형을 고루 넣었다: 정규수업, 정규 외, 시험 대여, 외부 대여, 대여 예약, 대여불가.
 *  - 중복은 두 쌍만 남긴다: 사유를 달아 무시한 쌍(H06)과 ‘중복’ 화면에 남긴 쌍(H08).
 *  - 날짜는 고정이다. H12만 앞으로 남은 사용이 있어야 하므로 [load]에 넘긴 날짜의 2주·3주 뒤로 넣는다.
 */
object MessageScenarios {

    const val R101 = "101호"
    const val R102 = "102호"
    const val R103 = "103호"
    const val R104 = "104호"

    /** 지난 사용과 취소된 사용만 남는 강의실(H11) */
    const val ANNEX_201 = "별관 201"

    /** 앞으로의 사용이 남는 강의실(H12) */
    const val ANNEX_202 = "별관 202"

    /** 사용이 하나도 없는 강의실(T05) */
    const val ANNEX_203 = "별관 203"

    /** 강의실 이름과 정원. 모두 1캠퍼스다. */
    val ROOMS = listOf(R101 to 40, R102 to 40, R103 to 24, R104 to 12, ANNEX_201 to 30, ANNEX_202 to 30, ANNEX_203 to 30)

    const val SPSS = "SPSS"
    const val PYTHON = "Python"

    /** 어느 강의실에도 설치하지 않는 프로그램(H09의 확인 사항) */
    const val AMOS = "AMOS"

    /** 어느 강의실에도 설치하지 않고 어느 사용에도 넣지 않는 프로그램(T06에서 삭제) */
    const val STATA = "Stata"

    val PROGRAMS = listOf(SPSS, PYTHON, AMOS, STATA)

    private val INSTALLED = mapOf(R101 to listOf(SPSS, PYTHON), R102 to listOf(SPSS, PYTHON), R103 to listOf(PYTHON))

    // 사용 이름
    const val H01 = "H01 자료구조 보충"
    const val H04 = "H04 캡스톤 보강"
    const val H05 = "H05 외부 교육"
    const val H06_A = "H06 모의시험 A반"
    const val H06_B = "H06 모의시험 B반"
    const val H07 = "H07 통계 특강"
    const val H08_CLASS = "H08 데이터베이스설계"
    const val H08_RENTAL = "H08 SQLD 특강"
    const val H10 = "H10 운영체제"
    const val H11_PAST = "H11 지난 특강"
    const val H11_CANCELED = "H11 취소된 대여"
    const val H12_WORKSHOP = "H12 다음 워크숍"
    const val H12_SEMINAR = "H12 다음 세미나"
    const val H13_BLOCK = "H13 입학시험 통제"
    const val H13_PENDING = "H13 가예약 세미나"
    const val H14 = "H14 프로그래밍 기초"
    const val T01 = "T01 두 강의실 수업"
    const val T02 = "T02 알고리즘 스터디"
    const val T04 = "T04 가예약 시험"
    const val T09 = "T09 장비 점검"
    const val T10 = "T10 세미나"

    private const val APPLIED = "2026-09-01"

    /**
     * 빈 DB에 예제 데이터를 넣는다. 하나의 트랜잭션이다. 반환값은 사용 이름으로 찾는 사용 번호다.
     * [today]는 H12의 두 사용을 넣을 기준일이다.
     */
    fun load(db: OccupyService, today: LocalDate = today()): Map<String, RoomUsageId> = db.transaction {
        val semester = insertSemester(Semester2026_2.SEMESTER)
        (PublicHolidays.YEAR_2026 + PublicHolidays.YEAR_2027).forEach { insertHoliday(it) }
        val rooms = ROOMS.associate { (name, capacity) ->
            name to insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = name, capacity = capacity, programs = emptyList()))
        }
        val programs = PROGRAMS.associateWith { insertProgram(ProgramDTO(name = it)) }
        INSTALLED.forEach { (room, names) ->
            names.forEach { installProgram(ClassroomProgramDTO(rooms.getValue(room).id, programs.getValue(it).id, InstallType.DEFAULT)) }
        }
        val created = linkedMapOf<String, RoomUsageId>()

        fun <T> SaveResult<T>.saved(what: String): SaveResult.Saved<T> =
            this as? SaveResult.Saved ?: error("$what: 예상하지 못한 중복 $this")

        /** 사용 1건을 넣는다. [suppressReason]이 없는데 중복이 생기면 데이터가 잘못 짜인 것이므로 실패한다. */
        fun add(
            name: String, type: UsageType, slots: List<Slot>, headcount: Int = 20, user: String = "담당자", dept: String? = null,
            pending: Boolean = false, suppressReason: String? = null, memo: String? = null,
        ): RoomUsageDTO {
            val occupancies = slots.map { s ->
                RoomOccupancyDTO(
                    usageId = RoomUsageId(0), days = s.days, startDate = s.from, endDate = s.to,
                    classroomId = rooms.getValue(s.room).id, startTime = s.start, endTime = s.end, deltas = emptyList(),
                )
            }
            val usage = RoomUsageDTO(
                usageType = type, isPending = pending, semesterId = semester.id, appliedOn = date(APPLIED), headcount = headcount,
                usageName = name, userName = user, department = dept, memo = memo,
                startDate = occupancies.minOf { it.startDate }, endDate = occupancies.maxOf { it.endDate },
                roomOccupancies = occupancies, usingPrograms = emptyList(),
            )
            val id = createUsage(usage, suppressReason).saved(name).value
            created[name] = id
            return findUsage(id)!!
        }

        /** [usage]의 하나뿐인 일정에서 [day] 하루의 시간이나 강의실을 바꾼다. */
        fun RoomUsageDTO.changeDay(day: String, range: String, room: String? = null, reason: String, suppressReason: String? = null) {
            val occ = roomOccupancies.single()
            val (st, et) = range.split("-").let { (a, b) -> time(a) to time(b) }
            saveScheduleEdit(
                occ, EditScope.OnlyDate(date(day)), st, et, room?.let { rooms.getValue(it).id } ?: occ.classroomId,
                suppressReason = suppressReason, moveReason = reason,
            ).saved("$usageName $day")
        }

        // ------------------------------------------------------------------
        //  H: 창 하나로 재현하는 상황
        // ------------------------------------------------------------------

        // H01~H03: 하루만 종료를 당겨 둔 날(11/5 09:00–10:00)이 있는 반복 대여. 시작을 10:00 뒤로 옮기면 그날은 시작이 종료보다 늦어진다.
        add(H01, NON_REGULAR_CLASS, weekly(R101, "화목", "10/6", "11/26", "09:00-10:30"), headcount = 25, dept = "컴퓨터과학전공")
            .changeDay("2026-11-05", "09:00-10:00", reason = "교수 출장으로 30분 단축")

        // H04·H05: 11/2 하루를 103호로 옮겨 둔 대여와, 그 뒤에 비어 있던 원래 자리(102호)에 들어온 외부 대여.
        add(H04, NON_REGULAR_CLASS, weekly(R102, "월", "10/5", "11/23", "13:00-15:00"), headcount = 22, dept = "소프트웨어학부")
            .changeDay("2026-11-02", "13:00-15:00", room = R103, reason = "102호 PC 점검")
        add(H05, EXTERNAL_RENTAL, on(R102, "11/2", "13:30-14:30"), headcount = 15, user = "외부 강사", dept = "산학협력단")

        // H06: 같은 강의실·같은 시간의 시험 대여 두 건. 사유를 달아 무시해 둔 중복이다.
        add(H06_A, EXAM_RENTAL, weekly(R101, "수", "10/7", "11/25", "14:00-16:00"), dept = "교양교육원")
        add(H06_B, EXAM_RENTAL, weekly(R101, "수", "10/7", "11/25", "14:00-16:00"), dept = "교양교육원", suppressReason = "공동 시험")

        // H07: 하루(11/6)를 휴강 처리한 반복 대여. 취소 기록이 남는다.
        add(H07, NON_REGULAR_CLASS, weekly(R103, "금", "10/9", "11/27", "10:00-12:00"), dept = "통계학과").also {
            deleteOccupancy(it.roomOccupancies.single().id, EditScope.OnlyDate(date("2026-11-06")))
        }

        // H08: 정규수업과 대여가 11/3·11/10에 겹친다. 11/10은 대여 쪽 시간이 바뀌어 있다. 무시를 풀어 ‘중복’ 화면에 남긴다.
        val lecture = add(H08_CLASS, REGULAR_CLASS, weekly(R102, "화", "10/6", "11/24", "10:00-12:00"), headcount = 25, user = "김교수")
        val rental = add(
            H08_RENTAL, NON_REGULAR_CLASS, weekly(R102, "화", "11/3", "11/10", "11:00-13:00"), headcount = 30, dept = "취업지원센터",
            suppressReason = "예제 데이터 준비",
        )
        rental.changeDay("2026-11-10", "11:30-13:00", reason = "앞 수업 연장", suppressReason = "예제 데이터 준비")
        unsuppressDuplicate(lecture.roomOccupancies.single().id, rental.roomOccupancies.single().id)

        // H10: 다른 강의실로 옮기면 H01과 화요일마다 겹치는 정규수업.
        add(H10, REGULAR_CLASS, weekly(R103, "화", "10/6", "11/24", "09:30-11:00"), user = "박교수")

        // H11: 지난 사용과 취소된 사용만 남은 강의실.
        add(H11_PAST, NON_REGULAR_CLASS, weekly(ANNEX_201, "월화수목금", "9/7", "9/11", "10:00-12:00"))
        add(H11_CANCELED, EXTERNAL_RENTAL, on(ANNEX_201, "9/14", "10:00-12:00"), user = "외부 단체").also { cancelUsage(it.id) }

        // H12: 앞으로의 사용이 남은 강의실. 정원을 20석으로 줄이면 워크숍(28명)만 넘친다.
        val soon = today.plus(14, DateTimeUnit.DAY)
        val later = today.plus(21, DateTimeUnit.DAY)
        add(H12_WORKSHOP, EXTERNAL_RENTAL, listOf(Slot(ANNEX_202, setOf(soon.dayOfWeek), soon, soon, time("13:00"), time("17:00"))), headcount = 28, user = "외부 단체")
        add(H12_SEMINAR, NON_REGULAR_CLASS, listOf(Slot(ANNEX_202, setOf(later.dayOfWeek), later, later, time("10:00"), time("12:00"))), headcount = 10)

        // H13: 대여불가와 확정 전 예약. H09에서 새 대여와 겹치는 상대이기도 하다.
        add(H13_BLOCK, BLOCK, on(R102, "11/7", "08:00-18:00"), headcount = 1, user = "입학처")
        add(H13_PENDING, NON_REGULAR_CLASS, on(R101, "11/3", "14:00-15:00"), headcount = 12, pending = true)

        // H14: 11/4부터 104호로 옮겨 일정이 둘로 나뉜 대여. 103호에는 11/3까지의 앞 구간만 남는다.
        add(H14, NON_REGULAR_CLASS, weekly(R103, "수", "10/7", "11/25", "09:00-10:30"), headcount = 10).also {
            editOccupancy(it.roomOccupancies.single().id, EditScope.From(date("2026-11-04")), ScheduleChange(classroomId = rooms.getValue(R104).id))
                .saved(H14)
        }

        // ------------------------------------------------------------------
        //  T: 두 창이 있어야 재현되는 상황. 서로 겹치지 않게 사용을 따로 둔다.
        // ------------------------------------------------------------------

        // T01: 일정이 두 줄(101호·102호)인 대여. 한 창에서 수정하는 동안 다른 창에서 한 줄을 삭제한다.
        add(T01, NON_REGULAR_CLASS, weekly(R101, "월", "10/5", "11/23", "16:00-17:30") + weekly(R102, "월", "10/5", "11/23", "16:00-17:30"))

        // T02: 한 창에서 11/5(목) 하루를 고치는 동안 다른 창에서 요일을 금요일로 바꾼다.
        add(T02, NON_REGULAR_CLASS, weekly(R104, "목", "10/8", "11/26", "16:00-18:00"), headcount = 8)

        // T04: 한 창에서 확정하려는 동안 다른 창에서 취소하는 예약.
        add(T04, EXAM_RENTAL, on(R104, "11/5", "10:00-11:00"), headcount = 10, pending = true)

        // T09: 한 창에서 대여불가로 바꾸는 동안 다른 창에서 하루를 휴강 처리한다.
        add(T09, NON_REGULAR_CLASS, weekly(R104, "금", "10/9", "11/27", "12:00-13:00"), headcount = 4)

        // T10: 11/3 하루를 103호로 옮겨 둔 대여. 두 창에서 잇달아 ‘원래대로’ 되돌린다.
        add(T10, NON_REGULAR_CLASS, weekly(R104, "화", "10/6", "11/24", "14:00-15:00"), headcount = 8)
            .changeDay("2026-11-03", "14:00-15:00", room = R103, reason = "104호 프로젝터 고장")

        created
    }
}
