package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.UsageType.REGULAR_CLASS
import com.example.pclectmng.occupy.seed.Semester2026_2.B504
import com.example.pclectmng.occupy.seed.Semester2026_2.C112
import com.example.pclectmng.occupy.seed.Semester2026_2.C113A
import com.example.pclectmng.occupy.seed.Semester2026_2.C113B
import com.example.pclectmng.occupy.seed.Semester2026_2.J201
import com.example.pclectmng.occupy.seed.Semester2026_2.M103
import com.example.pclectmng.occupy.seed.Semester2026_2.M104
import com.example.pclectmng.occupy.seed.Semester2026_2.M105
import com.example.pclectmng.occupy.seed.Semester2026_2.P203
import com.example.pclectmng.occupy.seed.Semester2026_2.P204
import com.example.pclectmng.occupy.seed.Semester2026_2.S217
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.weekly
import com.example.pclectmng.occupy.service.OccupyService

/*
 * 2027-1학기 데이터: 학기, 2027년 공휴일, 강의실·프로그램, 정규수업.
 *
 * 출처:
 *  - 2027-01시간표-20261218.pdf  ‘2027학년도 1학기 시간표’(2026-12-18 출력, 실습실 11곳 11쪽). 강좌·요일·시간·담당 교수(담당 교수는 가명)
 *  - 2027년도 월력요항([PublicHolidays.YEAR_2027])
 *
 * 사용자와 정한 것(2026-12-18):
 *  - 학기는 3/2 개강, 16주 수업 뒤 6/21 종강, 계절학기 6/22~7/12, 방학 7/13~8/31.
 *  - 수업은 학정번호(학수번호-분반) 하나에 사용 1건이다. 기간은 개강일~종강일 매주 반복이다.
 *  - 시간은 PDF에 적힌 대로 넣는다. 50분씩 끊겨 적힌 수업(AI뷰티일러스트레이션, 상업교수법, 상업교육론)은 잇지 않고
 *    끊긴 시간마다 세부내역을 따로 둔다.
 *  - 강의실(이름·캠퍼스·정원)과 설치 프로그램은 2026-2 예시와 같다. PDF의 수용인원(50·60·50…)은 쓰지 않는다.
 *  - 공휴일은 파일에 넣는다(2027년 24일, 토·일요일과 겹치는 9일 포함). 수업은 공휴일에도 매주 반복 그대로 둔다.
 *
 * 2026-2 예시의 규칙을 그대로 따른 것:
 *  - 담당 교수가 비어 있는 수업은 사용자를 ‘미기재’로 둔다.
 *  - 인원을 모르므로 1명으로 넣고 메모에 ‘인원 미기재’. 메모에 학정번호를 적는다.
 *  - 백주년 504 토요일 오후 수업 2개의 겹침은 PDF에 함께 적혀 있으므로 사유를 달아 무시한다.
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

    private const val APPLIED = "2026-12-18"

    /** PDF에 담당 교수가 비어 있다. */
    const val NO_PROFESSOR = "미기재"

    private const val SATURDAY_DOUBLE = "시간표 PDF에 백주년 504 토요일 오후 수업이 2개 함께 적혀 있음"

    /** 학정번호([code]-[section]) 하나가 사용 1건. [slots]는 PDF에 적힌 시간마다 하나씩이다. */
    private fun regular(name: String, section: String, prof: String, code: String, vararg slots: List<Slot>, reason: String? = null) =
        UsageSeed(
            no = null, type = REGULAR_CLASS, name = "$name (${section}분반)", user = prof, dept = null, headcount = null,
            contact = null, applied = date(APPLIED), slots = slots.toList().flatten(),
            memo = "학정번호 $code-$section", suppressReason = reason,
        )

    /** 개강일~종강일 매주 [days] 요일의 [time] */
    private fun term(room: String, days: String, time: String) = weekly(room, days, "3/2", "6/21", time)

    val REGULAR: List<UsageSeed> = listOf(
        // 명신관 103
        regular("모바일로배우는영상제작", "001", NO_PROFESSOR, "21105793", term(M103, "화목", "10:30-11:45")),
        regular("환대산업재무분석", "001", "섭달팽이", "21003814", term(M103, "월수", "12:00-13:15")),
        regular("미디어글쓰기", "001", "갈두루미", "21009917", term(M103, "월수", "13:30-14:45")),
        regular("미디어글쓰기", "002", "갈두루미", "21009917", term(M103, "월수", "15:00-16:15")),
        regular("웹프로그래밍첫걸음", "001", NO_PROFESSOR, "21103490", term(M103, "금", "12:00-14:50")),
        // 명신관 104
        regular("객체지향프로그래밍", "001", "미눈사람", "21002103", term(M104, "화목", "09:00-10:15")),
        regular("객체지향프로그래밍", "002", "미눈사람", "21002103", term(M104, "화목", "10:30-11:45")),
        regular("AI뷰티일러스트레이션(캡스톤디자인)", "001", "맹등대", "21106046", term(M104, "월수", "10:00-10:50"), term(M104, "월수", "11:00-11:50")),
        regular("소셜미디어와빅데이터", "001", "단까치", "21002519", term(M104, "월수", "15:00-16:15")),
        regular("시장조사와R실습", "002", "국거북이", "21003107", term(M104, "월", "19:00-21:50")),
        regular("상업교수법", "001", NO_PROFESSOR, "21103516",
            term(M104, "목", "17:00-17:50"), term(M104, "목", "18:00-18:50"), term(M104, "목", "19:00-19:50")),
        regular("CAD및3D프린팅(캡스톤디자인)", "001", "서문북극곰", "21102983", term(M104, "금", "13:00-16:50")),
        regular("상업교육론", "001", NO_PROFESSOR, "21103517",
            term(M104, "금", "17:00-17:50"), term(M104, "금", "18:00-18:50"), term(M104, "금", "19:00-19:50")),
        // 명신관 105
        regular("시장조사와R실습", "001", "국거북이", "21003107", term(M105, "월수", "13:30-14:45")),
        regular("미디어데이터와서베이리서치", "001", "돈솔방울", "21002521", term(M105, "월", "16:30-19:20")),
        regular("고전문학의디지털방법론", "001", "동조약돌", "21105339", term(M105, "화목", "10:30-11:45")),
        regular("인공지능산업체프로젝트(캡스톤디자인)", "001", "삼손수레", "21105589", term(M105, "수", "10:00-12:50")),
        regular("한국의정치와외교", "001", "기기러기", "21003977", term(M105, "목", "12:00-14:50")),
        regular("체육측정및평가", "001", "견고슴도치", "21000597", term(M105, "금", "10:00-12:50")),
        // 백주년 504: 토요일
        regular("기초통계학", "001", "범물뿌리개", "21105343", term(B504, "토", "09:00-13:50")),
        regular("시스템안전보건경영론", "001", "설두더지", "21105354", term(B504, "토", "14:00-18:50")),
        regular("근로관계와노동법", "001", "모돛단배", "21105346", term(B504, "토", "14:00-18:50"), reason = SATURDAY_DOUBLE),
        // 순헌관 217
        regular("잠재변인모형I", "001", "야장수풍뎅이", "21105314", term(S217, "월", "10:00-12:50")),
        regular("인문학도를위한코딩", "001", "애사마귀", "21105379", term(S217, "월수", "13:30-14:45")),
        regular("환경통계학", "001", "석물개", "21104567", term(S217, "월", "19:00-21:50")),
        regular("경영과학1", "001", NO_PROFESSOR, "21001058", term(S217, "화목", "10:30-11:45")),
        regular("경영과학1", "002", NO_PROFESSOR, "21001058", term(S217, "화목", "13:30-14:45")),
        regular("유아교육양적연구방법", "001", "나잠자리", "21105669", term(S217, "수", "20:10-21:50")),
        regular("환경데이터마이닝", "001", "석물개", "21103984", term(S217, "목", "19:00-21:50")),
        // 진리관 201
        regular("심리통계분석II", "001", "궁코끼리", "21101421", term(J201, "월수", "10:30-11:45")),
        regular("교육통계및연구법", "001", "야장수풍뎅이", "21002285", term(J201, "화목", "10:30-11:45")),
        regular("양적연구방법론II", "001", "복호루라기", "21022528", term(J201, "금", "10:00-12:50")),
        // 창학 B112
        regular("AI INNOVATOR 양성과정", "001", NO_PROFESSOR, "21106171", term(C112, "월화수목금", "09:00-18:00")),
        // 창학 B113-A
        regular("인공지능을위한코딩입문및실습(AD)", "001", "상풍선", "21102980", term(C113A, "월수", "13:30-15:20")),
        regular("의생명정보학", "001", "감너구리", "21105628", term(C113A, "금", "09:30-12:20")),
        regular("의생명정보학", "002", "감너구리", "21105628", term(C113A, "금", "14:00-16:50")),
        // 창학 B113-B
        regular("3D CAD Ⅰ", "002", NO_PROFESSOR, "21002611", term(C113B, "화", "10:00-12:50")),
        regular("3D CAD Ⅰ", "001", "승비둘기", "21002611", term(C113B, "목", "10:00-12:50")),
        // 프라임관 B204
        regular("공예CADⅠ", "003", "대단풍잎", "21003349", term(P204, "월", "10:00-12:50")),
        regular("서양화미디어연구I", "001", "엄조개", "21003525", term(P204, "월", "14:00-16:50")),
        regular("미술영상과미디어교육", "001", "두나침반", "21023725", term(P204, "월", "18:20-20:00")),
        regular("재료과학을위한파이썬", "001", "노펭귄", "21001882", term(P204, "화목", "13:00-14:50")),
        regular("경영데이터분석워크숍(캡스톤디자인)", "001", NO_PROFESSOR, "21105235", term(P204, "화목", "15:00-16:15")),
        regular("서피스패턴디자인", "001", "아나비", "21105226", term(P204, "수", "11:00-12:50")),
        regular("공예CADⅠ", "001", "아나비", "21003349", term(P204, "수", "14:00-16:50")),
        regular("인공지능과데이터사이언스", "001", "반바람개비", "21105012", term(P204, "수", "18:20-21:20")),
        regular("통계와융합연구I", "001", NO_PROFESSOR, "21021145", term(P204, "목", "10:00-12:50")),
        regular("한국화와AI융합미디어I", "001", "염문어", "21104230", term(P204, "금", "10:00-12:50")),
        regular("공예CADⅠ", "002", "부책갈피", "21003349", term(P204, "금", "13:00-15:50")),
        // 프라임관 B203
        regular("메타크래프트", "001", "대단풍잎", "21103526", term(P203, "월", "14:00-17:50")),
        regular("PYTHON응용", "001", "길반딧불", "21105019", term(P203, "월", "18:20-21:20")),
        regular("AI활용디자인의이해", "001", "남궁돌고래", "21106001", term(P203, "화", "13:00-15:50")),
        regular("한국의전통춤입문", "001", "어하늘소", "21003980", term(P203, "수", "12:00-14:50")),
    )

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
