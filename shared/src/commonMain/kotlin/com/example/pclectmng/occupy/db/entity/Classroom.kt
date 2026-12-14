package com.example.pclectmng.occupy.db.entity

import kotlinx.datetime.LocalDate

/**
 * 강의실 (classroom). (campus, name) 은 UNIQUE.
 * 설치된 프로그램(1:N)은 [ClassroomProgram] 으로 표현한다.
 */
data class Classroom(
    val id: Long = 0,
    val campus: Campus,
    val name: String,
    /** 수용정원 */
    val capacity: Int,
) {
    init {
        requireNotBlank(name, "name")
        require(capacity >= 0) { "capacity 는 0 이상이어야 합니다: $capacity" }
    }
}

/** 프로그램 (program). name 은 대소문자 무시 UNIQUE. */
data class Program(
    val id: Long = 0,
    val name: String,
) {
    init {
        requireNotBlank(name, "name")
    }
}

/** 강의실-프로그램 매핑 (classroom_program). PK = (classroomId, programId) */
data class ClassroomProgram(
    val classroomId: Long,
    val programId: Long,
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
