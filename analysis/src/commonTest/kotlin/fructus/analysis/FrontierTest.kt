package fructus.analysis

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FrontierTest {
    @Test
    fun `the lattice holds every mix once and each adds up to one`() {
        val mixes = Frontier.lattice(3, 10)
        assertEquals(66, mixes.size)
        assertEquals(66L, Frontier.latticeSize(3, 10))
        assertTrue(mixes.all { kotlin.math.abs(it.sum() - 1.0) < 1e-12 && it.all { w -> w >= 0.0 } })
        assertEquals(66, mixes.map { it.toList() }.toSet().size)
        assertEquals(listOf(1.0, 0.0, 0.0), mixes.first().toList())
    }

    @Test
    fun `the step is the finest that fits the budget`() {
        assertEquals(100, Frontier.divisionsFor(2, 5000))
        assertEquals(100, Frontier.divisionsFor(3, 5151))
        assertEquals(50, Frontier.divisionsFor(3, 5000))
        assertEquals(10, Frontier.divisionsFor(6, 5000))
    }

    @Test
    fun `the efficient set drops every mix another beats`() {
        fun p(risk: Double, reward: Double) = FrontierPoint(doubleArrayOf(), risk, reward)
        val points = listOf(p(0.10, 0.05), p(0.05, 0.02), p(0.08, 0.03), p(0.12, 0.04), p(0.05, 0.01), p(0.20, 0.07))
        val e = Frontier.efficient(points)
        assertEquals(listOf(0.05 to 0.02, 0.08 to 0.03, 0.10 to 0.05, 0.20 to 0.07), e.map { it.risk to it.reward })
        assertEquals(0.03, Frontier.bestAtRisk(points, 0.09)!!.reward)
        assertNull(Frontier.bestAtRisk(points, 0.01))
    }
}
