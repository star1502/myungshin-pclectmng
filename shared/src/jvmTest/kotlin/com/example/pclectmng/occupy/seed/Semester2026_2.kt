package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.UsageType.BLOCK
import com.example.pclectmng.occupy.model.UsageType.EXAM_RENTAL
import com.example.pclectmng.occupy.model.UsageType.EXTERNAL_RENTAL
import com.example.pclectmng.occupy.model.UsageType.NON_REGULAR_CLASS
import com.example.pclectmng.occupy.model.UsageType.REGULAR_CLASS
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.api.SaveResult
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/*
 * 2026-2학기 예시 데이터.
 *
 * 출처(MyungPC/testdata):
 *  - 2026-2학기.pdf                         정규수업 시간표(2026-12-15 출력). 강좌·요일·시간·담당 교수
 *  - 2026_2 강의시간표.xlsx                 실습실 관리 시간표(기준일 2026-09-07). 대여·시험·대여불가, 강의실 정원·설치 프로그램
 *  - 2026_2학기_실습실_사용신청서_….xlsx      사용신청서 목록 #1~#79(작성자·연락처·담당 교수는 가명)
 *  - 2026_겨울계절학기 강의시간표.xlsx       학사 일정(보강·기말 12/8~12/21, 겨울방학 12/22~, 계절학기 12/22~1/13)
 *
 * 옮긴 규칙(사용자와 정한 것):
 *  - 사용 유형은 실습실 시간표의 칸 색(범례)으로 나눈다.
 *      회색=정규수업, 노랑=대여 → 정규 외, 분홍=예약불가 → 사용 블록, 초록=시험 → 시험 대여.
 *      범례에 없는 연한 금색 칸은 정규 외, 신청서에 '외부대관'(관재팀/쉐어잇)으로 적힌 건은 외부 대여.
 *  - 신청서와 실습실 시간표가 다르면 시간표를 따른다. 변경·취소는 앱 기능(날짜별 변경·하루 취소·사용 취소)으로 넣는다.
 *  - 인원을 모르면 1명으로 넣고 메모에 '인원 미기재'. '30 내외'·'10~15'·'6+1' 같은 값은 큰 쪽 숫자.
 *  - 강의실 정원은 실습실 시간표(xlsx)의 인원, 정규수업 담당 교수는 가명.
 *  - 사용자 이름이 없는 시간표 전용 일정과 블록은 사용자를 '미기재'로 둔다.
 *  - 신청서의 작성자는 '신청서 작성자', 담당 교수는 '사용자'로 넣는다. 연락처는 신청서에 적힌 작성자 연락처다.
 *  - 날짜가 불분명하거나 시간 정보가 없는 건은 넣지 않는다([EXCLUDED]).
 *  - 공휴일은 학기가 걸친 2026·2027년 목록([PublicHolidays])을 넣는다. 수업과 대여는 공휴일에도 일정을 그대로 둔다.
 *  - 자료에 함께 적혀 실제로 겹치는 일정(입학시험 블록과 수업·대여, 504 논사소×청년취업, 105 첨단공학인의 밤×기초통계)은
 *    무시하지 않고 '중복' 화면에 남긴다. 백주년 504 토요일 수업 2개씩 겹침만 시간표 메모를 사유로 무시한다.
 */

/** 세부내역 1개: 화면의 '매주 반복' 한 줄(고른 요일들·강의실 하나) 또는 '날짜 지정' 하루. */
data class Slot(
    val room: String,
    val days: Set<DayOfWeek>,
    val from: LocalDate,
    val to: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
)

/** 장소사용 1건. [no]는 사용신청서 번호(시간표에만 있는 일정이나 정규수업은 null). */
data class UsageSeed(
    val no: Int?,
    val type: UsageType,
    val name: String,
    val user: String,
    /** 신청서 작성자(사용자와 따로 적을 때) */
    val applicant: String? = null,
    val dept: String?,
    val headcount: Int?,
    val contact: String?,
    val applied: LocalDate,
    val slots: List<Slot>,
    val programs: List<String> = emptyList(),
    val memo: String? = null,
    /** 새 중복이 생길 것을 알고 넣는 경우의 무시 사유. null인데 중복이 생기면 넣지 않고 보고한다. */
    val suppressReason: String? = null,
    /** true면 사유로 저장한 뒤 무시를 풀어, 생긴 중복을 '중복' 화면에 남긴다. */
    val keepConflicts: Boolean = false,
    val canceled: Boolean = false,
)

/**
 * 넣은 결과. [unexpected]는 사유 없이 중복이 생겨 넣지 못한 사용과 그 중복,
 * [suppressed]는 사유로 무시 처리한 중복, [kept]는 '중복' 화면에 남긴 중복이다.
 */
data class SeedReport(
    val created: Map<String, RoomUsageId>,
    val unexpected: List<Pair<UsageSeed, List<ConflictDTO>>>,
    val suppressed: List<Pair<UsageSeed, List<ConflictDTO>>>,
    val kept: List<Pair<UsageSeed, List<ConflictDTO>>>,
)

/**
 * [UsageSeed]를 [semester] 학기의 사용으로 하나씩 넣고 결과를 모은다.
 * [rooms]·[programs]는 이름으로 찾는, 이미 넣어 둔 강의실과 프로그램이다.
 */
class SeedLoader(
    private val db: OccupyService,
    private val semester: SemesterDTO,
    private val rooms: Map<String, ClassroomDTO>,
    private val programs: Map<String, ProgramDTO>,
) {
    val created = linkedMapOf<String, RoomUsageId>()
    private val unexpected = mutableListOf<Pair<UsageSeed, List<ConflictDTO>>>()
    private val suppressed = mutableListOf<Pair<UsageSeed, List<ConflictDTO>>>()
    private val kept = mutableListOf<Pair<UsageSeed, List<ConflictDTO>>>()

    fun create(seed: UsageSeed) {
        val occupancies = seed.slots.map { s ->
            RoomOccupancyDTO(
                usageId = RoomUsageId(0), days = s.days, startDate = s.from, endDate = s.to,
                classroomId = rooms.getValue(s.room).id, startTime = s.start, endTime = s.end, deltas = emptyList(),
            )
        }
        val memo = listOfNotNull(seed.memo, if (seed.headcount == null) "인원 미기재" else null).joinToString(" · ").ifEmpty { null }
        val usage = RoomUsageDTO(
            usageType = seed.type, semesterId = semester.id, appliedOn = seed.applied, headcount = seed.headcount ?: 1,
            usageName = seed.name, userName = seed.user, applicantName = seed.applicant, department = seed.dept, userContact = seed.contact,
            startDate = occupancies.minOf { it.startDate }, endDate = occupancies.maxOf { it.endDate },
            memo = memo, roomOccupancies = occupancies, usingPrograms = seed.programs.map { programs.getValue(it) },
        )
        when (val r = db.createUsage(usage, seed.suppressReason)) {
            is SaveResult.Saved -> {
                created[Semester2026_2.key(seed)] = r.value
                if (r.suppressedConflicts.isNotEmpty() && seed.keepConflicts) {
                    r.suppressedConflicts.map { it.occupancyId1 to it.occupancyId2 }.distinct().forEach { (a, b) -> db.unsuppressDuplicate(a, b) }
                    kept += seed to r.suppressedConflicts
                } else if (r.suppressedConflicts.isNotEmpty()) {
                    suppressed += seed to r.suppressedConflicts
                }
                if (seed.canceled) db.cancelUsage(r.value)
            }
            is SaveResult.Conflicted -> unexpected += seed to r.conflicts
        }
    }

    fun report() = SeedReport(created, unexpected, suppressed, kept)
}

object Semester2026_2 {

    /** 요일 글자 → 요일. 아래 목록들이 초기화될 때 쓰이므로 맨 위에 둔다. */
    private val DAYS = mapOf(
        '월' to DayOfWeek.MONDAY, '화' to DayOfWeek.TUESDAY, '수' to DayOfWeek.WEDNESDAY, '목' to DayOfWeek.THURSDAY,
        '금' to DayOfWeek.FRIDAY, '토' to DayOfWeek.SATURDAY, '일' to DayOfWeek.SUNDAY,
    )


    // ---------------------------------------------------------------------
    //  기준 정보
    // ---------------------------------------------------------------------

    val SEMESTER = SemesterDTO(
        name = "2026-2",
        regularStartDate = date("2026-09-01"), regularEndDate = date("2026-12-21"),
        seasonalStartDate = date("2026-12-22"), seasonalEndDate = date("2027-01-13"),
        vacationStartDate = date("2027-01-14"), vacationEndDate = date("2027-02-28"),
    )

    const val M103 = "명신관 103"
    const val M104 = "명신관 104"
    const val M105 = "명신관 105"
    const val J201 = "진리관 201"
    const val S217 = "순헌관 217"
    const val B504 = "백주년 504"
    const val P203 = "프라임관 B203"
    const val P204 = "프라임관 B204"
    const val C112 = "창학 B112"
    const val C113A = "창학 B113-A"
    const val C113B = "창학 B113-B"

    /** (캠퍼스, 이름, 정원). 정원은 실습실 시간표(xlsx) 기준. 캠퍼스는 겨울 시간표의 '1캠/2캠' 표시. */
    val ROOMS = listOf(
        Triple(Campus.CAMPUS_1, M103, 53),
        Triple(Campus.CAMPUS_1, M104, 61),
        Triple(Campus.CAMPUS_1, M105, 53),
        Triple(Campus.CAMPUS_1, J201, 41),
        Triple(Campus.CAMPUS_1, S217, 37),
        Triple(Campus.CAMPUS_2, B504, 51),
        Triple(Campus.CAMPUS_2, P203, 30),
        Triple(Campus.CAMPUS_2, P204, 41),
        Triple(Campus.CAMPUS_2, C112, 41),
        Triple(Campus.CAMPUS_2, C113A, 55),
        Triple(Campus.CAMPUS_2, C113B, 42),
    )

    private const val WIN = "Windows10 (64bit)"
    private const val HWP24 = "한글 2024"
    private const val HWP22 = "한글 2022"
    private const val OFFICE = "MS-Office 2021 LTSC"
    private const val ZIP = "알집/알씨"
    private const val ACROBAT = "Acrobat Reader"
    const val SPSS = "SPSS 30"
    private const val CHROME = "크롬"
    private const val ZOOM = "줌 자동번역(강의자)"
    private const val PS = "포토샵 CC 2024"
    private const val AI = "일러스트 CC 2024"
    private const val ID = "인디자인 CC 2024"
    private const val PR24 = "프리미어 CC 2024"
    private const val PR25 = "프리미어 CC 2025"
    private const val AE = "에프터이펙트 CC 2024"
    const val R = "R"
    private const val PY = "파이썬"
    private const val CAD = "캐드"
    private const val RHINO = "라이노 6"
    /** 신청서 #54에서 설치를 요청한 프로그램. 어느 실습실에도 없다. */
    const val AMOS = "AMOS"

    private val ADOBE = listOf(PS, AI, ID, PR24, AE)

    /** 실습실 시간표(xlsx) 머리의 설치 프로그램. 모두 '기본 제공'. (B203의 '프띠'는 알 수 없어 뺐다) */
    val PROGRAMS_BY_ROOM: Map<String, List<String>> = mapOf(
        M103 to listOf(WIN, HWP24, OFFICE, ZIP, ACROBAT, SPSS, CHROME, ZOOM) + ADOBE,
        M104 to listOf(WIN, HWP24, OFFICE, ZIP, ACROBAT, R, CHROME, PY) + ADOBE,
        M105 to listOf(WIN, HWP24, OFFICE, ZIP, ACROBAT, SPSS, CHROME, R) + ADOBE,
        J201 to listOf(WIN, OFFICE, ZIP, ACROBAT, SPSS, CHROME, PS, AI, ID, PR25, AE),
        S217 to listOf(WIN, HWP22, OFFICE, ZIP, ACROBAT, SPSS, CHROME, PY) + ADOBE,
        B504 to emptyList(),
        P203 to listOf(WIN, HWP22, OFFICE, ZIP, ACROBAT, CHROME) + ADOBE,
        P204 to listOf(WIN, HWP22, OFFICE, ZIP, ACROBAT, SPSS, CHROME, PY) + ADOBE,
        C112 to listOf(WIN, HWP22, OFFICE, ZIP, ACROBAT, CAD, CHROME),
        C113A to listOf(WIN, HWP22, OFFICE, ZIP, ACROBAT, SPSS, CHROME) + ADOBE,
        C113B to listOf(WIN, HWP22, OFFICE, ZIP, ACROBAT, SPSS, CHROME, RHINO) + ADOBE,
    )

    val ALL_PROGRAMS: List<String> = (PROGRAMS_BY_ROOM.values.flatten() + AMOS).distinct()

    // ---------------------------------------------------------------------
    //  정규수업(PDF): 9/1~12/21 매주
    // ---------------------------------------------------------------------

    private const val REGULAR_APPLIED = "2026-09-01"

    private fun regular(name: String, section: String, prof: String, code: String, vararg slots: List<Slot>, reason: String? = null) =
        UsageSeed(
            no = null, type = REGULAR_CLASS, name = "$name (${section}분반)", user = prof, dept = null, headcount = null,
            contact = null, applied = date(REGULAR_APPLIED), slots = slots.toList().flatten(),
            memo = "학수번호 $code-$section", suppressReason = reason,
        )

    private fun term(room: String, days: String, time: String) = weekly(room, days, "9/1", "12/21", time)

    private const val SATURDAY_DOUBLE = "실습실 시간표 메모: 백주년 504 는 토요일에 수업 2개씩 겹침"

    val REGULAR: List<UsageSeed> = listOf(
        // 명신관 103
        regular("AI와융합비즈니스", "001", "라돋보기", "21105446", term(M103, "화목", "10:30-11:45")),
        regular("모바일로배우는영상제작", "001", "연해마", "21105793", term(M103, "월수", "12:00-13:15")),
        regular("경영과학2", "001", "목징검다리", "21100752", term(M103, "화목", "13:30-14:45")),
        regular("경영과학2", "002", "목징검다리", "21100752", term(M103, "화목", "15:00-16:15")),
        // 명신관 104
        regular("시스템보안", "001", "송산양", "21105590", term(M104, "화목", "10:30-11:45")),
        regular("디지털논리회로", "001", "순부엉이", "21001710", term(M104, "수", "10:30-11:45")),
        regular("기초해킹실습", "001", "송산양", "21105937", term(M104, "화목", "12:00-13:50")),
        regular("1인미디어·크리에이터", "001", "갈두루미", "21002520", term(M104, "월수", "13:30-14:45")),
        regular("대중문화비평글쓰기", "001", "갈두루미", "21102379", term(M104, "월수", "15:00-16:15")),
        regular("CAD및3D프린팅(캡스톤디자인)", "001", "서문북극곰", "21102983", term(M104, "금", "13:00-16:50")),
        // 명신관 105
        regular("환대산업정보분석", "001", "섭달팽이", "21050223", term(M105, "월수", "12:00-13:15")),
        regular("기초통계방법및연구", "001", "빈찻주전자", "21003085", term(M105, "월수", "13:30-14:45")),
        regular("재무빅데이터분석", "001", "묘무지개", "21105502", term(M105, "화목", "10:30-11:45")),
        regular("네트워크사회와고급데이터분석", "001", "단까치", "21102381", term(M105, "화목", "15:00-16:15")),
        regular("환대산업빅데이터분석및디지털마케팅", "001", "섭달팽이", "21100678", term(M105, "목", "12:00-14:50")),
        regular("논리및논술(상업)", "001", "성오리너구리", "21103518", term(M105, "목", "17:00-19:50")),
        regular("상업교재연구및지도법", "001", "성오리너구리", "21103515", term(M105, "금", "17:00-19:50")),
        // 백주년 504: 토요일
        regular("사례연구", "001", "경수달", "21105347", term(B504, "토", "09:00-13:50")),
        regular("HR DATA ANALYSIS I(인사데이터분석I)", "001", "소고라니", "21105350", term(B504, "토", "09:00-13:50"), reason = SATURDAY_DOUBLE),
        regular("성과와보상관리론", "001", "사모래시계", "21105355", term(B504, "토", "14:00-18:50")),
        regular("기업윤리와ESG", "001", "곽참새", "21105353", term(B504, "토", "14:00-18:50"), reason = SATURDAY_DOUBLE),
        // 순헌관 217
        regular("고급통계학", "001", "궁코끼리", "21102436", term(S217, "화", "10:00-12:50")),
        regular("커뮤니케이션연구방법론II", "001", "방색종이", "21020844", term(S217, "화", "14:00-16:50")),
        regular("통계와융합연구II", "001", "선제비", "21022264", term(S217, "금", "16:00-18:50")),
        // 진리관 201
        regular("행정계량분석", "001", "도도토리", "21000926", term(J201, "월수", "13:30-14:45")),
        regular("미디어데이터분석", "001", "방색종이", "21002523", term(J201, "월수", "15:00-16:15")),
        regular("미디어데이터분석", "002", "돈솔방울", "21002523", term(J201, "수", "16:30-19:20")),
        regular("고급심리통계분석II", "001", "여소라", "21105949", term(J201, "월", "17:00-19:50")),
        regular("인공지능산업체특강(캡스톤디자인)", "001", "미눈사람", "21105589", term(J201, "수", "10:00-12:50")),
        regular("사회복지조사론", "001", "매풍차", "21023403", term(J201, "목", "18:40-21:10")),
        regular("양적연구방법론I", "001", "복호루라기", "21021419", term(J201, "금", "10:00-12:50")),
        // 창학 B112
        regular("화학정보학", "001", "담해바라기", "21104896", term(C112, "월", "09:00-10:50"), term(C112, "금", "13:00-14:50")),
        regular("화학정보학", "002", "담해바라기", "21104896", term(C112, "월", "11:00-12:50"), term(C112, "금", "15:00-16:50")),
        // 창학 B113-A
        regular("데이터사이언스", "001", "감너구리", "21104908", term(C113A, "월", "09:00-10:50"), term(C113A, "수", "11:00-12:50")),
        regular("데이터사이언스", "002", "감너구리", "21104908", term(C113A, "월", "11:00-12:50"), term(C113A, "수", "09:00-10:50")),
        regular("약학자료분석학", "001", "시꿀벌", "21105789", term(C113A, "금", "14:00-15:50")),
        // 창학 B113-B
        regular("인공지능계산화학실습", "001", "금올빼미", "21105602", term(C113B, "월수", "15:00-16:50")),
        regular("3D CAD Ⅱ", "001", "당민들레", "21003664", term(C113B, "금", "14:00-16:50")),
        // 프라임관 B204
        regular("서양화미디어연구Ⅱ", "001", "엄조개", "21003526", term(P204, "월", "10:00-12:50")),
        regular("화학공장설계(캡스톤디자인)", "001", "마우체통", "21103803", term(P204, "월수", "15:00-16:15")),
        regular("PYTHON기초", "001", "길반딧불", "21105018", term(P204, "월", "18:20-21:20")),
        regular("신소재물리프로그래밍", "001", "노펭귄", "21001868", term(P204, "화목", "10:00-11:50")),
        regular("화공전산", "001", "안메뚜기", "21103949", term(P204, "화목", "12:00-13:15")),
        regular("반도체물성시뮬레이션", "001", "노펭귄", "21102893", term(P204, "화목", "15:00-16:15")),
        regular("시스템생물정보분석", "001", "봉실타래", "21003018", term(P204, "화목", "16:30-17:45")),
        regular("AI활용:공예디지털브랜딩", "001", "아나비", "21105943", term(P204, "수", "10:00-12:50")),
        regular("한국화미디어연구Ⅱ", "001", "염문어", "21104232", term(P204, "금", "10:00-12:50")),
        // 프라임관 B203
        regular("공예CADⅡ", "004", "대단풍잎", "21003351", term(P203, "월", "14:00-16:50")),
        regular("AI융합교육동향과이슈", "001", "변은방울", "21105011", term(P203, "월", "18:20-21:20")),
        regular("텍스타일패턴랩(캡스톤디자인)", "001", "낭청설모", "21104889", term(P203, "수", "14:00-16:50")),
        regular("AI융합교육프로그램설계와개발", "001", "공딱따구리", "21105008", term(P203, "수", "18:20-21:20")),
        regular("공예CADⅡ", "001", "승비둘기", "21003351", term(P203, "목", "14:00-16:50")),
        regular("공예CADⅡ", "003", "부책갈피", "21003351", term(P203, "금", "14:00-16:50")),
    )

    // ---------------------------------------------------------------------
    //  사용신청서(#번호)와 실습실 시간표에만 있는 일정
    // ---------------------------------------------------------------------

    private const val UNKNOWN_USER = "미기재"
    private const val TIMETABLE_APPLIED = "2026-09-07"
    private const val TIMETABLE_ONLY = "신청서 없음 — 실습실 시간표에만 있음"

    /** 사용신청서 1건. [writer]는 작성자, [prof]는 담당 교수(사용자). */
    private fun app(
        no: Int, type: UsageType, name: String, writer: String, dept: String?, headcount: Int?, contact: String,
        applied: String, prof: String, slots: List<Slot>, programs: List<String> = emptyList(), note: String? = null,
        keep: Boolean = false, canceled: Boolean = false,
    ) = UsageSeed(
        no = no, type = type, name = name, user = prof, applicant = writer, dept = dept, headcount = headcount, contact = contact,
        applied = date(applied), slots = slots, programs = programs,
        memo = listOfNotNull("신청서 #$no", note).joinToString(" · "),
        suppressReason = if (keep) SAME_TIMETABLE else null, keepConflicts = keep, canceled = canceled,
    )

    /** 실제로 겹치지만 자료에 함께 적혀 있어 그대로 넣는 경우의 저장 사유(저장한 뒤 무시를 푼다). */
    private const val SAME_TIMETABLE = "실습실 시간표에 함께 적혀 있음"

    private fun timetableOnly(type: UsageType, name: String, dept: String?, slots: List<Slot>, note: String? = null) = UsageSeed(
        no = null, type = type, name = name, user = UNKNOWN_USER, dept = dept, headcount = null, contact = null,
        applied = date(TIMETABLE_APPLIED), slots = slots, memo = listOfNotNull(TIMETABLE_ONLY, note).joinToString(" · "),
    )

    private const val NSS = "논리적사고와소프트웨어 중간/기말고사"

    val APPLICATIONS: List<UsageSeed> = listOf(
        app(1, NON_REGULAR_CLASS, "AI활용 비즈니스 마스터 클래스(8,9,10,11기)", "배딸기", "미래교육원 교학팀", 28, "7101234", "2026-07-30", "길병아리",
            weekly(C113A, "수", "9/2", "12/30", "13:00-18:00")),
        app(2, NON_REGULAR_CLASS, "AI ART 뇌건강지도사과정", "안신호등", "미래교육원 교학팀", 30, "7101285", "2026-07-30", "한비행기",
            weekly(C113B, "목", "9/10", "11/19", "16:00-21:00"), note = "신청서 창학 B113-A → 실습실 시간표 기준 B113-B"),
        app(3, NON_REGULAR_CLASS, "AI ART 뇌건강지도사과정 기초", "위거북이", "미래교육원 교학팀", 30, "7101336", "2026-08-10", "문호떡",
            weekly(C113B, "목", "9/10", "11/19", "14:00-16:00"), note = "신청서 창학 B113-A → 실습실 시간표 기준 B113-B"),
        app(4, NON_REGULAR_CLASS, "[동네배움터] 뇌건강을 위한 AI 아트 작품 만들기", "지수박", "미래교육원 교학팀", 15, "7101387", "2026-03-18", "유빗자루",
            weekly(C113A, "화", "9/1", "9/22", "18:30-21:30")),
        app(5, NON_REGULAR_CLASS, "자격취득단기특강_컴퓨터활용능력2급", "왕개구리", "대학일자리플러스센터", 45, "7101438", "2026-08-04", "배감자",
            weekly(M103, "월화수목금", "9/14", "9/18", "17:00-21:00"), note = "신청서 '9/14(월), 9/18(금)' → 실습실 시간표 '9/14 ~ 9/18' 기준 5일"),
        app(6, NON_REGULAR_CLASS, "미래교육원 만학도반 PC 지원", "도젤리", "미래교육원 교학팀", 30, "7101489", "2026-08-05", "편만두",
            weekly(C113B, "월", "9/7", "12/28", "09:00-13:00"), note = "인원 '30 내외'"),
        app(7, NON_REGULAR_CLASS, "미래교육원 만학도반 PC 지원", "맹상어", "미래교육원 교학팀", 30, "7101540", "2026-08-05", "은문어",
            weekly(C113A, "월", "9/7", "12/28", "13:00-21:00"), note = "인원 '30 내외'"),
        app(8, NON_REGULAR_CLASS, "2026 서울 초/중등 영어교사 연수", "심새우", "특수대학원 교학팀", 30, "7101591", "2026-08-14", "진숟가락",
            weekly(P203, "토", "10/17", "11/14", "08:30-16:00") + weekly(P204, "토", "10/17", "11/14", "08:30-16:00"),
            note = "입시 등으로 사용 불가할 경우 확인되는 대로 연락 바람 · 초소 제출 완료"),
        app(9, NON_REGULAR_CLASS, "모바일로 배우는 영상제작 (리허설)", "임도토리", "융합국제학부", 2, "7101642", "2026-08-18", "홍이불",
            on(M103, "8/31", "10:00-12:00") + on(M103, "9/2", "11:00-12:00"), note = "실습실 시간표에는 9/2 리허설만 있음"),
        app(10, NON_REGULAR_CLASS, "교직 적성 및 인성 검사", "구솔방울", "교육대학원 교학팀", 60, "7101693", "2026-08-18", "나낙타",
            on(M104, "10/22 10/23", "17:00-20:30"), note = "인원 '회차당 60'"),
        app(11, NON_REGULAR_CLASS, "교직이수자 교직 적성 및 인성 검사", "이병아리", "교원양성센터", 50, "7101744", "2026-08-19", "황강아지",
            on(J201, "12/4", "15:00-18:00")),
        app(12, NON_REGULAR_CLASS, "교직이수자 교직 적성 및 인성 검사", "민햄스터", "교원양성센터", 50, "7101795", "2026-08-19", "원다람쥐",
            on(M104, "12/3", "15:00-18:00")),
        app(13, NON_REGULAR_CLASS, "사회복지자료분석론", "양오징어", "사회복지학과", 25, "7101846", "2026-08-19", "염냉장고",
            on(J201, "8/29 9/12", "10:00-16:00"), note = "실습실 시간표에는 9/12만 있음 · 초소 제출 완료"),
        app(14, NON_REGULAR_CLASS, "고급통계학 사회심리학과 대학원 종합시험", "천키보드", "사회심리학과", 7, "7101897", "2026-08-19", "설기차",
            on(J201, "9/10", "09:00-12:30"), note = "실습실 시간표에 없음 — 신청서 구분(정규수업 외)대로 정규 외"),
        app(15, BLOCK, "제26회 TOPCIT 정기평가", "오빗자루", "SW중심대학사업단", null, "7101948", "2026-08-24", "현지우개",
            on(M103, "10/10", "07:00-13:00") + on(M104, "10/10", "07:00-13:00") + on(M105, "10/10", "07:00-13:00"),
            note = "시간표 칸 09:30-12:00, 시간표 메모·신청서 오전 7~13시 → 07:00-13:00 · 고장 PC 확인 · 초소 제출 완료"),
        app(16, NON_REGULAR_CLASS, "음악치료진단평가", "우우산", "임상음악치료학과", 15, "7101999", "2026-08-26", "원거북이",
            weekly(J201, "목", "12/3", "12/17", "14:00-17:00"), programs = listOf(SPSS),
            note = "신청 명신관 104 10/15~12/17 → 진리관 201 재배정, 실습실 시간표에는 12/3~12/17만 있음 (비고 '취소됨')"),
        app(17, NON_REGULAR_CLASS, "음악치료개별주제연구", "소강아지", "임상음악치료학과", 15, "7102050", "2026-08-26", "고참새",
            weekly(P204, "목", "10/15", "12/17", "18:00-20:00"), programs = listOf(SPSS), note = "신청 명신관 104 → 프라임관 B204 재배정"),
        app(18, NON_REGULAR_CLASS, "약학실습 4", "차양파", "약학부", 30, "7102101", "2026-08-26", "맹고슴도치",
            on(C112, "9/3 9/10 10/8 10/15", "09:00-18:00"), note = "신청 명신관 104 → 9/3 창학 B112로 변경"),
        app(19, NON_REGULAR_CLASS, "실무 AI TOOL 특강", "허사슴", "경력개발처 대학일자리플러스센터", 30, "7102152", "2026-08-26", "권앵무새",
            on(J201, "11/14 12/29", "10:00-18:00"), note = "초소 제출 완료"),
        app(20, NON_REGULAR_CLASS, "토픽 시험 단체 접수", "송나비", "유학생서비스팀", 40, "7102203", "2026-08-27", "어식빵",
            on(B504, "9/1 9/15", "09:00-11:00"), note = "행정 부서 대관 (외부 대관 아님)"),
        app(21, NON_REGULAR_CLASS, "사회복지조사론", "전코끼리", "사회복지학과", 5, "7102254", "2026-09-01", "유코끼리",
            on(J201, "10/24", "10:00-16:00"), note = "10/18(일)로 바꿔 재제출(#34) — 이 신청은 취소", canceled = true),
        app(22, NON_REGULAR_CLASS, "사회조사방법", "원고구마", "가족자원경영학과", 9, "7102305", "2026-09-01", "주미어캣",
            weekly(J201, "화", "10/27", "12/1", "16:30-19:20"), programs = listOf(SPSS),
            note = "신청서 '10/27, 12/1(화) 16:00~19:20' → 실습실 시간표 '10/27~12/1 (화) 16:30~19:20' 기준"),
        app(23, NON_REGULAR_CLASS, "신입생미래설계(004)", "옥청소기", "융합국제학부", 41, "7102356", "2026-09-01", "위오리",
            on(M104, "10/28 11/2", "16:30-17:45")),
        app(24, NON_REGULAR_CLASS, "신입생미래설계(003)", "오판다", "융합국제학부", 41, "7102407", "2026-09-01", "송오징어",
            on(M103, "10/28 11/2", "16:30-17:45")),
        app(25, NON_REGULAR_CLASS, "신입생미래설계(002)", "곽붕어빵", "융합국제학부", 41, "7102458", "2026-09-01", "용고양이",
            on(M103, "10/27 10/29", "12:00-13:15")),
        app(26, NON_REGULAR_CLASS, "신입생미래설계(001)", "진의자", "융합국제학부", 37, "7102509", "2026-09-01", "조호랑이",
            on(M104, "10/28 11/2", "12:00-13:15"), note = "순헌관 217 요청 → 명신관 104 배정"),
        app(27, NON_REGULAR_CLASS, "청년취업사관학교 AI 핵심과정", "제장갑", "인재개발팀", 25, "7102560", "2026-09-08", "표판다",
            weekly(S217, "월수목", "11/1", "2/25", "09:00-18:00"), note = "신청 10/1~2/25 → 9/17에 사용시작일 11/1로 변경"),
        app(28, NON_REGULAR_CLASS, "청년취업사관학교 대학특성화분야 과정", "구감자", "인재개발팀", 25, "7102611", "2026-09-08", "류버스",
            weekly(B504, "수목금", "11/1", "2/25", "09:00-18:00"), note = "신청 10/1~2/25 → 9/18에 사용시작일 11/1로 변경"),
        app(29, NON_REGULAR_CLASS, "청년취업사관학교 AI 융합과정", "이식빵", "인재개발팀", 25, "7102662", "2026-09-08", "송연필",
            weekly(C112, "수", "11/1", "2/25", "09:00-18:00") + weekly(C113A, "화목", "11/1", "2/25", "09:00-18:00"),
            note = "신청 10/1~2/25(월,수,목) → 9/18 사용시작일 11/1, 9/19 창학 B112(수)·B113-A(화,목)로 배정"),
        app(30, NON_REGULAR_CLASS, "교수법 워크숍", "길토끼", "교수학습센터", 50, "7102713", "2026-09-08", "표주전자",
            on(M104, "10/1", "14:30-16:30"), note = "인원 '50 내외'"),
        app(32, NON_REGULAR_CLASS, "교육심리검사및측정", "노달팽이", "교육학부", 25, "7102815", "2026-09-14", "은우산",
            on(J201, "11/24 11/26 12/1 12/3", "10:30-11:45"), programs = listOf(SPSS)),
        app(33, NON_REGULAR_CLASS, "화학공장설계 보충수업", "함참새", "화공생명공학부", 22, "7102866", "2026-09-09", "이상어",
            weekly(P204, "금", "9/14", "12/21", "13:00-18:00"), note = "신청서 번호 뒷자리 5959 오타"),
        app(34, NON_REGULAR_CLASS, "사회복지조사론", "위기차", "사회복지학과", 5, "7102917", "2026-09-14", "권꽃게",
            on(J201, "10/18", "10:00-16:00"), note = "9/1 신청(#21)의 날짜를 바꿔 재제출 · 초소 제출 완료"),
        app(35, EXAM_RENTAL, "상담심리학 중간고사", "양국자", "음악치료학과", 20, "7102968", "2026-09-09", "신멸치",
            on(C113A, "10/24", "14:30-16:30"), note = "신청서 14:00~16:30 → 실습실 시간표 14:30~16:30 · 초소 제출 완료"),
        app(36, EXAM_RENTAL, "특수아동음악치료 중간고사", "은꽃게", "음악치료대학원 임상음악치료학과", 20, "7103019", "2026-09-17", "왕베개",
            on(C113B, "10/7", "18:00-20:00")),
        app(37, EXAM_RENTAL, NSS, "원사과", "SW중심대학사업단", 40, "7103070", "2026-09-17", "강칫솔",
            weekly(M103, "목", "10/22", "10/29", "09:00-10:00") + weekly(M103, "목", "10/22", "10/29", "17:00-21:00") +
                weekly(M103, "금", "10/23", "10/30", "09:00-21:00") +
                weekly(M103, "월", "12/7", "12/14", "09:00-11:00") + weekly(M103, "월", "12/7", "12/14", "14:00-21:00") +
                weekly(M103, "화", "12/8", "12/15", "09:00-10:00") + weekly(M103, "화", "12/8", "12/15", "17:00-21:00") +
                weekly(M103, "수", "12/9", "12/16", "09:00-11:00") + weekly(M103, "수", "12/9", "12/16", "14:00-21:00") +
                weekly(M103, "목", "12/10", "12/17", "09:00-10:00") + weekly(M103, "목", "12/10", "12/17", "17:00-21:00") +
                weekly(M103, "금", "12/11", "12/18", "09:00-21:00"),
            note = "인원 '시간당 40' · 중간고사 기간 목·금만 사용(9/28) · 시간은 실습실 시간표 기준"),
        app(39, EXAM_RENTAL, NSS, "라젓가락", "SW중심대학사업단", 40, "7103172", "2026-09-17", "한딸기",
            weekly(M105, "월", "10/19", "11/2", "09:00-12:00") + weekly(M105, "월", "10/19", "11/2", "15:00-21:00") +
                weekly(M105, "화", "10/20", "11/3", "09:00-10:00") + weekly(M105, "화", "10/20", "11/3", "12:00-15:00") +
                weekly(M105, "화", "10/20", "11/3", "17:00-21:00") + weekly(M105, "수", "10/21", "10/28", "09:00-12:00"),
            note = "인원 '시간당 40' · 중간고사 기간 월·화·수만 사용(9/28) · 기말고사 11, 18(금) 취소(10/12) · 실습실 시간표에 기말 시간이 없어 중간고사만 넣음"),
        app(40, EXAM_RENTAL, NSS, "설가로등", "SW중심대학사업단", 40, "7103223", "2026-09-17", "한양말",
            weekly(B504, "월", "10/19", "10/26", "09:00-20:00") + weekly(B504, "월", "12/7", "12/14", "09:00-20:00") +
                weekly(B504, "화", "10/20", "10/27", "09:00-20:00") + weekly(B504, "화", "12/8", "12/15", "09:00-20:00") +
                weekly(B504, "수", "10/21", "10/28", "09:00-18:00") + weekly(B504, "수", "12/9", "12/16", "09:00-18:00") +
                weekly(B504, "목", "10/22", "10/29", "09:00-20:00") + weekly(B504, "목", "12/10", "12/17", "09:00-20:00") +
                weekly(B504, "금", "10/23", "10/30", "09:00-18:00") + weekly(B504, "금", "12/11", "12/18", "09:00-18:00"),
            note = "인원 '시간당 40' · 신청서 중간 10/19~10/29, 기말 12/7~12/17 → 실습실 시간표 기준 (10/30, 12/18 포함)", keep = true),
        app(41, EXAM_RENTAL, "이것이뮤지엄이다 중간고사", "도호떡", "문화관광학전공", null, "7103274", "2026-09-21", "나가로등",
            on(J201, "10/23", "18:00-21:00")),
        app(42, EXAM_RENTAL, "스포츠AI미래 중간/기말고사", "허다람쥐", "체육교육과", 38, "7103325", "2026-09-30", "길당근",
            on(C113B, "10/21 12/9", "13:00-14:50")),
        app(43, NON_REGULAR_CLASS, "AI 바이브코딩 입문과정", "반기린", "SW중심대학사업단", 30, "7103376", "2026-10-06", "백양파",
            weekly(M103, "화수목금", "11/17", "11/20", "17:00-21:00")),
        app(44, NON_REGULAR_CLASS, "AI 바이브코딩 심화과정", "어책상", "SW중심대학사업단", 30, "7103427", "2026-10-06", "남붕어빵",
            weekly(M103, "화수목금", "11/24", "11/27", "17:00-21:00")),
        app(45, EXAM_RENTAL, "신흥안보와국제개발 중간고사", "윤얼룩말", "글로벌협력전공", 50, "7103478", "2026-10-07", "금포도",
            on(C112, "10/22", "10:00-11:45") + on(C113B, "10/22", "10:00-11:45"), note = "창학 B112, B113-B 에 절반씩"),
        app(46, NON_REGULAR_CLASS, "약학실습4", "백냄비", "약학부", 18, "7103529", "2026-10-08", "민세탁기",
            on(C113B, "11/26", "09:00-13:00") + on(C113B, "11/26", "14:00-18:00"), note = "신청서 09:00~18:00 → 실습실 시간표 09~13, 14~18시"),
        app(47, NON_REGULAR_CLASS, "약학실습4", "서세탁기", "약학부", 18, "7103580", "2026-10-08", "유토끼",
            on(C113B, "12/3", "09:00-13:00") + on(C113B, "12/3", "14:00-18:00"), note = "신청서 09:00~18:00 → 실습실 시간표 09~13, 14~18시"),
        // #48은 원래 시간(10:30-12:00)으로 넣고 [applyChanges]에서 연장한다.
        app(48, EXAM_RENTAL, "행정행태론 중간고사", "은너구리", "행정학과", 20, "7103631", "2026-10-08", "하너구리",
            on(J201, "10/20", "10:30-12:00"), note = "원래 10:30-12:00, 10/13 연장 요청 → 09:30-14:00"),
        app(49, NON_REGULAR_CLASS, "인력개발연구방법론", "공호박", "행정학과", 20, "7103682", "2026-10-12", "서갈매기",
            weekly(S217, "수", "10/14", "12/30", "18:00-21:30"), programs = listOf(SPSS)),
        app(50, NON_REGULAR_CLASS, "AI 활용 글로벌 학업동행 멘토링", "탁오이", "유학생서비스팀", 40, "7103733", "2026-10-16", "나사슴",
            weekly(B504, "화", "11/3", "11/17", "17:00-19:00")),
        app(51, EXAM_RENTAL, "음악치료학과 기말고사", "함갈매기", "음악치료학과", 21, "7103784", "2026-10-16", "나오이",
            on(C112, "12/12", "09:00-12:00") + on(C113A, "12/12", "10:00-11:00"),
            note = "실습실 시간표에 창학 B113-A 10:00-11:00 도 있음 · 초소 제출 완료"),
        app(52, NON_REGULAR_CLASS, "사회복지조사론", "은트럭", "사회복지학과", 5, "7103835", "2026-10-23", "공젤리",
            on(J201, "11/1", "10:00-16:00"), note = "초소 제출 완료"),
        app(53, EXTERNAL_RENTAL, "의료기기평가인증원 담당자교육", "원리모컨", "관재팀/쉐어잇", 25, "7103886", "2026-10-28", "양수박",
            on(C112, "11/5", "13:00-17:00"), note = "외부대관"),
        app(54, NON_REGULAR_CLASS, "통계와 융합연구2", "남선풍기", "아동복지학과", 7, "7103937", "2026-11-03", "진김밥",
            on(J201, "11/20 11/27", "16:00-18:50"), programs = listOf(SPSS, AMOS),
            note = "인원 '6+1' · 신청서 11/20 → 실습실 시간표 11/20, 11/27 · SPSS 및 AMOS 설치 요망"),
        app(55, EXAM_RENTAL, "특수아동음악치료 기말고사", "라가방", "임상음악치료학과", 20, "7103988", "2026-11-04", "심공책",
            on(C113B, "12/2", "18:00-20:00")),
        app(56, NON_REGULAR_CLASS, "기후환경연구및조사방법론", "정비행기", "기후환경에너지학과(일반대학원)", 5, "7104039", "2026-11-04", "선호박",
            on(J201, "11/12 11/19", "13:00-16:00"), programs = listOf(SPSS, R), note = "SPSS, R 사용 · R 설치 관련 메일 확인"),
        app(57, EXTERNAL_RENTAL, "한국부동산원 데이터아카데미", "왕오리", "관재팀/쉐어잇", 40, "7104090", "2026-11-04", "우고구마",
            weekly(M103, "화수목", "12/1", "12/3", "17:00-22:00"), note = "외부대관"),
        app(59, NON_REGULAR_CLASS, "상담심리학 기말고사", "하버스", "음악치료학과", 10, "7104192", "2026-11-04", "손사과",
            on(M103, "12/5", "11:00-13:00"), note = "실습실 시간표 칸이 노란색(대여) · 초소 제출 완료"),
        app(60, NON_REGULAR_CLASS, "미래인재전략", "황바나나", "임상음악치료학과", null, "7104243", "2026-11-11", "류택시",
            on(M104, "11/16", "12:00-13:15")),
        app(61, NON_REGULAR_CLASS, "디자인지식재산스튜디오", "반호랑이", "산업디자인과", 15, "7104294", "2026-11-11", "석키보드",
            on(P203, "11/18", "10:00-13:00"), note = "확정 메일 회신 요청 (완료)"),
        app(62, NON_REGULAR_CLASS, "아동학 보육과정", "육주전자", "미래교육원 교학팀", 20, "7104345", "2026-11-11", "왕고등어",
            on(C113B, "11/18", "12:00-15:00"), note = "인원 '20명 내외'"),
        app(63, EXAM_RENTAL, "논리적사고와소프트웨어 기말고사", "국지우개", "SW중심대학사업단", 40, "7104396", "2026-11-12", "손젓가락",
            on(M103, "12/21", "09:00-21:00"), note = "인원 '시간당 40' · 16주차 정규수업이 진행되지 않아 풀타임 대여로 변경"),
        app(64, NON_REGULAR_CLASS, "레크리에이션활동", "왕옥수수", "체육교육과", 25, "7104447", "2026-11-16", "편시계",
            on(C112, "11/17 11/24", "09:00-12:00")),
        app(65, NON_REGULAR_CLASS, "음악치료개별주제연구", "위고양이", "임상음악치료학과", 11, "7104498", "2026-11-16", "강청소기",
            on(P204, "11/18", "20:00-22:00")),
        app(66, NON_REGULAR_CLASS, "영유아교육논문작성법", "국낙타", "SE영유아교육학과", 10, "7104549", "2026-11-17", "추새우",
            on(P204, "12/5", "13:00-17:00"), note = "초소 제출 완료"),
        app(67, NON_REGULAR_CLASS, "연구성과 분석 이해", "은베개", "평가팀", 15, "7104600", "2026-11-11", "육얼룩말",
            on(S217, "11/27", "09:00-12:00"), note = "인원 '10~15' · 신청서 9:30~12:00 → 실습실 시간표 09:00~12:00"),
        app(68, NON_REGULAR_CLASS, "첨단공학인의 밤", "백냉장고", "첨단공학부", 25, "7104651", "2026-11-16", "위가방",
            on(M105, "12/16", "13:30-21:00"), note = "신청서 13:30~18:00 → 실습실 시간표 13:30~21:00", keep = true),
        app(69, NON_REGULAR_CLASS, "국가고시 예비 모의고사", "어고슴도치", "약학부", 10, "7104702", "2026-11-19", "윤트럭",
            on(C113A, "12/13 12/27", "08:30-17:00"), note = "신청서 9:00~17:00 → 실습실 시간표 8:30~17:00 · 초소 제출 완료"),
        app(70, EXAM_RENTAL, "음악심리치료", "윤우체통", "임상음악치료학과", 21, "7104753", "2026-11-18", "황달팽이",
            on(C113B, "12/9", "18:00-20:00")),
        app(71, EXAM_RENTAL, "음악치료학개론", "최앵무새", "임상음악치료학과", 21, "7104804", "2026-11-18", "오개구리",
            on(C113B, "12/10", "18:00-20:00")),
        app(72, NON_REGULAR_CLASS, "자격취득단기특강_SQLD", "원미어캣", "대학일자리플러스센터", 45, "7104855", "2026-11-23", "강냄비",
            weekly(M103, "월화수목금", "1/4", "1/15", "13:00-17:00"),
            note = "2학기 실습실 시간표에는 없음 — 겨울 시간표 기준(겨울 시간표에는 '인재개발팀'으로 적힘)"),
        // #73(모바일로배우는영상제작 11/25~12/14 11:00~14:00)은 정규수업의 날짜별 변경으로 [applyChanges]에서 넣는다.
        app(74, NON_REGULAR_CLASS, "교육학개론 온라인 기말고사", "옥칫솔", "교육학부", 15, "7104957", "2026-11-30", "명옥수수",
            on(J201, "12/14", "10:00-11:00")),
        app(75, NON_REGULAR_CLASS, "법학부 27-1학기 과목 개설 강의실 배정", "반자전거", "법학부", 17, "7105008", "2026-11-30", "탁솔방울",
            on(J201, "12/15", "09:00-11:30")),
        app(76, NON_REGULAR_CLASS, "행정행태론 정규수업", "하부엉이", "행정학과", 16, "7105059", "2026-12-01", "구책상",
            on(J201, "12/10", "10:30-12:00")),
        app(77, NON_REGULAR_CLASS, "인사행정론 기말고사", "곽양말", "행정학과", 41, "7105110", "2026-12-01", "임사탕",
            on(P204, "12/10", "13:30-15:00")),
        app(78, NON_REGULAR_CLASS, "외국인 유학생 토픽 시험 단체 접수", "채이불", "유학생서비스팀", 30, "7105161", "2026-12-02", "구지하철",
            on(C112, "12/8", "09:00-11:00")),
        app(79, NON_REGULAR_CLASS, "힌밤운동", "심만두", "체육교육과", 25, "7105212", "2026-12-04", "표도토리",
            on(P203, "12/7", "09:00-11:00"), note = "인원 '20~25' · 실습실 시간표에는 '레크리에이션활동 09:00-11:00' · 신청서 9:00~12:00"),

        // 실습실 시간표에만 있는 일정
        timetableOnly(EXAM_RENTAL, "TOPCIT 세팅", "SW중심대학사업단",
            on(M103, "10/6", "12:00-13:00") + on(M105, "10/6", "12:00-13:00") + on(M104, "10/6", "14:00-16:00"),
            note = "명신관 104 칸이 초록색(시험)"),
        timetableOnly(EXAM_RENTAL, "SNOWCHAT", null, on(M103, "11/13", "17:00-19:00") + on(M104, "11/13", "17:00-19:00")),
        timetableOnly(NON_REGULAR_CLASS, "영유아교육학과", "영유아교육학과", on(M105, "12/15", "10:30-13:00")),
        timetableOnly(NON_REGULAR_CLASS, "소중대사업단", "소중대사업단", on(J201, "12/15", "12:00-14:00")),
        timetableOnly(NON_REGULAR_CLASS, "경영학부 (시간변경)", "경영학부", on(C112, "12/14", "15:00-18:00")),
        timetableOnly(NON_REGULAR_CLASS, "청년취업사관학교", "인재개발팀", weekly(P203, "화", "12/1", "12/22", "09:00-18:00")),
        timetableOnly(NON_REGULAR_CLASS, "독일어시험", "독일어문학부", on(C112, "9/22 11/12 11/26 12/10", "09:00-18:00"),
            note = "시간표에 '(종일)'로만 적힘 → 09:00-18:00"),
    )

    // ---------------------------------------------------------------------
    //  사용 블록(실습실 시간표의 분홍 칸): 다른 일정 다음에 넣는다.
    // ---------------------------------------------------------------------

    private const val ALL_DAY = "08:00-22:00"
    private val ENTRANCE_EXAM_ROOMS = listOf(M103, M104, M105, J201, S217, B504, P203, P204)

    private fun block(name: String, slots: List<Slot>, note: String? = null) = UsageSeed(
        no = null, type = BLOCK, name = name, user = UNKNOWN_USER, dept = null, headcount = null, contact = null,
        applied = date(TIMETABLE_APPLIED), slots = slots, memo = note, suppressReason = SAME_TIMETABLE, keepConflicts = true,
    )

    val BLOCKS: List<UsageSeed> = listOf(
        block("스노우챗 활용교육",
            on(M103, "10/14", "09:40-11:40") + on(M105, "10/14", "09:40-11:40") +
                on(M103, "10/16", "14:00-16:00") + on(M105, "10/16", "14:00-16:00") + on(P203, "10/20", "10:00-12:00"),
            note = "실습실 시간표 분홍 칸(예약불가사유)"),
        block("전체시간 대여불가 (입학시험)", ENTRANCE_EXAM_ROOMS.flatMap { weekly(it, "목금토일월", "11/19", "11/23", ALL_DAY) },
            note = "11/19(목)~11/23(월), 창학 실습실 제외 · '전체시간'은 08:00-22:00 으로 넣음"),
        block("전체시간 대여불가 (입학시험)", listOf(M103, M104, M105).flatMap { weekly(it, "금토일", "11/27", "11/29", ALL_DAY) },
            note = "11/27(금)~11/29(일), 명신관 · '전체시간'은 08:00-22:00 으로 넣음"),
        block("전체시간 대여불가 (입학시험)", listOf(P203, P204).flatMap { weekly(it, "목금토일월화", "10/1", "10/6", ALL_DAY) },
            note = "10/1(목)~10/6(화), 프라임관 · '전체시간'은 08:00-22:00 으로 넣음"),
        block("대관 불허지정일 (입학전형)", listOf(P203, P204).flatMap { on(it, "1/14", ALL_DAY) },
            note = "르네상스프라자 B203, B204 · '전체시간'은 08:00-22:00 으로 넣음"),
    )

    /** 자료에 있지만 넣지 않은 것과 그 까닭(보고용). */
    val EXCLUDED: List<String> = listOf(
        "#31 약학실습 4 (창학 B112) — 사용 날짜 '9/?' 불분명",
        "#38 논리적사고와소프트웨어 (명신관 104) — 중간고사 취소, 기말고사 시간이 실습실 시간표에 없음",
        "#39 명신관 105 기말고사 — 실습실 시간표에 시간이 없음 (중간고사만 넣음)",
        "#58 청년취업사관학교 AI융합과정 (창학 B113-B 11/9~2/3 화) — 실습실 시간표에 없음. 시간표의 프라임관 B203 12/1~12/22(화) 인재개발팀 일정만 넣음",
        "백주년 504 'sw중심대학사업단 매일 17:00까지 자율학습' — 시작 시각이 없고 범례에 없는 색",
        "실습실 시간표 메모 '논사소 … 아침에 PC 점검 요청', '10/9 컴퓨터 점검 예정' — 예약이 아닌 메모",
        "겨울 시간표의 12/22 이후 청년취업사관학교 강의실 변경 — 2학기 자료가 아님",
    )

    // ---------------------------------------------------------------------
    //  넣기
    // ---------------------------------------------------------------------

    /**
     * 빈 DB에 2026-2학기 예시 데이터를 넣는다. 하나의 트랜잭션이다.
     * [pending]은 아직 결정하지 않은 일정처럼 추가로 넣을 사용(블록 앞에 넣는다).
     */
    fun load(db: OccupyService, pending: List<UsageSeed> = emptyList()): SeedReport = db.transaction {
        (PublicHolidays.YEAR_2026 + PublicHolidays.YEAR_2027).forEach { insertHoliday(it) }
        val loader = SeedLoader(this, insertSemester(SEMESTER), insertRooms(this), insertPrograms(this))
        installPrograms(this)

        REGULAR.forEach(loader::create)
        applyRegularChanges(this, loader.created)
        APPLICATIONS.forEach(loader::create)
        applyChanges(this, loader.created)
        pending.forEach(loader::create)
        BLOCKS.forEach(loader::create)
        loader.report()
    }

    /** [ROOMS]를 넣는다. 반환값은 강의실 이름으로 찾는 표다. */
    fun insertRooms(db: OccupyService): Map<String, ClassroomDTO> = ROOMS.associate { (campus, name, capacity) ->
        name to db.insertClassroom(ClassroomDTO(campus = campus, name = name, capacity = capacity, programs = emptyList()))
    }

    /** [ALL_PROGRAMS]를 넣는다. 반환값은 프로그램 이름으로 찾는 표다. */
    fun insertPrograms(db: OccupyService): Map<String, ProgramDTO> = ALL_PROGRAMS.associateWith { db.insertProgram(ProgramDTO(name = it)) }

    /** 넣어 둔 강의실마다 [PROGRAMS_BY_ROOM]의 프로그램을 ‘기본 제공’으로 설치한다. */
    fun installPrograms(db: OccupyService) {
        val rooms = db.classrooms().associateBy { it.name }
        val programs = db.programs().associateBy { it.name }
        PROGRAMS_BY_ROOM.forEach { (room, names) ->
            names.forEach { db.installProgram(ClassroomProgramDTO(rooms.getValue(room).id, programs.getValue(it).id, InstallType.DEFAULT)) }
        }
    }

    /** 이름이 같은 사용(예: 같은 과목의 여러 신청)을 구분하는 열쇠. */
    fun key(seed: UsageSeed): String = seed.no?.let { "#$it ${seed.name}" }
        ?: if (seed.type == BLOCK) "${seed.name} ${seed.slots.minOf { it.from }}" else seed.name

    const val MOBILE = "모바일로배우는영상제작 (001분반)"
    const val FINANCE = "재무빅데이터분석 (001분반)"

    /** 정규수업에 생긴 변경. 대여보다 먼저 넣어야 대여와 겹치지 않는다. */
    private fun applyRegularChanges(db: OccupyService, created: Map<String, RoomUsageId>) = with(db) {
        // 재무빅데이터분석: '12/10에 종강함' → 그 뒤 화·목(12/15, 12/17) 취소
        val finance = findUsage(created.getValue(FINANCE))!!.roomOccupancies.single()
        cancelOccurrence(finance.id, date("2026-12-15"))
        cancelOccurrence(finance.id, date("2026-12-17"))

        // 신청서 #73: 월/수 12:00~13:15를 11/25(수)~12/14(월) 동안 11:00~14:00로(날짜별 변경)
        val mobile = findUsage(created.getValue(MOBILE))!!
        val change = ScheduleChange(startTime = time("11:00"), endTime = time("14:00"))
        val monWed = mobile.roomOccupancies.single()
        listOf("11/30", "12/7", "12/14", "11/25", "12/2", "12/9").forEach { d ->
            check(editOccupancy(monWed.id, EditScope.OnlyDate(md(d)), change) is SaveResult.Saved) { "모바일로배우는영상제작 $d 변경이 중복으로 막혔습니다" }
        }
        // 신청서 #63: 16주차(12/21 월) 정규수업이 진행되지 않음
        cancelOccurrence(monWed.id, date("2026-12-21"))
    }

    /** 신청 뒤에 생긴 변경. */
    private fun applyChanges(db: OccupyService, created: Map<String, RoomUsageId>) = with(db) {
        // #48 행정행태론 중간고사: 10:30-12:00 → 09:30-14:00 연장(모든 건 변경)
        val exam = findUsage(created.getValue("#48 행정행태론 중간고사"))!!
        val r = editOccupancy(exam.roomOccupancies.single().id, EditScope.All, ScheduleChange(startTime = time("09:30"), endTime = time("14:00")))
        check(r is SaveResult.Saved) { "#48 연장이 중복으로 막혔습니다: $r" }
    }

    // ---------------------------------------------------------------------
    //  날짜·시간 도우미: 'M/D'는 8~12월이면 2026년, 1~2월이면 2027년
    // ---------------------------------------------------------------------

    fun date(iso: String): LocalDate = LocalDate.parse(iso)

    fun time(hm: String): LocalTime = LocalTime.parse(hm.padStart(5, '0'))

    fun md(text: String): LocalDate {
        val (m, d) = text.split("/").map { it.trim().toInt() }
        return LocalDate(if (m >= 8) 2026 else 2027, m, d)
    }

    private fun span(range: String): Pair<LocalTime, LocalTime> = range.split("-").let { (a, b) -> time(a) to time(b) }

    /** '매주 반복': [from]~[to] 기간의 [days] 요일마다 [room]을 [range] 동안. 요일들은 한 세부내역에 모은다. */
    fun weekly(room: String, days: String, from: String, to: String, range: String): List<Slot> {
        val (st, et) = span(range)
        return listOf(Slot(room, days.map { DAYS.getValue(it) }.toSet(), md(from), md(to), st, et))
    }

    /** '날짜 지정': 공백으로 나눈 'M/D' 날짜마다 하루짜리 세부내역. */
    fun on(room: String, dates: String, range: String): List<Slot> {
        val (st, et) = span(range)
        return dates.split(" ").filter { it.isNotBlank() }.map { md(it) }.map { d -> Slot(room, setOf(d.dayOfWeek), d, d, st, et) }
    }
}
