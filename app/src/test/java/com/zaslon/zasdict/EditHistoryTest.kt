package com.zaslon.zasdict

import com.zaslon.zasdict.data.EditHistory
import com.zaslon.zasdict.data.EditStep
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class EditHistoryTest {

    private fun step(form: String) = EditStep(1, form, form, mapOf(1 to "a"), mapOf(1 to "b"))

    @Test
    fun undoThenRedo_returnsToSameStep() {
        val history = EditHistory()
        val first = step("x")
        val second = step("y")
        history.record(first)
        history.record(second)

        history.finishUndo(applied = true)
        assertSame(first, history.nextUndo)
        assertSame(second, history.nextRedo)

        history.finishRedo(applied = true)
        assertSame(second, history.nextUndo)
        assertNull(history.nextRedo)
    }

    @Test
    fun newEdit_dropsRedo() {
        val history = EditHistory()
        history.record(step("x"))
        history.finishUndo(applied = true)
        history.record(step("y"))
        assertNull(history.nextRedo)
    }

    @Test
    fun failedUndo_dropsStepAndExposesOlderOne() {
        val history = EditHistory()
        val first = step("x")
        history.record(first)
        history.record(step("y"))
        history.finishUndo(applied = false)
        assertSame(first, history.nextUndo)
        assertNull(history.nextRedo)
    }

    @Test
    fun overLimit_dropsOldest() {
        val history = EditHistory(limit = 1)
        history.record(step("x"))
        history.record(step("y"))
        history.finishUndo(applied = true)
        assertNull(history.nextUndo)
    }
}
