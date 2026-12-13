package fructus.math

import kotlin.math.pow

/**
 * Returns of a constant-maturity bond, rebuilt from its yields.
 *
 * Each period the holder buys a bond at par, with a coupon equal to the yield at the start of the
 * period and `maturityYears` to run. At the end of the period the bond is priced at the new yield
 * with one period less to run, and sold. The return is the price change plus the coupon earned.
 * Coupons are semiannual, as for US Treasuries. This is the usual way to rebuild a bond index from
 * a published yield curve when no index exists.
 *
 * Yields are annual decimal fractions (0.05 is 5%).
 */
object BondMath {
    /**
     * The price of a bond with face value 1, paying `coupon` a year in two halves, with
     * `yearsToMaturity` left, priced at `yield`.
     */
    fun price(coupon: Double, yield: Double, yearsToMaturity: Double): Double {
        val halfYears = 2.0 * yearsToMaturity
        val discount = (1.0 + yield / 2.0).pow(-halfYears)
        val annuity = if (yield == 0.0) halfYears / 2.0 else (1.0 - discount) / yield
        return coupon * annuity + discount
    }

    /**
     * One period's total return of a par bond bought at `startYield` and priced at `endYield`.
     * `periodsPerYear` is 12 for monthly yields.
     */
    fun parBondReturn(startYield: Double, endYield: Double, maturityYears: Double, periodsPerYear: Int = 12): Double {
        val held = 1.0 / periodsPerYear
        val endPrice = price(coupon = startYield, yield = endYield, yearsToMaturity = maturityYears - held)
        return endPrice - 1.0 + startYield * held
    }

    /** The income part of [parBondReturn]: the coupon earned over one period. */
    fun parBondIncome(startYield: Double, periodsPerYear: Int = 12): Double = startYield / periodsPerYear
}
