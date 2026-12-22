package com.studytimer.app.ui.history

import com.studytimer.app.domain.stats.SubjectBreakdownItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectDonutModelTest {
    private fun item(id: String?, time: Long) =
        SubjectBreakdownItem(id, id ?: "Unassigned", 0xFF778899, time, 1, 0f)

    @Test
    fun solidPieIncludesInnerAreaAndRejectsOutsideTaps() {
        val pie = SubjectDonutModel(listOf(item("A", 1), item("B", 1)))
        assertEquals(0, pie.sliceAt(0.1f, 0f, solid = true))
        assertEquals(1, pie.sliceAt(-0.1f, 0f, solid = true))
        assertNull(pie.sliceAt(0.1f, 0f))
        assertNull(pie.sliceAt(1.1f, 0f, solid = true))
    }

    @Test
    fun externalLabelsSpreadIndependentlyNearEdges() {
        val positions = spreadPieLabels(listOf(-99f, -99f, 98f, 99f, 99f),
            listOf(false, false, true, true, false), 100f, 16f)
        assertEquals(listOf(-99f, -83f, 84f, 100f, 99f), positions)
    }

    @Test
    fun emptyOrZeroTimeCreatesNoArcs() {
        val model = SubjectDonutModel(listOf(item("zero", 0), item("invalid", -1)))
        assertTrue(model.slices.isEmpty())
        assertEquals(0L, model.totalMs)
        assertEquals("0%", model.percentage(0))
        assertNull(model.sliceAt(0f, -0.8f))
    }

    @Test
    fun singleUnassignedSubjectFillsTheWholeRing() {
        val model = SubjectDonutModel(listOf(item(null, 65_000)))
        assertEquals(360.0, model.slices.single().sweepDegrees, 0.0)
        assertEquals("100%", model.percentage(65_000))
        assertEquals(0, model.sliceAt(-0.8f, 0f))
        assertNull(model.sliceAt(0f, 0f))
        assertNull(model.sliceAt(0.9f, 0.9f))
    }

    @Test
    fun hitTestingRunsClockwiseFromNoonWithNoOverlapAtBoundaries() {
        val model = SubjectDonutModel(listOf(item("A", 2), item("B", 2), item("C", 4)))
        assertEquals("C", model.slices.first().members.single().subjectName)
        assertEquals(0, model.sliceAt(0f, -0.8f))
        assertEquals(0, model.sliceAt(0.8f, 0f))
        assertEquals(1, model.sliceAt(0f, 0.8f))
        assertEquals(2, model.sliceAt(-0.8f, 0f))
    }

    @Test
    fun groupingKeepsEverySubjectAndEveryMillisecondExactlyOnce() {
        val items = (1..9).map { item(it.toString(), it * 1000L) }
        val model = SubjectDonutModel(items)
        assertEquals(7, model.slices.size)
        assertEquals(3, model.slices.last().members.size)
        assertEquals(6_000L, model.slices.last().durationMs)
        assertEquals(45_000L, model.totalMs)
        assertEquals(model.totalMs, model.slices.sumOf { it.durationMs })
        assertEquals(items.reversed(), model.slices.flatMap { it.members })
        assertEquals(360.0, model.slices.last().endDegrees, 0.0)
        assertEquals("13.3%", model.percentage(6_000))
        assertTrue(SubjectDonutModel(items.take(7)).slices.all { it.members.size == 1 })
    }

    @Test
    fun smallSlicesRemainSelectableAndNeverRoundDownToZero() {
        val model = SubjectDonutModel(listOf(item("A", 9999), item("B", 1)))
        assertEquals("<0.1%", model.percentage(1))
        assertEquals(">99.9%", model.percentage(9999))
        assertEquals(1, model.sliceAt(-0.0002f, -0.8f))
    }
}
