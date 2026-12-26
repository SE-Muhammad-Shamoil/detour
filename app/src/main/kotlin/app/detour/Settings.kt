package app.detour

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A swap app and its share (0..100) of the half hours. */
data class Swap(val pkg: String, var share: Int)

/**
 * One restricted app and the apps that can replace it.
 * [targetShare] + the swaps' shares always add up to 100.
 */
data class AppPair(
    val id: String = UUID.randomUUID().toString(),
    var target: String? = null,
    var targetShare: Int = 50,
    val swaps: MutableList<Swap> = mutableListOf(),
    var enabled: Boolean = true,
) {
    val isComplete get() = target != null && swaps.isNotEmpty() && targetShare + swaps.sumOf { it.share } == 100

    fun copyDeep() = copy(swaps = swaps.map { it.copy() }.toMutableList())

    fun toJson() = JSONObject().apply {
        put("id", id); put("target", target); put("targetShare", targetShare); put("enabled", enabled)
        put("swaps", JSONArray().apply { swaps.forEach { put(JSONObject().put("pkg", it.pkg).put("share", it.share)) } })
    }

    companion object {
        fun fromJson(o: JSONObject): AppPair {
            val arr = o.optJSONArray("swaps") ?: JSONArray()
            return AppPair(
                id = o.getString("id"),
                target = o.optString("target").ifEmpty { null },
                targetShare = o.optInt("targetShare", 50),
                swaps = MutableList(arr.length()) { arr.getJSONObject(it).let { s -> Swap(s.getString("pkg"), s.getInt("share")) } },
                enabled = o.optBoolean("enabled", true),
            )
        }
    }
}

/** Everything the user configures, plus counters. Backed by SharedPreferences. */
class Settings(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("detour2", Context.MODE_PRIVATE)

    // ---- Pairs
    var pairs: List<AppPair>
        get() = try {
            val arr = JSONArray(p.getString("pairs", "[]"))
            List(arr.length()) { AppPair.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { emptyList() }
        set(v) = p.edit().putString("pairs", JSONArray().apply { v.forEach { put(it.toJson()) } }.toString()).apply()

    fun pair(id: String?) = pairs.firstOrNull { it.id == id }

    /** The active pair restricting [pkg], if any. */
    fun pairFor(pkg: String) = pairs.firstOrNull { it.enabled && it.isComplete && it.target == pkg }

    fun activePairs() = pairs.filter { it.enabled && it.isComplete }

    fun save(pair: AppPair) {
        val list = pairs.toMutableList()
        val i = list.indexOfFirst { it.id == pair.id }
        if (i >= 0) list[i] = pair else list.add(pair)
        pairs = list
    }

    fun delete(id: String) { pairs = pairs.filterNot { it.id == id } }

    // ---- Locks: taking the one-way switch locks that pair for the rest of the block
    fun lockFor(pairId: String): kotlin.Pair<Long, String>? {
        val raw = p.getString("lock_$pairId", null) ?: return null
        val (block, pkg) = raw.split("|", limit = 2).takeIf { it.size == 2 } ?: return null
        return block.toLongOrNull()?.let { it to pkg }
    }

    fun lock(pairId: String, block: Long, pkg: String) = p.edit().putString("lock_$pairId", "$block|$pkg").apply()

    // ---- Rules
    /** Seconds the gate makes you wait before "Continue" appears. */
    var waitSeconds: Int
        get() = p.getInt("wait", 10)
        set(v) = p.edit().putInt("wait", v).apply()

    /** Percentage points the restricted app's share drops each day. 0 = off. */
    var easeOffPerDay: Int
        get() = p.getInt("easeOff", 2)
        set(v) = p.edit().putInt("easeOff", v).apply()

    /** The restricted app's share never drops below this. */
    var easeOffFloor: Int
        get() = p.getInt("easeOffFloor", 10)
        set(v) = p.edit().putInt("easeOffFloor", v).apply()

    // ---- State
    var enabled: Boolean
        get() = p.getBoolean("enabled", false)
        set(v) = p.edit().putBoolean("enabled", v).apply()

    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) = p.edit().putBoolean("onboarded", v).apply()

    var walkthroughDone: Boolean
        get() = p.getBoolean("walkthroughDone", false)
        set(v) = p.edit().putBoolean("walkthroughDone", v).apply()

    /** When the ease-off clock started. 0 = never started. */
    var startedAt: Long
        get() = p.getLong("startedAt", 0L)
        set(v) = p.edit().putLong("startedAt", v).apply()

    /** Random seed for the rolls, so reopening the app can't re-roll a block. */
    var seed: Long
        get() = p.getLong("seed", 0L)
        set(v) = p.edit().putLong("seed", v).apply()

    // ---- Stats
    fun bump(key: String) = p.edit().putInt("stat_$key", stat(key) + 1).apply()
    fun stat(key: String): Int = p.getInt("stat_$key", 0)

    companion object {
        const val STAT_SWITCHED = "switched"      // chose a swap app from an open block
        const val STAT_REDIRECTED = "redirected"  // opened a restricted app in a swapped block
        const val STAT_CONTINUED = "continued"    // waited it out and went to the restricted app
    }
}

/** In-memory state for the current session. Lives as long as the process. */
object Session {
    /**
     * The restricted app the user waited through the gate for. Cleared as soon as they leave it,
     * so every new open goes through the gate again.
     */
    @Volatile var passPkg: String? = null
}
