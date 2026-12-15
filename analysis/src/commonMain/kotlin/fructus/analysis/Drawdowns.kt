package fructus.analysis

/**
 * One fall from a high and the climb back. Years are calendar years, and levels are taken at the
 * end of each year, so `peakYear` is the last year-end at the high (the year before the series
 * starts, when the fall begins in its first year).
 */
data class DrawdownEpisode(
    val peakYear: Int,
    val troughYear: Int,
    /** The fall from the peak to the trough, as a negative fraction. */
    val depth: Double,
    /** The first year-end back at or above the peak, or null when the series ends below it. */
    val recoveryYear: Int?,
) {
    /** Years from the peak to the recovery, or to `lastYear` when not yet recovered. */
    fun yearsUnderWater(lastYear: Int): Int = (recoveryYear ?: lastYear) - peakYear
}

object Drawdowns {
    /** The level of 1 invested at the start: element 0 is 1.0 (the end of the year before), element k the end of year k. */
    fun growthPath(r: ReturnSeries): DoubleArray {
        val out = DoubleArray(r.size + 1)
        out[0] = 1.0
        for (t in 0 until r.size) out[t + 1] = out[t] * (1.0 + r[r.firstYear + t])
        return out
    }

    /** Every fall below a previous high, deepest first. */
    fun episodes(r: ReturnSeries): List<DrawdownEpisode> {
        val level = growthPath(r)
        val yearOf = { k: Int -> r.firstYear - 1 + k }
        val out = mutableListOf<DrawdownEpisode>()
        var peak = 0
        var k = 1
        while (k < level.size) {
            if (level[k] >= level[peak]) {
                peak = k
                k++
                continue
            }
            var trough = k
            var j = k
            while (j < level.size && level[j] < level[peak]) {
                if (level[j] < level[trough]) trough = j
                j++
            }
            out += DrawdownEpisode(
                peakYear = yearOf(peak),
                troughYear = yearOf(trough),
                depth = level[trough] / level[peak] - 1.0,
                recoveryYear = if (j < level.size) yearOf(j) else null,
            )
            peak = j.coerceAtMost(level.size - 1)
            k = j + 1
        }
        return out.sortedBy { it.depth }
    }
}
