package app.detour

import java.text.DateFormat
import java.util.Date
import java.util.Random
import kotlin.math.max
import kotlin.math.min

/** What a pair does this block. */
data class Outcome(
    /** True: the restricted app is allowed (after the wait). */
    val open: Boolean,
    /** When not open: the swap app that owns this block. */
    val swap: String?,
    /** True when the user took the one-way switch this block. */
    val locked: Boolean,
)

/**
 * Splits time into 30-minute blocks and rolls each pair once per block, weighted by the shares.
 * The roll is deterministic (seed + block + pair), so reopening the app never changes the answer.
 */
object Schedule {
    const val BLOCK_MS = 30L * 60L * 1000L
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun blockIndex(now: Long = System.currentTimeMillis()): Long = now / BLOCK_MS
    fun blockEnd(now: Long = System.currentTimeMillis()): Long = (blockIndex(now) + 1) * BLOCK_MS

    /**
     * Shares after easing off: the restricted app loses [Settings.easeOffPerDay] points a day
     * (down to the floor), and the points go to the swap apps in proportion.
     * Returns the restricted app first, then the swaps.
     */
    fun effectiveShares(s: Settings, pair: AppPair, time: Long = System.currentTimeMillis()): List<kotlin.Pair<String, Double>> {
        val target = pair.target ?: return emptyList()
        val started = if (s.startedAt == 0L) time else s.startedAt
        val days = max(0L, time - started).toDouble() / DAY_MS
        val base = pair.targetShare.toDouble()
        val floor = min(base, s.easeOffFloor.toDouble())
        val cut = if (pair.swaps.isEmpty()) 0.0 else min(base - floor, s.easeOffPerDay * days)
        val swapTotal = pair.swaps.sumOf { it.share }.toDouble()
        val out = mutableListOf(target to base - cut)
        pair.swaps.forEach { sw ->
            val extra = if (swapTotal > 0) cut * sw.share / swapTotal else cut / pair.swaps.size
            out += sw.pkg to sw.share + extra
        }
        return out
    }

    fun openChance(s: Settings, pair: AppPair, now: Long = System.currentTimeMillis()): Int =
        effectiveShares(s, pair, blockIndex(now) * BLOCK_MS).firstOrNull()?.second?.let { Math.round(it).toInt() } ?: 0

    fun outcome(s: Settings, pair: AppPair, now: Long = System.currentTimeMillis()): Outcome {
        val block = blockIndex(now)
        s.lockFor(pair.id)?.let { (b, pkg) -> if (b == block) return Outcome(false, pkg, true) }

        val shares = effectiveShares(s, pair, block * BLOCK_MS)
        if (shares.isEmpty()) return Outcome(true, null, false)
        val total = shares.sumOf { it.second }
        val rng = Random(s.seed xor (block * -0x61c8864680b583ebL) xor (pair.id.hashCode().toLong() shl 17))
        var r = rng.nextDouble() * total
        for ((pkg, share) in shares) {
            r -= share
            if (r < 0) return if (pkg == pair.target) Outcome(true, null, false) else Outcome(false, pkg, false)
        }
        val last = shares.last().first
        return if (last == pair.target) Outcome(true, null, false) else Outcome(false, last, false)
    }

    fun formatTime(ms: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ms))
}

/** Keeps a list of shares summing to 100 when one of them changes. */
object Shares {
    /** Set index [i] to [v] and scale the others so the total stays 100. */
    fun set(values: IntArray, i: Int, v: Int) {
        val n = values.size
        if (n == 1) { values[0] = 100; return }
        values[i] = v.coerceIn(0, 100)
        val others = (0 until n).filter { it != i }
        distribute(values, others, 100 - values[i])
    }

    /** Make [values] add up to 100, keeping their proportions. */
    fun normalize(values: IntArray) {
        if (values.isEmpty()) return
        distribute(values, values.indices.toList(), 100)
    }

    private fun distribute(values: IntArray, idx: List<Int>, total: Int) {
        val sum = idx.sumOf { values[it] }.toDouble()
        val raw = idx.map { if (sum > 0) values[it] * total / sum else total.toDouble() / idx.size }
        val floors = raw.map { it.toInt() }
        var left = total - floors.sum()
        idx.forEachIndexed { k, at -> values[at] = floors[k] }
        // Hand out rounding leftovers to the biggest fractional parts.
        raw.indices.sortedByDescending { raw[it] - floors[it] }.forEach {
            if (left > 0) { values[idx[it]]++; left-- }
        }
    }
}
