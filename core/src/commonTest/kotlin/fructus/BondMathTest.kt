package fructus

import fructus.math.BondMath
import fructus.math.Compounding
import fructus.math.MonthValue
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BondMathTest {
    @Test
    fun `a bond priced at its own coupon is at par`() {
        assertEquals(1.0, BondMath.price(coupon = 0.05, yield = 0.05, yearsToMaturity = 9.75), 1e-12)
    }

    @Test
    fun `an unchanged yield earns one month of coupon`() {
        assertEquals(0.05 / 12, BondMath.parBondReturn(0.05, 0.05, maturityYears = 10.0), 1e-12)
    }

    @Test
    fun `a rising yield loses about duration times the rise`() {
        // A 10-year par bond at 5% has a modified duration near 7.8: a 1-point rise costs about 7.4% net of the coupon.
        val r = BondMath.parBondReturn(0.05, 0.06, maturityYears = 10.0)
        assertTrue(r < -0.06 && r > -0.08, "return $r")
    }

    @Test
    fun `a zero yield has a finite price`() {
        assertEquals(1.0, BondMath.price(coupon = 0.0, yield = 0.0, yearsToMaturity = 5.0), 1e-12)
    }

    @Test
    fun `only complete years are compounded`() {
        val months = (1..12).map { MonthValue(2000, it, 0.01) } + (1..6).map { MonthValue(2001, it, 0.01) }
        val annual = Compounding.annualFromMonthly(months)
        assertEquals(setOf(2000), annual.keys)
        assertTrue(abs(annual.getValue(2000) - (1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 * 1.01 - 1)) < 1e-12)
    }

    @Test
    fun `changes are keyed by the later period`() {
        assertEquals(mapOf(2001 to 0.1), Compounding.changes(mapOf(2000 to 100.0, 2001 to 110.0)).mapValues { (_, v) -> (v * 1e9).toLong() / 1e9 })
    }
}
