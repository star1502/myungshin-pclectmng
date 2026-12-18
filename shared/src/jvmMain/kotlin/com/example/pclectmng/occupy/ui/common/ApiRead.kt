package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.ui.AppState

/** 실패도 같은 입력에 대한 결과로 유지한다. 입력이 바뀌거나 사용자가 재시도할 때만 다시 읽는다. */
internal class ApiRead<T>(val result: Result<T>, val retry: () -> Unit)

@Composable
internal fun <T> AppState.rememberApiRead(vararg keys: Any?, load: OccupyApi.() -> T): ApiRead<T> {
    var attempt by remember(api, revision, *keys) { mutableIntStateOf(0) }
    return remember(api, revision, *keys, attempt) {
        val result = try {
            Result.success(api.load())
        } catch (e: ApiException) {
            Result.failure(e)
        }
        ApiRead(result) { attempt++ }
    }
}

/** 필요한 데이터를 읽지 못한 대화상자에서는 닫기와 다시 확인만 허용한다. */
@Composable
internal fun <T : Any> AppState.dialogData(title: String, vararg keys: Any?, load: OccupyApi.() -> T): T? {
    return dialogValue(title, rememberApiRead(*keys, load = load))
}

@Composable
internal fun <T : Any> AppState.dialogValue(title: String, read: ApiRead<T>): T? {
    val error = read.result.exceptionOrNull()
    if (error != null) {
        MSDialog(title, footer = {
            MSButton("닫기", { sheet = null })
            MSButton("다시 확인", read.retry)
        }) {
            HelpText(error.message.orEmpty(), LocalPalette.current.danger, Lucide.circleAlert)
        }
    }
    return read.result.getOrNull()
}

/** 조회 오류를 빈 목록이나 0건으로 표시하지 않고, 실패한 영역에서만 다시 읽는다. */
@Composable
internal fun <T : Any> AppState.screenData(vararg keys: Any?, load: OccupyApi.() -> T): T? {
    val read = rememberApiRead(*keys, load = load)
    if (read.result.isFailure) ReadError(read)
    return read.result.getOrNull()
}

@Composable
internal fun ReadError(read: ApiRead<*>) {
    val error = read.result.exceptionOrNull() ?: return
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
        MSBannerText(Tone.Danger, error.message.orEmpty())
        MSButton("다시 확인", read.retry)
    }
}
