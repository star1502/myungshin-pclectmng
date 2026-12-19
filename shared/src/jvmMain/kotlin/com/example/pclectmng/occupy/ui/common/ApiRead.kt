package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.ui.AppState

/**
 * 조회 결과. 실패도 같은 입력에 대한 결과로 유지한다. 입력이 바뀌거나 사용자가 재시도할 때만 다시 읽는다.
 * [result]가 null이면 아직 한 번도 읽지 못한 것이다(조회를 작업 스레드에서 실행할 때 처음 잠깐).
 */
internal class ApiRead<T>(val result: Result<T>?, val retry: () -> Unit) {
    val value: T? get() = result?.getOrNull()
    val error: Throwable? get() = result?.exceptionOrNull()
    val loading: Boolean get() = result == null
}

/**
 * [compute]의 값. [keys]나 화면의 변경 번호가 바뀌면 다시 계산한다.
 * 조회를 작업 스레드에서 실행할 때는 거기서 계산하고, 새 값이 올 때까지 앞서 계산한 값을 그대로 돌려준다(처음에는 null).
 * 앞선 값을 잠깐이라도 보여 주면 안 되는 곳은 [resetOn]에 그 대상을 준다. 대상이 바뀌면 앞선 값을 버리고 null부터 시작한다.
 */
@Composable
internal fun <T : Any> AppState.rememberLoaded(vararg keys: Any?, resetOn: Any? = null, compute: () -> T): T? {
    if (!loadsInBackground) return remember(api, revision, resetOn, *keys) { compute() }
    val slot = remember(api, resetOn) { mutableStateOf<T?>(null) }
    DisposableEffect(api, revision, resetOn, *keys) {
        val drop = load(compute) { slot.value = it }
        onDispose(drop)
    }
    return slot.value
}

@Composable
internal fun <T> AppState.rememberApiRead(vararg keys: Any?, resetOn: Any? = null, load: OccupyApi.() -> T): ApiRead<T> {
    var attempt by remember(api, revision, *keys) { mutableIntStateOf(0) }
    val result = rememberLoaded(*keys, attempt, resetOn = resetOn) {
        try {
            Result.success(api.load())
        } catch (e: ApiException) {
            Result.failure(e)
        }
    }
    return ApiRead(result) { attempt++ }
}

/** 필요한 데이터를 읽지 못한 대화상자에서는 닫기와 다시 확인만 허용한다. */
@Composable
internal fun <T : Any> AppState.dialogData(title: String, vararg keys: Any?, load: OccupyApi.() -> T): T? {
    return dialogValue(title, rememberApiRead(*keys, load = load))
}

@Composable
internal fun <T : Any> AppState.dialogValue(title: String, read: ApiRead<T>): T? {
    val error = read.error
    if (error != null) {
        MSDialog(title, footer = {
            MSButton("닫기", { sheet = null })
            MSButton("다시 확인", read.retry)
        }) {
            HelpText(error.message.orEmpty(), LocalPalette.current.danger, Lucide.circleAlert)
        }
    }
    return read.value
}

/** 조회 오류를 빈 목록이나 0건으로 표시하지 않고, 실패한 영역에서만 다시 읽는다. */
@Composable
internal fun <T : Any> AppState.screenData(vararg keys: Any?, load: OccupyApi.() -> T): T? {
    val read = rememberApiRead(*keys, load = load)
    if (read.error != null) ReadError(read)
    return read.value
}

@Composable
internal fun ReadError(read: ApiRead<*>) {
    val error = read.error ?: return
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
        MSBannerText(Tone.Danger, error.message.orEmpty())
        MSButton("다시 확인", read.retry)
    }
}
