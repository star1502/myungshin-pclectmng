package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.InstallType
import com.example.pclectmng.occupy.db.entity.ProgramId
import com.example.pclectmng.occupy.db.entity.requireNotBlank
import kotlinx.datetime.LocalDate


/** 프로그램 (program). name 은 대소문자 무시 UNIQUE. */
data class ProgramDTO(
    val id: ProgramId = ProgramId(0),
    val name: String,
) {
    init {
        requireNotBlank(name, "name")
    }
}

/** 강의실-프로그램 설치 정보 (classroom_program). PK = (classroomId, programId) */
data class ClassroomProgramDTO(
    val classroomId: ClassroomId,
    val programId: ProgramId,
    val installType: InstallType,
    /** 설치일 */
    val installedOn: LocalDate? = null,
    /** 설치자 이름 */
    val installerName: String? = null,
) {
    init {
        requireNotBlank(installerName, "installerName")
        require(installType != InstallType.USER_INSTALLED || (installedOn != null && installerName != null)) {
            "사용자 설치 프로그램은 설치일과 설치자 이름이 필요합니다."
        }
    }
}