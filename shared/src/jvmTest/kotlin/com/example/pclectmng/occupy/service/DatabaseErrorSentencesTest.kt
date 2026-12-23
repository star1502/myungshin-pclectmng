package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.app.openLocalApp
import com.example.pclectmng.occupy.db.ConstraintViolation
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.db.StorageFailure
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.time
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.system.measureTimeMillis
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * DB에서 난 오류가 SQLite의 영어 원문이 아니라 정해 둔 한국어 문장으로 나오는지 본다(docs/sql-error-messages.md의 경우들).
 * 데이터는 예제([MessageScenarios])를 쓴다.
 */
class DatabaseErrorSentencesTest {

    private val today = date("2026-12-18")
    private lateinit var file: Path
    private lateinit var db: OccupyService
    private lateinit var api: LocalOccupyApi
    private val temporary = mutableListOf<Path>()

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-errors", ".db").also(Files::delete)
        OccupyService.open(file).use { MessageScenarios.load(it, today) }
        reopen()
    }

    @AfterTest
    fun tearDown() {
        db.close()
        file.toFile().setWritable(true)
        (temporary + file).forEach(Files::deleteIfExists)
    }

    private fun reopen() {
        if (::db.isInitialized) db.close()
        db = OccupyService.open(file)
        api = LocalOccupyApi(db, today = { today })
    }

    private fun usage(name: String): RoomUsageDTO = api.allUsages().first { it.usageName == name }
    private fun room(name: String) = api.classrooms().first { it.name == name }
    private fun rejected(block: () -> Unit): Pair<ApiError, String> = assertFailsWith<ApiException> { block() }.let { it.error to it.message }
    private fun noRawText(message: String) = assertTrue("[SQLITE_" !in message && "RAISE" !in message, message)

    private fun edit(name: String, day: String, range: EditRange, hours: String, from: String? = null, align: Boolean = false): ScheduleEditRequest {
        val o = usage(name).roomOccupancies.first()
        val (st, et) = hours.split("-").let { (a, b) -> time(a) to time(b) }
        return ScheduleEditRequest(o.id, date(day), range, st, et, o.classroomId, from?.let(::date), alignModified = align, seen = o)
    }

    private fun editForm(u: RoomUsageDTO) = BookingRequest(
        editingId = u.id, editingSeen = u, type = u.usageType, pending = u.isPending, semesterId = u.semesterId, name = u.usageName,
        headcount = u.headcount.toString(), user = u.userName, weekly = true, from = u.startDate.toString(), to = u.endDate.toString(),
        rules = u.roomOccupancies.map {
            BookingByWeeklyPeriodicalRule(it.days, it.startTime.hm(), it.endTime.hm(), listOf(it.classroomId), it.id, it.startDate.toString(), it.endDate.toString())
        },
    )

    private fun newForm(roomName: String = MessageScenarios.R101) = BookingRequest(
        type = UsageType.NON_REGULAR_CLASS, semesterId = api.semesters().single().id, name = "새 대여", headcount = "10", user = "담당자",
        weekly = false, dates = mapOf(date("2026-11-06") to listOf(BookingByEachDate("09:00", "10:00", room(roomName).id))),
    )

    /** 다른 프로그램이 [file]에 [mode] 잠금을 건 동안 [block]을 실행한다. */
    private fun whileLocked(mode: String, block: () -> Unit) = DriverManager.getConnection("jdbc:sqlite:$file").use { other ->
        other.createStatement().use { it.execute("BEGIN $mode") }
        try {
            block()
        } finally {
            other.createStatement().use { it.execute("ROLLBACK") }
        }
    }

    // ---------------------------------------------------------------------
    //  하루만 시간을 바꿔 둔 날과 어긋나는 시간 변경(T1~T5)
    // ---------------------------------------------------------------------

    /** H01은 11/5(목) 하루만 종료가 10:00이다. */
    private val shortenedDay = "${date("2026-11-05").label()}의 시작, 종료 시간이 잘못되었습니다."

    @Test
    fun theDayThatBreaksIsNamedBeforeSaving() {
        // 전체 수정: 새 시작(10:30)이 그날의 종료(10:00)보다 늦다.
        val all = edit(MessageScenarios.H01, "2026-11-03", EditRange.ALL, "10:30-12:00")
        assertEquals(shortenedDay, api.reviewScheduleEdit(all).issue)
        assertEquals(ApiError.INVALID to shortenedDay, rejected { api.saveScheduleEdit(all) })
        // 지정한 날부터: 적용 시작일이 첫 사용일이어도, 그 뒤여도 같다.
        assertEquals(shortenedDay, api.reviewScheduleEdit(edit(MessageScenarios.H01, "2026-10-06", EditRange.FROM, "10:30-12:00", from = "2026-10-06")).issue)
        assertEquals(shortenedDay, api.reviewScheduleEdit(edit(MessageScenarios.H01, "2026-11-03", EditRange.FROM, "10:30-12:00", from = "2026-11-03")).issue)
        // 신청 수정: 입력 오류로 나온다.
        val form = editForm(usage(MessageScenarios.H01)).let { f -> f.copy(rules = f.rules.map { it.copy(startDate = "10:30", endDate = "12:00") }) }
        assertEquals(listOf(shortenedDay), api.reviewBooking(form).problems)
        assertEquals(ApiError.INVALID to shortenedDay, rejected { api.saveBooking(form, null) })
    }

    @Test
    fun aDayWithOnlyItsStartChangedBreaksWhenTheScheduleMovesEarlier() {
        // H10(화 09:30–11:00)의 11/3만 시작을 10:00으로 늦춘다. 전체를 08:00–09:30으로 당기면 그날은 10:00에 시작해 09:30에 끝난다.
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(edit(MessageScenarios.H10, "2026-11-03", EditRange.ONLY, "10:00-11:00")))
        val sentence = "${date("2026-11-03").label()}의 시작, 종료 시간이 잘못되었습니다."
        assertEquals(sentence, api.reviewScheduleEdit(edit(MessageScenarios.H10, "2026-11-10", EditRange.ALL, "08:00-09:30")).issue)
    }

    @Test
    fun changesThatDoNotBreakAnyDayAreSaved() {
        // 그날의 변경이 지워지는 경우와 그날이 바뀌지 않는 구간에 남는 경우는 막지 않는다.
        assertNull(api.reviewScheduleEdit(edit(MessageScenarios.H01, "2026-11-03", EditRange.ALL, "10:30-12:00", align = true)).issue)
        assertNull(api.reviewScheduleEdit(edit(MessageScenarios.H01, "2026-11-05", EditRange.FROM, "10:30-12:00", from = "2026-11-05")).issue)
        assertNull(api.reviewScheduleEdit(edit(MessageScenarios.H01, "2026-11-10", EditRange.FROM, "10:30-12:00", from = "2026-11-10")).issue)
        // 시작이 그날의 종료보다 이르면 어긋나지 않는다.
        assertNull(api.reviewScheduleEdit(edit(MessageScenarios.H01, "2026-11-03", EditRange.ALL, "08:30-10:30")).issue)
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(edit(MessageScenarios.H01, "2026-11-10", EditRange.FROM, "10:30-12:00", from = "2026-11-10")))
        // 신청 수정에서 그날이 빠지도록 기간을 줄이면 시간을 바꿔도 된다.
        val shortened = editForm(usage(MessageScenarios.H06_A)).let { f -> f.copy(rules = f.rules.map { it.copy(untilDate = "2026-11-03") }) }
        assertEquals(emptyList(), api.reviewBooking(shortened).problems)
    }

    @Test
    fun theTriggerItselfIsReportedInKoreanWhenTheCheckIsBypassed() {
        // 저장 전 확인을 거치지 않고 저장소에 바로 쓰면 트리거에 걸린다. 그때도 원문은 나오지 않는다.
        val rule = usage(MessageScenarios.H01).roomOccupancies.single()
        val thrown = assertFailsWith<ConstraintViolation.ExceptionTimeInverted> {
            db.editOccupancy(rule.id, EditScope.All, ScheduleChange(startTime = time("10:30"), endTime = time("12:00")))
        }
        assertEquals(ApiError.INVALID to "일시 변경된 날짜의 시작, 종료 시간이 잘못되었습니다.", thrown.toApiException().let { it.error to it.message })
        assertFailsWith<ConstraintViolation.ExceptionTimeInverted> {
            db.editOccupancy(rule.id, EditScope.From(date("2026-11-03")), ScheduleChange(startTime = time("10:30"), endTime = time("12:00")))
        }
    }

    // ---------------------------------------------------------------------
    //  다른 창의 변경(F1, D1)
    // ---------------------------------------------------------------------

    @Test
    fun aRoomDeletedElsewhereIsExplainedInThePreview() {
        val form = newForm(MessageScenarios.ANNEX_203)
        OccupyService.open(file).use { other -> LocalOccupyApi(other).deleteClassroom(form.dates.values.single().single().room!!) }
        assertEquals(
            listOf("중복 확인 실패 · 다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다."),
            api.reviewBooking(form).problems,
        )
    }

    @Test
    fun aDayThatIsNoLongerAnOccurrenceIsRefusedInPlainWords() {
        val request = edit(MessageScenarios.T02, "2026-11-05", EditRange.ONLY, "16:00-19:00")
        val rule = usage(MessageScenarios.T02).roomOccupancies.single()
        val toFriday = editForm(usage(MessageScenarios.T02)).let { f -> f.copy(rules = f.rules.map { it.copy(days = setOf(kotlinx.datetime.DayOfWeek.FRIDAY)) }) }
        OccupyService.open(file).use { other -> assertIs<SaveResult.Saved<*>>(LocalOccupyApi(other).saveBooking(toFriday, null)) }
        // 수정 창을 연 뒤 바뀐 일정은 창에 채워져 있던 값으로 저장되지 않는다.
        assertEquals(ApiError.INVALID to "일정이 변경되었습니다. 다시 열어 주세요.", rejected { api.saveScheduleEdit(request) })
        assertEquals("일정이 변경되었습니다. 다시 열어 주세요.", api.reviewScheduleEdit(request).issue)
        // 바뀐 일정을 읽고 보낸 요청이라도 그 날짜에 일정이 없으면 거절된다.
        val reopened = edit(MessageScenarios.T02, "2026-11-05", EditRange.ONLY, "16:00-19:00")
        assertEquals(ApiError.INVALID to "선택한 날짜에 일정이 없습니다.", rejected { api.saveScheduleEdit(reopened) })
        assertEquals("선택한 날짜에 일정이 없습니다.", api.reviewScheduleEdit(reopened).issue)
        assertEquals(ApiError.INVALID to "선택한 날짜에 일정이 없습니다.", rejected { api.moveOccurrence(rule.id, date("2026-11-05"), room(MessageScenarios.R103).id, "사유") })
    }

    // ---------------------------------------------------------------------
    //  파일의 상태(R, B, C)
    // ---------------------------------------------------------------------

    @Test
    fun aReadOnlyFile() {
        file.toFile().setWritable(false)
        reopen()
        val sentence = "ERR_RDONLY: 데이터베이스에 저장을 시도했지만 파일이 읽기 전용 상태입니다. 데이터베이스 파일 경로: ${file.toAbsolutePath()}"
        assertEquals(ApiError.FAILED to sentence, rejected { api.addProgram("R") })
        // 양식의 미리보기도 쓰기를 시도한다.
        assertEquals(listOf("중복 확인 실패 · $sentence"), api.reviewBooking(newForm()).problems)
    }

    @Test
    fun aFileLockedByAnotherProgram() {
        val sentence = "ERR_DBISBUSY: 데이터베이스에 저장하기 위해 ${SqliteConnector.BUSY_WAIT_SECONDS}초 동안 기다렸지만 아직도 사용 중입니다.\n" +
            "데이터베이스 파일 경로: ${file.toAbsolutePath()}"
        whileLocked("IMMEDIATE") {
            assertEquals(ApiError.FAILED to sentence, rejected { api.addProgram("R") })
        }
        // 일반 연결은 읽기도 같은 시간 동안 기다린다.
        whileLocked("EXCLUSIVE") {
            assertEquals(ApiError.FAILED to sentence, rejected { api.reviewScheduleEdit(edit(MessageScenarios.H07, "2026-11-13", EditRange.ONLY, "10:00-13:00")) })
        }
    }

    @Test
    fun interactiveConnectionReportsLocksImmediatelyAndRecovers() {
        val sentence = "ERR_DBISBUSY: 다른 프로그램이 데이터베이스를 사용 중입니다. 잠시 후 다시 시도하세요.\n" +
            "데이터베이스 파일 경로: ${file.toAbsolutePath()}"
        val form = newForm()
        OccupyService.openInteractive(file).use { service ->
            val desktop = LocalOccupyApi(service)
            val before = desktop.programs()
            fun busy(block: () -> Unit) {
                val elapsed = measureTimeMillis {
                    val error = assertFailsWith<ApiException> { block() }
                    assertEquals(sentence, error.message)
                    assertEquals(0, assertIs<StorageFailure.Busy>(error.cause).waitedSeconds)
                }
                assertTrue(elapsed < 2_000, "잠금 응답 시간 ${elapsed}ms")
            }
            whileLocked("IMMEDIATE") {
                busy { desktop.addProgram("잠금 테스트") }
                assertEquals(listOf("중복 확인 실패 · $sentence"), desktop.reviewBooking(form).problems)
            }
            whileLocked("EXCLUSIVE") {
                busy { desktop.programs() }
                busy { openLocalApp(file) }
            }
            assertEquals(before, desktop.programs())
            assertEquals("잠금 테스트", desktop.addProgram("잠금 테스트").name)
        }
    }

    /** [file]의 사본에서 [change]로 바이트를 망가뜨린 파일 */
    private fun damaged(change: (ByteArray) -> ByteArray): Path {
        db.close()
        return Files.createTempFile("pclectmng-damaged", ".db").also { Files.write(it, change(Files.readAllBytes(file))) }.also(temporary::add)
    }

    @Test
    fun aDamagedFile() {
        // 뒤쪽 절반이 잘린 파일은 열 때 드러난다.
        val cut = damaged { it.copyOf(it.size / 2) }
        assertEquals("ERR_DBCORRUPTED: 데이터베이스가 손상되어 사용할 수 없습니다.", assertFailsWith<ApiException> { openLocalApp(cut) }.message)
        // 가운데가 망가진 파일은 열리지만 처음 읽는 목록에서 드러난다.
        val garbled = damaged { bytes -> bytes.clone().also { b -> for (i in 8192 until minOf(b.size, 40000)) b[i] = 0x5A } }
        assertEquals("ERR_DBCORRUPTED_CANTREAD: 데이터베이스가 손상되어 데이터를 불러올 수 없습니다.", assertFailsWith<ApiException> { openLocalApp(garbled) }.message)
        // 열어 둔 뒤의 읽기와 쓰기에서는 사용할 수 없다고 알린다.
        OccupyService.open(garbled).use { opened ->
            val failure = assertFailsWith<ApiException> { LocalOccupyApi(opened).addProgram("R") }
            assertEquals(ApiError.FAILED to "ERR_DBCORRUPTED: 데이터베이스가 손상되어 사용할 수 없습니다.", failure.error to failure.message)
        }
    }

    // ---------------------------------------------------------------------
    //  파일 열기(O)
    // ---------------------------------------------------------------------

    @Test
    fun filesThatCannotBeOpened() {
        val dir = Files.createTempDirectory("pclectmng-open").also(temporary::add)
        fun opening(path: Path, create: Boolean = false) = assertFailsWith<ApiException> { openLocalApp(path, create) }.message.also(::noRawText)

        val text = dir.resolve("memo.sqlite").also { Files.writeString(it, "메모\n") }.also { temporary.add(0, it) }
        assertEquals("ERR_NOT_SQLITE: 형식이 데이터베이스가 아닙니다.", opening(text))

        assertEquals("ERR_NO_PERMISSION: 데이터베이스 파일을 열 권한이 없거나 그런 폴더가 없습니다.", opening(dir.resolve("없는 폴더/a.sqlite"), create = true))

        // 그냥 열 때는 없는 파일과 빈 파일로 새 데이터베이스를 만들지 않는다. 파일은 생기지도 바뀌지도 않는다.
        val missing = dir.resolve("오타.sqlite")
        assertEquals("ERR_NO_FILE: 데이터베이스 파일이 없습니다. 파일이 옮겨졌거나 이름이 바뀌었는지 확인하세요. 데이터베이스 파일 경로: ${missing.toAbsolutePath()}", opening(missing))
        assertTrue(Files.notExists(missing))
        val empty = Files.createFile(dir.resolve("회의록.docx")).also { temporary.add(0, it) }
        assertEquals("ERR_EMPTY_FILE: 내용이 없는 빈 파일이어서 열지 않았습니다. 데이터베이스 파일이 맞는지 확인하세요. 데이터베이스 파일 경로: ${empty.toAbsolutePath()}", opening(empty))
        assertEquals(0L, Files.size(empty))

        // 버전 번호는 8인데 구조가 그 버전의 것이 아니다.
        val odd = dir.resolve("odd.sqlite").also { temporary.add(0, it) }
        DriverManager.getConnection("jdbc:sqlite:$odd").use { c ->
            c.createStatement().use { it.execute("CREATE TABLE semester (id INTEGER PRIMARY KEY)"); it.execute("PRAGMA user_version = 8") }
        }
        assertEquals("ERR_VERSION_MISMATCHING: 이 데이터베이스 파일 구조의 버전은 8이지만 실제 구조가 다릅니다.", opening(odd))
        assertIs<StorageFailure.VersionMismatch>(assertFailsWith<StorageFailure> { OccupyService.open(odd) })

        // 스키마 7보다 오래된 파일은 올리지 않는다.
        val old = dir.resolve("old.sqlite").also { temporary.add(0, it) }
        DriverManager.getConnection("jdbc:sqlite:$old").use { c ->
            c.createStatement().use { it.execute("CREATE TABLE semester (id INTEGER PRIMARY KEY)"); it.execute("PRAGMA user_version = 3") }
        }
        assertEquals("ERR_VERSION_TOO_OLD: 이 데이터베이스 파일 구조의 버전은 3입니다. 버전 7보다 오래된 파일은 열 수 없습니다.", opening(old))
        assertIs<StorageFailure.TooOld>(assertFailsWith<StorageFailure> { OccupyService.open(old) })
    }
}
