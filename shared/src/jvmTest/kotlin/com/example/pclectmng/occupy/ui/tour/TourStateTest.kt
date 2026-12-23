package com.example.pclectmng.occupy.ui.tour

import androidx.compose.ui.input.key.Key
import com.example.pclectmng.occupy.ui.View
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TourStateTest {
    @Test
    fun screenToursAreSharedAndDoNotInterruptAnOpenTour() {
        val seen = mutableSetOf<String>()
        val state = TourState(seen, {}, {}, {})
        state.showFirstVisit(View.List)
        state.showFirstVisit(View.Overview)
        assertSame(ScreenTours[View.List], state.current)
        state.next()
        state.showFirstVisit(View.Classes)
        assertNull(state.current)
        state.showFirstVisit(View.Overview)
        assertSame(ScreenTours[View.Overview], state.current)
    }

    @Test
    fun keysAndButtonsUseTheSameStepsAndFinishOnce() {
        val recorded = mutableListOf<String>()
        var finished = 0
        val state = TourState(mutableSetOf(), { recorded.add(it) }, {}, { finished++ })
        assertFalse(state.handleKey(Key.Enter))
        state.start()
        assertTrue(state.handleKey(Key.DirectionLeft))
        assertEquals(0, state.index)
        state.next()
        assertEquals(1, state.index)
        state.handleKey(Key.DirectionLeft)
        assertEquals(0, state.index)
        state.handleKey(Key.Enter)
        assertEquals(1, state.index)
        assertTrue(state.handleKey(Key.Escape))
        assertNull(state.current)
        state.end()
        assertEquals(1, finished)
        assertEquals(setOf(CoreTour.id, FullTour.id) + ScreenTours.values.map { it.id }, recorded.toSet())
        assertEquals(recorded.distinct(), recorded)
    }
}
