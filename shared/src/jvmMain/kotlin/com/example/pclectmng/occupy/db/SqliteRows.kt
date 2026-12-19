package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.EntityId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.dayBitsToSet
import java.sql.PreparedStatement
import java.sql.ResultSet
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Kotlin 값을 schema.sql의 표기 규칙대로 바인딩한다. */
internal fun PreparedStatement.bind(args: Array<out Any?>) {
    args.forEachIndexed { i, arg ->
        val index = i + 1
        when (arg) {
            null -> setObject(index, null)
            is Long -> setLong(index, arg)
            is EntityId -> setLong(index, arg.value)
            is Int -> setInt(index, arg)
            is String -> setString(index, arg)
            is Boolean -> setInt(index, if (arg) 1 else 0)
            is LocalDate -> setString(index, arg.toString())                    // YYYY-MM-DD
            is LocalTime -> setString(index, arg.toHhMm())                       // HH:MM
            is Enum<*> -> setString(index, arg.name)
            else -> throw IllegalArgumentException("바인딩할 수 없는 타입: ${arg::class}")
        }
    }
}

private fun LocalTime.toHhMm(): String = "%02d:%02d".format(hour, minute)

internal fun ResultSet.date(column: String): LocalDate = LocalDate.parse(getString(column))
private fun ResultSet.dateOrNull(column: String): LocalDate? = getString(column)?.let { LocalDate.parse(it) }
private fun ResultSet.time(column: String): LocalTime = LocalTime.parse(getString(column))
private fun ResultSet.timeOrNull(column: String): LocalTime? = getString(column)?.let { LocalTime.parse(it) }
private fun ResultSet.longOrNull(column: String): Long? = getLong(column).takeUnless { wasNull() }
private fun ResultSet.intOrNull(column: String): Int? = getInt(column).takeUnless { wasNull() }
private fun ResultSet.bool(column: String): Boolean = getInt(column) != 0
private inline fun <reified E : Enum<E>> ResultSet.enum(column: String): E = enumValueOf(getString(column))

internal fun ResultSet.toSemester() = SemesterEntity(
    id = SemesterId(getLong("id")),
    name = getString("name"),
    regularStartDate = date("regular_start_date"),
    regularEndDate = date("regular_end_date"),
    seasonalStartDate = date("seasonal_start_date"),
    seasonalEndDate = date("seasonal_end_date"),
    vacationStartDate = date("vacation_start_date"),
    vacationEndDate = date("vacation_end_date"),
)

internal fun ResultSet.toClassroom() = ClassroomEntity(
    id = ClassroomId(getLong("id")),
    campus = enum("campus"),
    name = getString("name"),
    capacity = getInt("capacity"),
    note = getString("note"),
    brokenSeats = getInt("broken_seats"),
)

internal fun ResultSet.toClassroomProgram() = ClassroomProgramEntity(
    classroomId = ClassroomId(getLong("classroom_id")),
    programId = ProgramId(getLong("program_id")),
    installType = enum("install_type"),
    installedOn = dateOrNull("installed_on"),
    installerName = getString("installer_name"),
)

internal fun ResultSet.toRoomUsage() = RoomUsageEntity(
    id = RoomUsageId(getLong("id")),
    usageType = enum("usage_type"),
    isPending = bool("is_pending"),
    semesterId = SemesterId(getLong("semester_id")),
    appliedOn = date("applied_on"),
    headcount = intOrNull("headcount"),
    usageName = getString("usage_name"),
    userName = getString("user_name"),
    applicantName = getString("applicant_name"),
    department = getString("department"),
    userContact = getString("user_contact"),
    startDate = date("start_date"),
    endDate = date("end_date"),
    isCanceled = bool("is_canceled"),
    memo = getString("memo"),
)

internal fun ResultSet.toRoomOccupancy() = RoomOccupancyEntity(
    id = RoomOccupancyId(getLong("id")),
    usageId = RoomUsageId(getLong("usage_id")),
    days = dayBitsToSet(getString("days")),
    startDate = date("start_date"),
    endDate = date("end_date"),
    classroomId = ClassroomId(getLong("classroom_id")),
    startTime = time("start_time"),
    endTime = time("end_time"),
    headcount = intOrNull("headcount"),
)

internal fun ResultSet.toOccupancyException() = RoomOccupancyDeltaEntity(
    id = RoomOccupancyDeltaId(getLong("id")),
    occupancyId = RoomOccupancyId(getLong("occupancy_id")),
    type = enum("exception_type"),
    startDate = date("start_date"),
    endDate = date("end_date"),
    newStartTime = timeOrNull("new_start_time"),
    newEndTime = timeOrNull("new_end_time"),
    newClassroomId = longOrNull("new_classroom_id")?.let(::ClassroomId),
    reason = getString("reason"),
)
