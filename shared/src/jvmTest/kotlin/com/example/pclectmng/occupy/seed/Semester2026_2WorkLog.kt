package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType.NON_REGULAR_CLASS
import com.example.pclectmng.occupy.model.UsageType.REGULAR_CLASS
import com.example.pclectmng.occupy.seed.Semester2026_2.C112
import com.example.pclectmng.occupy.seed.Semester2026_2.C113A
import com.example.pclectmng.occupy.seed.Semester2026_2.C113B
import com.example.pclectmng.occupy.seed.Semester2026_2.J201
import com.example.pclectmng.occupy.seed.Semester2026_2.M103
import com.example.pclectmng.occupy.seed.Semester2026_2.M104
import com.example.pclectmng.occupy.seed.Semester2026_2.M105
import com.example.pclectmng.occupy.seed.Semester2026_2.S217
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.md
import com.example.pclectmng.occupy.seed.Semester2026_2.on
import com.example.pclectmng.occupy.seed.Semester2026_2.weekly
import com.example.pclectmng.occupy.service.OccupyService

/*
 * 2026-2학기 업무일지(9/2~12/18)에서 확정된 예약과 변경. [Semester2026_2.load] 다음에 넣는다.
 *
 * 출처:
 *  - 2026-2 조교업무내역.hwpx               날짜는 업무일지에 적힌 날
 *  - 2026_겨울계절학기 강의시간표.xlsx       청년취업사관학교의 바뀐 강의실·요일·종료일, 12/24 약학부 사용
 *  - 2026-겨울.pdf                          계절학기 수업
 *
 * [Semester2026_2]와 나눈 까닭: 업무 시나리오(docs/usage-scenarios.md)의 W01~W04와 신청서별 찾아보기는
 * 겨울 강의실 변경 전의 상태를 기준으로 한다.
 *
 * 옮긴 규칙:
 *  - 작성자·사용자·연락처는 모두 지어낸 값이다. 업무일지에 나오는 이름과 전화번호는 옮기지 않는다.
 *  - 행사 이름이 적혀 있지 않으면 부서 이름을 사용 이름으로 쓴다.
 *  - 실제로 겹치는 일정은 무시하지 않고 ‘중복’ 화면에 남긴다.
 *  - 날짜나 배정이 확정되지 않은 건은 넣지 않는다([EXCLUDED]).
 */
object Semester2026_2WorkLog {

    private const val SAME_SOURCE = "업무일지와 시간표에 함께 적혀 있음"

    private fun booking(
        name: String, writer: String, user: String, dept: String, headcount: Int?, contact: String, applied: String,
        slots: List<Slot>, note: String? = null,
    ) = UsageSeed(
        no = null, type = NON_REGULAR_CLASS, name = name, user = user, applicant = writer, dept = dept, headcount = headcount,
        contact = contact, applied = date(applied), slots = slots,
        memo = listOfNotNull("업무일지 ${md(applied.substring(5).replace('-', '/')).let { "${it.month.ordinal + 1}/${it.day}" }} 접수", note).joinToString(" · "),
    )

    val BOOKINGS: List<UsageSeed> = listOf(
        booking("약대 모의고사", "남고래", "표다람쥐", "약학부", 12, "7105263", "2026-12-15",
            on(C113A, "12/24", "08:00-18:00"), note = "12/18까지 사용신청서 제출 기록 없음"),
        booking("직원인사팀", "도연필", "맹지우개", "직원인사팀", null, "7105314", "2026-12-15",
            on(M103, "1/27 1/28", "13:00-17:00")),
        booking("미래교육원 교학팀", "길의자", "심오리", "미래교육원 교학팀", null, "7105365", "2026-12-16",
            on(C113B, "1/4 1/5", "09:00-17:00")),
        booking("사회복지학과", "편우산", "석버스", "사회복지학과", null, "7105416", "2026-12-17",
            on(J201, "1/9", "13:00-19:00")),
        UsageSeed(
            no = null, type = REGULAR_CLASS, name = SEASONAL, user = "은고래", dept = null, headcount = null, contact = null,
            applied = date("2026-12-15"), slots = weekly(J201, "월화수목금", "12/22", "1/13", "09:00-11:50"),
            memo = "학수번호 21003085-001 · 겨울 계절학기", suppressReason = SAME_SOURCE, keepConflicts = true,
        ),
    )

    const val SEASONAL = "기초통계방법및연구 (계절학기 001분반)"

    const val HANKUKHWA = "한국화미디어연구Ⅱ (001분반)"
    const val CRAFT_CAD = "공예CADⅡ (003분반)"
    const val CHEMICAL = "#33 화학공장설계 보충수업"
    const val AI_CORE = "#27 청년취업사관학교 AI 핵심과정"
    const val UNIVERSITY = "#28 청년취업사관학교 대학특성화분야 과정"
    const val AI_FUSION = "#29 청년취업사관학교 AI 융합과정"

    /** 업무일지에 있지만 넣지 않은 것과 그 까닭(보고용). */
    val EXCLUDED: List<String> = listOf(
        "독일어 시험 2027년 일정(12/17) — 날짜가 적혀 있지 않음",
        "#58 청년취업사관학교 AI융합과정 (창학 B113-B, 화) — 11/9에 신청서를 받았으나 10/29 메모와 시간표가 서로 다름",
        "#16 음악치료진단평가의 10월 사용분 — 11/3에 취소되었고 실제로 쓴 강의실이 확실하지 않음",
        "화공생명공학부 12/12(토) 프라임관 B204 — 시간이 정해지지 않았고 신청서 제출 기록이 없음",
        "외부대여 1/30(토) — 강의실이 정해지지 않은 문의",
        "10/16 스노우챗, 10/22 글로벌협력전공 — 업무일지와 실습실 시간표가 달라 시간표를 따름",
    )

    /** [base]는 [Semester2026_2.load]의 결과다. 반환값에는 여기서 넣은 사용과 ‘중복’ 화면에 남긴 중복만 담긴다. */
    fun load(db: OccupyService, base: SeedReport): SeedReport = db.transaction {
        val keptByEdit = applyChanges(this, base.created)
        val loader = SeedLoader(this, semesters().single { it.name == Semester2026_2.SEMESTER.name },
            classrooms().associateBy { it.name }, programs().associateBy { it.name })
        BOOKINGS.forEach(loader::create)
        loader.report().let { it.copy(kept = it.kept + keptByEdit) }
    }

    private fun applyChanges(db: OccupyService, created: Map<String, RoomUsageId>): List<Pair<UsageSeed, List<ConflictDTO>>> = with(db) {
        val rooms = classrooms().associateBy { it.name }
        fun occupancy(key: String, room: String) =
            findUsage(created.getValue(key))!!.roomOccupancies.single { it.classroomId == rooms.getValue(room).id }

        fun move(key: String, from: String, to: String, scope: EditScope, reason: String) {
            val r = editOccupancy(occupancy(key, from).id, scope, ScheduleChange(classroomId = rooms.getValue(to).id, reason = reason))
            check(r is SaveResult.Saved) { "$key 이동이 중복으로 막혔습니다: $r" }
        }

        // 9/17: 무용과 실기시험(10/2~10/4)으로 10/2(금) 프라임관 수업을 하루만 옮김
        val exam = EditScope.OnlyDate(md("10/2"))
        move(HANKUKHWA, Semester2026_2.P204, C112, exam, "무용과 실기시험")
        move(CRAFT_CAD, Semester2026_2.P203, M105, exam, "무용과 실기시험")
        move(CHEMICAL, Semester2026_2.P204, M103, exam, "무용과 실기시험")

        // 11/30: 전자교탁 고장으로 12/1 하루만 창학 B113-B 사용
        move(AI_FUSION, C113A, C113B, EditScope.OnlyDate(md("12/1")), "전자교탁 고장")

        // 12/8: 청년취업사관학교 세 과정의 강의실·요일 변경(12/22~2/3)
        fun winter(key: String, room: String, days: String) {
            val usage = findUsage(created.getValue(key))!!
            val slot = weekly(room, days, "12/22", "2/3", "09:00-18:00").single()
            val old = usage.roomOccupancies.map { it.copy(endDate = md("12/21")) }
            val new = RoomOccupancyDTO(
                usageId = usage.id, days = slot.days, startDate = slot.from, endDate = slot.to,
                classroomId = rooms.getValue(room).id, startTime = slot.start, endTime = slot.end, deltas = emptyList(),
            )
            val memo = listOfNotNull(usage.memo, "12/8 요청: 12/22부터 $room($days), 종료일은 겨울 시간표 기준 2/3").joinToString(" · ")
            val r = replaceUsage(usage.copy(roomOccupancies = old + new, endDate = slot.to, memo = memo))
            check(r is SaveResult.Saved) { "$key 겨울 배정이 중복으로 막혔습니다: $r" }
        }
        winter(AI_CORE, S217, "월화수목")
        winter(UNIVERSITY, M104, "월화수목금")
        winter(AI_FUSION, M105, "월화수목금")

        // 10/12: 옆 강의실 소음으로 다음 수업(10/16)부터 명신관 105 사용. 명신관 105의 대여불가와 겹치는 날은 중복으로 남긴다.
        val cad = Semester2026_2.REGULAR.single { it.name == CRAFT_CAD }
        val change = ScheduleChange(classroomId = rooms.getValue(M105).id)
        val r = editOccupancy(occupancy(CRAFT_CAD, Semester2026_2.P203).id, EditScope.From(md("10/16")), change, suppressReason = SAME_SOURCE)
        check(r is SaveResult.Saved) { "$CRAFT_CAD 이동이 중복으로 막혔습니다: $r" }
        r.suppressedConflicts.map { it.occupancyId1 to it.occupancyId2 }.distinct().forEach { (a, b) -> unsuppressDuplicate(a, b) }
        listOf(cad to r.suppressedConflicts).filter { it.second.isNotEmpty() }
    }
}
