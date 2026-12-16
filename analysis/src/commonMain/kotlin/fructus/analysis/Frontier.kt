package fructus.analysis

/** One mix on a frontier chart: its weights (adding up to 1, in the order of the holdings), its risk, and its reward. */
class FrontierPoint(val weights: DoubleArray, val risk: Double, val reward: Double) {
    override fun toString(): String = "FrontierPoint(${weights.joinToString()}, risk=$risk, reward=$reward)"
}

/**
 * A historical efficient frontier, found by trying mixes rather than by solving for them.
 *
 * The usual frontier is solved from each holding's average return and the covariances between
 * them, which assumes returns are normal and that the average is what an investor gets. Here every
 * mix on a lattice is run through the history instead, so any measure of risk and reward can be
 * used: real growth, a withdrawal rate, the deepest fall. Weights run from 0 to 1, with no short
 * positions and no borrowing.
 */
object Frontier {
    /** The steps tried, finest first: a step of 1%, 2%, 5%, and so on. */
    private val DIVISIONS = listOf(100, 50, 25, 20, 10, 8, 5, 4, 3, 2, 1)

    /** How many mixes of `n` holdings a lattice of `divisions` steps holds: (divisions + n − 1) choose (n − 1). */
    fun latticeSize(n: Int, divisions: Int): Long {
        require(n >= 1 && divisions >= 1)
        var c = 1L
        for (k in 1 until n) c = c * (divisions + k) / k
        return c
    }

    /** The finest step whose lattice for `n` holdings has at most `maxMixes` mixes. */
    fun divisionsFor(n: Int, maxMixes: Int): Int = DIVISIONS.firstOrNull { latticeSize(n, it) <= maxMixes } ?: 1

    /** Every mix of `n` holdings in steps of 1/`divisions`, each as weights adding up to 1. */
    fun lattice(n: Int, divisions: Int): List<DoubleArray> {
        require(n >= 1 && divisions >= 1)
        val out = ArrayList<DoubleArray>(latticeSize(n, divisions).toInt())
        val counts = IntArray(n)
        fun fill(i: Int, left: Int) {
            if (i == n - 1) {
                counts[i] = left
                out += DoubleArray(n) { counts[it].toDouble() / divisions }
                return
            }
            for (k in left downTo 0) {
                counts[i] = k
                fill(i + 1, left - k)
            }
        }
        fill(0, divisions)
        return out
    }

    /**
     * The efficient mixes: those that no other mix beats, with no more risk and at least as much
     * reward. In order of rising risk, so each has more reward than the one before.
     */
    fun efficient(points: List<FrontierPoint>): List<FrontierPoint> {
        val sorted = points.sortedWith(compareBy<FrontierPoint> { it.risk }.thenByDescending { it.reward })
        val out = mutableListOf<FrontierPoint>()
        for (p in sorted) if (out.isEmpty() || p.reward > out.last().reward) out += p
        return out
    }

    /**
     * Improves `start` by moving weight between pairs of holdings, in whole-percent steps smaller
     * than the lattice's (10%, 5%, 2%, then 1%). Each pass takes the move that raises `score` most
     * while staying `feasible`; it stops when no move helps or after `maxEvaluations` mixes. A
     * lattice finds the right neighborhood and this finds the mix within it, so the answer does not
     * depend on the lattice's step.
     */
    fun refine(
        start: FrontierPoint,
        latticeStep: Double,
        evaluate: (DoubleArray) -> FrontierPoint?,
        score: (FrontierPoint) -> Double,
        feasible: (FrontierPoint) -> Boolean = { true },
        maxEvaluations: Int = 600,
    ): FrontierPoint {
        var best = start
        var bestScore = score(start)
        var evaluations = 0
        for (step in REFINE_STEPS.filter { it < latticeStep - 1e-9 }) {
            while (evaluations < maxEvaluations) {
                var move: FrontierPoint? = null
                var moveScore = bestScore
                val w = best.weights
                for (from in w.indices) {
                    if (w[from] < step - 1e-9) continue
                    for (to in w.indices) {
                        if (to == from) continue
                        val next = w.copyOf().also { it[from] = round(it[from] - step); it[to] = round(it[to] + step) }
                        val p = evaluate(next) ?: continue
                        evaluations++
                        if (feasible(p) && score(p) > moveScore + 1e-12) { move = p; moveScore = score(p) }
                    }
                }
                if (move == null) break
                best = move
                bestScore = moveScore
            }
        }
        return best
    }

    private val REFINE_STEPS = listOf(0.10, 0.05, 0.02, 0.01)

    private fun round(x: Double): Double = kotlin.math.round(x * 1e9) / 1e9

    /** The mix with the most reward among those with no more risk than `risk`, or null when none is that safe. */
    fun bestAtRisk(points: List<FrontierPoint>, risk: Double): FrontierPoint? =
        points.filter { it.risk <= risk + 1e-12 }.maxByOrNull { it.reward }
}
