package com.mmetem55.vardimi.data

import android.content.SharedPreferences

/** Sliding-window limiter for the live-position service (official limit: 100 requests / hour). */
class RateLimiter(private val prefs: SharedPreferences, private val max: Int = 94, private val windowMs: Long = 3_600_000L) {
    private val stamps = ArrayDeque<Long>()
    init { prefs.getString("calls", "")?.split(',')?.mapNotNull { it.toLongOrNull() }?.sorted()?.forEach { stamps.addLast(it) }; prune() }

    @Synchronized private fun prune() { val now = System.currentTimeMillis(); while (stamps.isNotEmpty() && now - stamps.first() > windowMs) stamps.removeFirst() }
    @Synchronized fun used(): Int { prune(); return stamps.size }
    val limit get() = max
    @Synchronized fun tryAcquire(): Boolean {
        prune()
        if (stamps.size >= max) return false
        stamps.addLast(System.currentTimeMillis())
        prefs.edit().putString("calls", stamps.joinToString(",")).apply()
        return true
    }
    /** ms until a slot frees up (0 if available now). */
    @Synchronized fun waitMs(): Long { prune(); return if (stamps.size < max) 0 else windowMs - (System.currentTimeMillis() - stamps.first()) }
}
