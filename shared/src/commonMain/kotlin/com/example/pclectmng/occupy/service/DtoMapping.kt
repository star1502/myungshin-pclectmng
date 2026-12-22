/*
 * 엔티티 ↔ DTO 변환.
 *
 * 필드는 이름 그대로 옮긴다. DTO가 따로 담는 묶음(강의실의 프로그램, 장소사용의 세부내역·필요한 프로그램, 세부내역의 예외)은
 * 엔티티에 없으므로, 엔티티 → DTO 때 인자로 받고 DTO → 엔티티 때는 버린다.
 */
package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.EffectiveOccupancyView
import com.example.pclectmng.occupy.db.entity.HolidayEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.db.entity.SuppressDuplicateOccupancyEntity

// ---- 학기 ----

internal fun SemesterEntity.toDTO() = SemesterDTO(
    id = id, name = name,
    regularStartDate = regularStartDate, regularEndDate = regularEndDate,
    seasonalStartDate = seasonalStartDate, seasonalEndDate = seasonalEndDate,
    vacationStartDate = vacationStartDate, vacationEndDate = vacationEndDate,
)

internal fun SemesterDTO.toEntity() = SemesterEntity(
    id = id, name = name,
    regularStartDate = regularStartDate, regularEndDate = regularEndDate,
    seasonalStartDate = seasonalStartDate, seasonalEndDate = seasonalEndDate,
    vacationStartDate = vacationStartDate, vacationEndDate = vacationEndDate,
)

// ---- 공휴일 ----

internal fun HolidayEntity.toDTO() = HolidayDTO(date = holidayDate, name = name)

internal fun HolidayDTO.toEntity() = HolidayEntity(holidayDate = date, name = name)

// ---- 강의실·프로그램 ----

internal fun ClassroomEntity.toDTO(programs: List<ProgramDTO>) =
    ClassroomDTO(id = id, campus = campus, name = name, capacity = capacity, programs = programs, note = note, brokenSeats = brokenSeats)

/** [ClassroomDTO.programs]는 버린다. 설치는 [OccupyService.installProgram]으로 한다. */
internal fun ClassroomDTO.toEntity() = ClassroomEntity(id = id, campus = campus, name = name, capacity = capacity, note = note, brokenSeats = brokenSeats)

internal fun ProgramEntity.toDTO() = ProgramDTO(id = id, name = name)

internal fun ProgramDTO.toEntity() = ProgramEntity(id = id, name = name)

internal fun ClassroomProgramEntity.toDTO() = ClassroomProgramDTO(
    classroomId = classroomId, programId = programId, installType = installType,
    installedOn = installedOn, installerName = installerName,
)

internal fun ClassroomProgramDTO.toEntity() = ClassroomProgramEntity(
    classroomId = classroomId, programId = programId, installType = installType,
    installedOn = installedOn, installerName = installerName,
)

// ---- 장소사용·세부내역·예외 ----

internal fun RoomUsageEntity.toDTO(occupancies: List<RoomOccupancyDTO>, programs: List<ProgramDTO>) = RoomUsageDTO(
    id = id, usageType = usageType, isPending = isPending, semesterId = semesterId, appliedOn = appliedOn,
    headcount = headcount, usageName = usageName, userName = userName, applicantName = applicantName, department = department,
    userContact = userContact, startDate = startDate, endDate = endDate, isCanceled = isCanceled, memo = memo,
    roomOccupancies = occupancies, usingPrograms = programs,
)

/** 세부내역·필요한 프로그램은 버린다. 필요하면 호출하는 쪽에서 따로 옮긴다. */
internal fun RoomUsageDTO.toEntity() = RoomUsageEntity(
    id = id, usageType = usageType, isPending = isPending, semesterId = semesterId, appliedOn = appliedOn,
    headcount = headcount, usageName = usageName, userName = userName, applicantName = applicantName, department = department,
    userContact = userContact, startDate = startDate, endDate = endDate, isCanceled = isCanceled, memo = memo,
)

internal fun RoomOccupancyEntity.toDTO(deltas: List<RoomOccupancyDeltaDTO>) = RoomOccupancyDTO(
    id = id, usageId = usageId, days = days, startDate = startDate, endDate = endDate,
    classroomId = classroomId, startTime = startTime, endTime = endTime, headcount = headcount,
    // 이전 버전이 남긴, 반복 요일이 하나도 없는 예외는 상세·복원 대상에서 제외한다.
    deltas = deltas.filter { hasOccurrenceIn(it.startDate..it.endDate) },
)

/** [RoomOccupancyDTO.deltas]는 버린다. */
internal fun RoomOccupancyDTO.toEntity() = RoomOccupancyEntity(
    id = id, usageId = usageId, days = days, startDate = startDate, endDate = endDate,
    classroomId = classroomId, startTime = startTime, endTime = endTime, headcount = headcount,
)

internal fun RoomOccupancyDeltaEntity.toDTO() = RoomOccupancyDeltaDTO(
    id = id, type = type, startDate = startDate, endDate = endDate,
    newStartTime = newStartTime, newEndTime = newEndTime, newClassroomId = newClassroomId, reason = reason,
)

// ---- 중복 ----

internal fun SuppressDuplicateOccupancyEntity.toDTO() =
    SuppressDuplicateOccupancyDTO(occupancyId1 = occupancyId1, occupancyId2 = occupancyId2, reason = reason)

internal fun SuppressDuplicateOccupancyDTO.toEntity() =
    SuppressDuplicateOccupancyEntity(occupancyId1 = occupancyId1, occupancyId2 = occupancyId2, reason = reason)

// ---- 뷰 결과(읽기 전용) ----

internal fun EffectiveOccupancyView.toDTO() = EffectiveOccupancyDTO(
    occupancyId = occupancyId, usageId = usageId, date = date, classroomId = classroomId,
    startTime = startTime, endTime = endTime, exceptionId = exceptionId, usageType = usageType,
    usageName = usageName, userName = userName, department = department, headcount = headcount, isPending = isPending,
)

internal fun ConflictView.toDTO() = ConflictDTO(
    classroomId = classroomId, date = date,
    occupancyId1 = occupancyId1, usageId1 = usageId1, startTime1 = startTime1, endTime1 = endTime1,
    occupancyId2 = occupancyId2, usageId2 = usageId2, startTime2 = startTime2, endTime2 = endTime2,
)
