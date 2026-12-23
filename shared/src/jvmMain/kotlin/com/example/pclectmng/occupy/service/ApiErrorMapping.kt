package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.db.ConstraintViolation
import com.example.pclectmng.occupy.db.MissingTargetException
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.db.StorageFailure
import com.example.pclectmng.occupy.format.withJosa
import com.example.pclectmng.occupy.model.RuleViolation
import com.example.pclectmng.occupy.model.TargetKind

/** 미리보기에서 난 예외를 저장할 때와 같은 문장으로 바꾼다. 예외의 원문은 화면에 내보내지 않는다. */
internal fun previewSentence(e: Throwable): String {
    val failure = (e as? Exception)?.toApiException() ?: return e::class.simpleName.orEmpty()
    return if (failure.error == ApiError.IN_USE) GONE_WHILE_BOOKING else failure.message
}

/** 손상된 파일을 열다가 처음 읽는 목록에서 실패했다 */
private const val CORRUPT_ON_OPEN = "ERR_DBCORRUPTED_CANTREAD: 데이터베이스가 손상되어 데이터를 불러올 수 없습니다."

/** 파일을 여는 중에 난 실패의 문장. 손상은 처음 읽는 목록에서 드러나므로, 불러오지 못했다는 문장으로 바꾼다. */
internal fun ApiException.whileOpening(): ApiException =
    if (cause is StorageFailure.Corrupt) ApiException(error, CORRUPT_ON_OPEN, cause, target) else this

/** 문장에 적는 파일 경로 */
private fun StorageFailure.path(): String = file?.toAbsolutePath()?.toString() ?: "(메모리)"

/** 없는 대상을 알리는 문장 */
internal fun missingSentence(kind: TargetKind) = "${withJosa(kind.label, "이", "가")} 없습니다. 다른 곳에서 먼저 지웠을 수 있습니다."

/**
 * 저장소와 규칙 검사에서 난 예외를 계약의 실패로 바꾼다: 갈래([ApiError]), 없는 대상의 종류, 사용자에게 보여 줄 문장.
 * 문장은 여기서 정한다. 저장소에서는 무엇이 잘못됐는지만 전달되고, 화면에는 받은 문장이 그대로 표시된다.
 *
 * 거절로 나가는 것은 그렇게 알리려고 만든 전용 예외뿐이다: 대상 없음([MissingTargetException]), 규칙 위반([RuleViolation]),
 * 저장소 제약([ConstraintViolation]). 그 밖의 예외는 일반 `require`·컬렉션 함수에서 난 것까지 모두 예상하지 못한 실패
 * ([ApiError.FAILED])다. 코드의 실수가 ‘요청이 거절됐다’로 보이지 않게 한다.
 */
internal fun Exception.toApiException(): ApiException = when (this) {
    is ApiException -> this
    is MissingTargetException -> ApiException(ApiError.NOT_FOUND, missingSentence(kind), this, kind)
    is RuleViolation -> ApiException(ApiError.INVALID, message.orEmpty(), this)
    is ConstraintViolation.ForeignKey -> ApiException(ApiError.IN_USE, "다른 기록에서 이 항목을 참조하고 있어 변경 내용이 저장되지 않았습니다. 그 기록을 먼저 정리하세요.", this)
    is ConstraintViolation.Unique -> ApiException(ApiError.DUPLICATE, "같은 이름이 이미 있어 변경 내용이 저장되지 않았습니다. 다른 이름을 입력하세요.", this)
    is ConstraintViolation.OccupancyOutsideUsage -> ApiException(ApiError.OUTSIDE_USAGE, "세부 장소사용은 사용 기간 안에 있어야 합니다.", this)
    is ConstraintViolation.ExceptionOverlap -> ApiException(ApiError.EXCEPTION_OVERLAP, "이 날짜에 이미 일시 변경이 있습니다. 기존 일시 변경을 먼저 삭제하세요.", this)
    // 어느 날짜인지는 저장 전 확인(domain의 invertedDaysSentence)에서 알린다. 여기는 그 확인을 지나온 경우의 안전망이다.
    is ConstraintViolation.ExceptionTimeInverted -> ApiException(ApiError.INVALID, "일시 변경된 날짜의 시작, 종료 시간이 잘못되었습니다.", this)
    is StorageFailure.ReadOnly -> ApiException(ApiError.FAILED, "ERR_RDONLY: 데이터베이스에 저장을 시도했지만 파일이 읽기 전용 상태입니다. 데이터베이스 파일 경로: ${path()}", this)
    is StorageFailure.Busy -> {
        val reason = if (waitedSeconds == 0) "다른 프로그램이 데이터베이스를 사용 중입니다. 잠시 후 다시 시도하세요."
        else "데이터베이스에 저장하기 위해 ${waitedSeconds}초 동안 기다렸지만 아직도 사용 중입니다."
        ApiException(ApiError.FAILED, "ERR_DBISBUSY: $reason\n데이터베이스 파일 경로: ${path()}", this)
    }
    is StorageFailure.Corrupt -> ApiException(ApiError.FAILED, "ERR_DBCORRUPTED: 데이터베이스가 손상되어 사용할 수 없습니다.", this)
    is StorageFailure.FullOrDisconnected -> ApiException(ApiError.FAILED, "ERR_FULL_OR_DISCONNECT: 데이터베이스가 가득 찼거나 데이터베이스에 연결할 수 없습니다.", this)
    is StorageFailure.NotDatabase -> ApiException(ApiError.FAILED, "ERR_NOT_SQLITE: 형식이 데이터베이스가 아닙니다.", this)
    is StorageFailure.CannotOpen -> ApiException(ApiError.FAILED, "ERR_NO_PERMISSION: 데이터베이스 파일을 열 권한이 없거나 그런 폴더가 없습니다.", this)
    is StorageFailure.VersionMismatch -> ApiException(ApiError.FAILED, "ERR_VERSION_MISMATCHING: 이 데이터베이스 파일 구조의 버전은 ${fileVersion}이지만 실제 구조가 다릅니다.", this)
    is StorageFailure.TooOld -> ApiException(ApiError.FAILED, "ERR_VERSION_TOO_OLD: 이 데이터베이스 파일 구조의 버전은 ${fileVersion}입니다. 버전 ${SqliteConnector.OLDEST_SCHEMA_VERSION}보다 오래된 파일은 열 수 없습니다.", this)
    else -> ApiException(ApiError.FAILED, "변경 내용이 저장되지 않았습니다. (${message ?: this::class.simpleName})", this)
}
