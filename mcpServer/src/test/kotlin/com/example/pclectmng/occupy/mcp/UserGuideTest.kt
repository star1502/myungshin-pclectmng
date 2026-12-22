package com.example.pclectmng.occupy.mcp

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 설명서가 서버에 담기고, 화면에서 할 일을 물으면 맞는 쪽이 앞에 나오는지 */
class UserGuideTest {
    private fun top(text: String) = UserGuide.search(text).take(5).map { it.number }

    @Test
    fun everyPageIsReadable() {
        val numbered = UserGuide.pages.mapNotNull { it.number }
        assertEquals(numbered.sorted().distinct(), numbered)
        assertTrue(numbered.size > 70 && 1 !in numbered && 2 !in numbered, "표지와 목차는 뺀다")
        assertTrue(UserGuide.pages.all { it.title.isNotBlank() && it.text.length > 50 })
        // 표는 행마다 한 줄이다.
        assertTrue(UserGuide.pages.flatMap { it.text.lines() }.any { it.startsWith("등록·출력 | Ctrl + N |") })
    }

    /** 쪽 번호가 바뀌면 여기도 고친다. */
    @Test
    fun findsTheScreenForEachTask() {
        for ((text, page) in listOf("휴강 해제" to 70, "하루만 수정" to 63, "예약 확정" to 56, "Excel 저장" to 82, "공휴일 추가" to 78, "단축키" to 84, "영구 삭제" to 68, "무시 풀기" to 76, "학기추가" to 77, "PDF" to 81)) {
            assertContains(top(text), page, text)
        }
    }

    @Test
    fun findsWhatTheManualLacks() {
        assertNull(UserGuide.search("Claude 연결").first().number)
        assertEquals(emptyList(), UserGuide.search("없는낱말"))
    }
}
