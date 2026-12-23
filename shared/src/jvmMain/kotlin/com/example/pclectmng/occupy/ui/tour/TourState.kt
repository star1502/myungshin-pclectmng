package com.example.pclectmng.occupy.ui.tour

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import com.example.pclectmng.occupy.ui.View

/** 열린 파일의 안내 진행 상태. 안내 카드의 버튼을 누를 때와 단축키를 누를 때 같은 규칙으로 단계가 바뀐다. */
internal class TourState(
    private val seen: MutableSet<String>?,
    private val onSeen: (String) -> Unit,
    private val onStart: () -> Unit,
    private val onFinishGuide: () -> Unit,
) {
    val targets = mutableStateMapOf<String, Rect>()
    var current by mutableStateOf<Tour?>(null)
        private set
    var index by mutableIntStateOf(0)
        private set

    fun showFirstVisit(view: View) {
        if (seen == null || current != null) return
        ScreenTours[view]?.takeIf { it.id !in seen }?.let(::start)
    }

    fun start(tour: Tour = FullTour) {
        onStart()
        current = tour
        index = 0
    }

    fun previous() {
        if (index > 0) index--
    }

    fun next() {
        val tour = current ?: return
        if (index == tour.steps.lastIndex) end() else index++
    }

    fun end() {
        val ended = current ?: return
        current = null
        index = 0
        if (ended === CoreTour || ended === FullTour) onFinishGuide()
        val ids = if (ended === FullTour) {
            listOf(CoreTour.id, FullTour.id) + ScreenTours.values.map { it.id }.distinct()
        } else listOf(ended.id)
        ids.forEach {
            seen?.add(it)
            onSeen(it)
        }
    }

    /**
     * 안내 중에는 →·Enter를 누르면 다음 단계, ←를 누르면 이전 단계가 표시되고, Esc를 누르면 안내가 끝난다.
     * 다른 단축키는 화면으로 전달되지 않는다. 안내 중이었으면 true
     */
    fun handleKey(key: Key): Boolean {
        if (current == null) return false
        when (key) {
            Key.Escape -> end()
            Key.DirectionRight, Key.Enter -> next()
            Key.DirectionLeft -> previous()
        }
        return true
    }
}
