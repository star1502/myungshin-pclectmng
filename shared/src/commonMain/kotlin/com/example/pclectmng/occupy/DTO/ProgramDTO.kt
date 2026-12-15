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