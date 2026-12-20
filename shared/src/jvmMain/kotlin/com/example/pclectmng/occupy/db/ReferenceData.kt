package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.HolidayEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.TargetKind
import com.example.pclectmng.occupy.model.rule
import kotlinx.datetime.LocalDate

/**
 * 기준 정보(학기·공휴일·강의실·프로그램과 강의실의 프로그램 설치)의 조회와 수정.
 * 공개 함수의 설명은 [SqliteConnector]의 같은 이름 함수에 있다.
 */
internal class ReferenceData(private val sql: SqliteSession) {
    // 과거 파일의 잘못된 기간도 읽어서 고칠 수 있도록 쓰기 시점에 검사한다.
    private fun validateOrder(s: SemesterEntity) {
        rule(s.regularEndDate < s.seasonalStartDate) { "계절학기는 정규학기 종료 후 시작해야 합니다." }
        rule(s.seasonalEndDate < s.vacationStartDate) { "방학은 계절학기 종료 후 시작해야 합니다." }
    }

    fun insertSemester(s: SemesterEntity): SemesterEntity {
        validateOrder(s)
        require(s.id.value == 0L) { "이미 저장된 학기입니다: ${s.id}" }
        val id = sql.insert(
            """INSERT INTO semester (name, regular_start_date, regular_end_date, seasonal_start_date, seasonal_end_date,
                                     vacation_start_date, vacation_end_date)
               VALUES (?, ?, ?, ?, ?, ?, ?)""",
            s.name, s.regularStartDate, s.regularEndDate, s.seasonalStartDate, s.seasonalEndDate,
            s.vacationStartDate, s.vacationEndDate,
        ) { SemesterId(it) }
        return s.copy(id = id)
    }

    fun findSemester(id: SemesterId): SemesterEntity? =
        sql.query("SELECT * FROM semester WHERE id = ?", id) { it.toSemester() }.singleOrNull()

    fun semesters(): List<SemesterEntity> =
        sql.query("SELECT * FROM semester ORDER BY regular_start_date DESC") { it.toSemester() }

    fun updateSemester(s: SemesterEntity) {
        validateOrder(s)
        found(
            sql.execute(
                """UPDATE semester SET name = ?, regular_start_date = ?, regular_end_date = ?, seasonal_start_date = ?,
                          seasonal_end_date = ?, vacation_start_date = ?, vacation_end_date = ?
                    WHERE id = ?""",
                s.name, s.regularStartDate, s.regularEndDate, s.seasonalStartDate, s.seasonalEndDate,
                s.vacationStartDate, s.vacationEndDate, s.id,
            ),
            TargetKind.SEMESTER,
        )
    }

    fun deleteSemester(id: SemesterId) {
        found(sql.execute("DELETE FROM semester WHERE id = ?", id), TargetKind.SEMESTER)
    }

    fun holidays(): List<HolidayEntity> =
        sql.query("SELECT * FROM holiday ORDER BY holiday_date") { HolidayEntity(it.date("holiday_date"), it.getString("name")) }

    fun insertHoliday(h: HolidayEntity) {
        sql.execute("INSERT INTO holiday (holiday_date, name) VALUES (?, ?)", h.holidayDate, h.name)
    }

    fun deleteHoliday(date: LocalDate) {
        found(sql.execute("DELETE FROM holiday WHERE holiday_date = ?", date), TargetKind.HOLIDAY)
    }

    fun insertClassroom(c: ClassroomEntity): ClassroomEntity {
        require(c.id.value == 0L) { "이미 저장된 강의실입니다: ${c.id}" }
        val id = sql.insert("INSERT INTO classroom (campus, name, capacity, note, broken_seats) VALUES (?, ?, ?, ?, ?)", c.campus, c.name, c.capacity, c.note, c.brokenSeats) { ClassroomId(it) }
        return c.copy(id = id)
    }

    fun classrooms(campus: Campus? = null): List<ClassroomEntity> =
        sql.query(
            "SELECT * FROM classroom WHERE ?1 IS NULL OR campus = ?1 ORDER BY campus, name",
            campus,
        ) { it.toClassroom() }

    fun updateClassroom(c: ClassroomEntity) {
        found(sql.execute("UPDATE classroom SET campus = ?, name = ?, capacity = ?, note = ?, broken_seats = ? WHERE id = ?", c.campus, c.name, c.capacity, c.note, c.brokenSeats, c.id), TargetKind.CLASSROOM)
    }

    fun deleteClassroom(id: ClassroomId) {
        found(sql.execute("DELETE FROM classroom WHERE id = ?", id), TargetKind.CLASSROOM)
    }

    fun insertProgram(p: ProgramEntity): ProgramEntity {
        require(p.id.value == 0L) { "이미 저장된 프로그램입니다: ${p.id}" }
        return p.copy(id = sql.insert("INSERT INTO program (name) VALUES (?)", p.name) { ProgramId(it) })
    }

    fun programs(): List<ProgramEntity> = sql.query("SELECT * FROM program ORDER BY name") { ProgramEntity(ProgramId(it.getLong("id")), it.getString("name")) }

    fun renameProgram(id: ProgramId, name: String) {
        found(sql.execute("UPDATE program SET name = ? WHERE id = ?", ProgramEntity(id, name).name, id), TargetKind.PROGRAM)
    }

    fun deleteProgram(id: ProgramId) {
        found(sql.execute("DELETE FROM program WHERE id = ?", id), TargetKind.PROGRAM)
    }

    fun programInUse(id: ProgramId): Boolean = sql.query(
        """SELECT EXISTS (SELECT 1 FROM classroom_program WHERE program_id = ?)
               OR EXISTS (SELECT 1 FROM room_usage_program WHERE program_id = ?)""",
        id, id,
    ) { it.getBoolean(1) }.single()

    fun installProgram(cp: ClassroomProgramEntity) {
        sql.execute(
            """INSERT INTO classroom_program (classroom_id, program_id, install_type, installed_on, installer_name)
               VALUES (?, ?, ?, ?, ?)
               ON CONFLICT (classroom_id, program_id) DO UPDATE SET
                   install_type = excluded.install_type,
                   installed_on = excluded.installed_on,
                   installer_name = excluded.installer_name""",
            cp.classroomId, cp.programId, cp.installType, cp.installedOn, cp.installerName,
        )
    }

    fun installedPrograms(classroomId: ClassroomId): List<Pair<ProgramEntity, ClassroomProgramEntity>> =
        sql.query(
            """SELECT p.id, p.name, cp.*
                 FROM classroom_program cp JOIN program p ON p.id = cp.program_id
                WHERE cp.classroom_id = ?
                ORDER BY p.name""",
            classroomId,
        ) { ProgramEntity(ProgramId(it.getLong("id")), it.getString("name")) to it.toClassroomProgram() }

    fun uninstallProgram(classroomId: ClassroomId, programId: ProgramId) {
        sql.execute("DELETE FROM classroom_program WHERE classroom_id = ? AND program_id = ?", classroomId, programId)
    }

    fun classroomPrograms(): List<ClassroomProgramEntity> = sql.query("SELECT * FROM classroom_program") { it.toClassroomProgram() }

    fun classroomsHavingAll(programIds: Set<ProgramId>, minCapacity: Int = 0): List<ClassroomEntity> {
        if (programIds.isEmpty()) {
            return sql.query("SELECT * FROM classroom WHERE capacity >= ? ORDER BY campus, name", minCapacity) { it.toClassroom() }
        }
        val placeholders = programIds.joinToString(",") { "?" }
        return sql.query(
            """SELECT c.* FROM classroom c
                WHERE c.capacity >= ?
                  AND (SELECT count(*) FROM classroom_program cp
                        WHERE cp.classroom_id = c.id AND cp.program_id IN ($placeholders)) = ?
                ORDER BY c.campus, c.name""",
            minCapacity, *programIds.toTypedArray(), programIds.size,
        ) { it.toClassroom() }
    }
}
