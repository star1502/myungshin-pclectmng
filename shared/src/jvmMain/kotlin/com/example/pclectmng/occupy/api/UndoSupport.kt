package com.example.pclectmng.occupy.api

import java.nio.file.Path

/**
 * 되돌리기(Ctrl+Z)를 지원하는 저장소. 저장하기 직전의 내용을 [point]로 복사해 두고, 되돌릴 때 [restore]로 그 내용으로 바꾼다.
 * [dataVersion]은 다른 곳(다른 창, AI 연결, 다른 컴퓨터)에서 파일을 바꿀 때마다 바뀐다. 이 창에서 저장한 것으로는 바뀌지 않는다.
 */
interface UndoSupport {
    /** 지금 내용을 [file]에 복사한다. */
    fun point(file: Path)

    /** [file]에 복사해 둔 내용으로 바꾼다. */
    fun restore(file: Path)

    fun dataVersion(): Long
}
