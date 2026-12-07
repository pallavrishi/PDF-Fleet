package com.example.stage6

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiQuotaStatus(
    val usedToday: Int = 0,
    val dailyLimit: Int = AiFreeTierGuard.DEFAULT_DAILY_LIMIT,
    val lastRequestTimestampMs: Long = 0L,
) {
    val remainingToday: Int
        get() = (dailyLimit - usedToday).coerceAtLeast(0)

    val isDailyLimitReached: Boolean
        get() = remainingToday <= 0
}

sealed interface AiQuotaCheckResult {
    data object Allowed : AiQuotaCheckResult
    data class DailyLimitReached(val dailyLimit: Int) : AiQuotaCheckResult
    data class CooldownActive(val remainingSeconds: Int) : AiQuotaCheckResult
}

/**
 * Client-side per-device free-tier protection for Firebase AI Logic (Spark plan).
 *
 * Enforces:
 * 1. A per-device daily cap on cloud AI requests (auto-resets at local midnight).
 * 2. A short cooldown between consecutive cloud requests to stop spam / rapid double-taps.
 *
 * Cached local hits bypass this guard completely so repeat views cost 0 quota.
 */
class AiFreeTierGuard internal constructor(
    private val prefs: SharedPreferences,
    private val dailyLimit: Int = DEFAULT_DAILY_LIMIT,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val dayKeyProvider: (Long) -> String = { millis ->
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    },
) {

    companion object {
        const val DEFAULT_DAILY_LIMIT = 20
        const val DEFAULT_COOLDOWN_MS = 4_000L

        private const val PREFS_NAME = "pdf_fleet_ai_free_tier_quota"
        private const val KEY_DAY = "quota_day_key"
        private const val KEY_USED_COUNT = "quota_used_count"
        private const val KEY_LAST_REQUEST_MS = "quota_last_request_ms"

        @Volatile
        private var sharedInstance: AiFreeTierGuard? = null

        fun getInstance(context: Context): AiFreeTierGuard {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: AiFreeTierGuard(
                    prefs = context.applicationContext.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE,
                    ),
                ).also { sharedInstance = it }
            }
        }
    }

    private val lock = Any()
    private val _status = MutableStateFlow(readStatusLocked())
    val status: StateFlow<AiQuotaStatus> = _status.asStateFlow()

    fun refreshStatus(): AiQuotaStatus = synchronized(lock) {
        val current = readStatusLocked()
        _status.value = current
        current
    }

    /**
     * Checks whether a new cloud AI request is permitted right now.
     * Pass [enforceCooldown] = false for subsequent pages inside an already-approved
     * multi-page batch (such as multi-page OCR translation) so batches finish smoothly.
     */
    fun checkCanProceed(enforceCooldown: Boolean = true): AiQuotaCheckResult = synchronized(lock) {
        val now = nowProvider()
        val current = readStatusLocked(now)
        _status.value = current

        if (current.isDailyLimitReached) {
            return@synchronized AiQuotaCheckResult.DailyLimitReached(current.dailyLimit)
        }

        if (enforceCooldown && current.lastRequestTimestampMs > 0L) {
            val elapsed = now - current.lastRequestTimestampMs
            if (elapsed in 0 until cooldownMs) {
                val remainingMs = cooldownMs - elapsed
                val remainingSec = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(1)
                return@synchronized AiQuotaCheckResult.CooldownActive(remainingSec)
            }
        }

        AiQuotaCheckResult.Allowed
    }

    /**
     * Atomically checks daily quota & cooldown and immediately marks the dispatch timestamp
     * inside a single synchronized lock so simultaneous taps/threads cannot race past cooldown.
     */
    fun tryAcquireRequestSlot(enforceCooldown: Boolean = true): AiQuotaCheckResult = synchronized(lock) {
        val now = nowProvider()
        val current = readStatusLocked(now)
        _status.value = current

        if (current.isDailyLimitReached) {
            return@synchronized AiQuotaCheckResult.DailyLimitReached(current.dailyLimit)
        }

        if (enforceCooldown && current.lastRequestTimestampMs > 0L) {
            val elapsed = now - current.lastRequestTimestampMs
            if (elapsed in 0 until cooldownMs) {
                val remainingMs = cooldownMs - elapsed
                val remainingSec = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(1)
                return@synchronized AiQuotaCheckResult.CooldownActive(remainingSec)
            }
        }

        prefs.edit()
            .putString(KEY_DAY, dayKeyProvider(now))
            .putInt(KEY_USED_COUNT, current.usedToday)
            .putLong(KEY_LAST_REQUEST_MS, now)
            .apply()
        _status.value = current.copy(lastRequestTimestampMs = now)
        AiQuotaCheckResult.Allowed
    }

    /**
     * Records the dispatch timestamp as soon as a cloud request starts so rapid
     * retries or double-taps cannot bypass the cooldown window.
     */
    fun markRequestStarted() = synchronized(lock) {
        val now = nowProvider()
        val current = readStatusLocked(now)
        prefs.edit()
            .putString(KEY_DAY, dayKeyProvider(now))
            .putInt(KEY_USED_COUNT, current.usedToday)
            .putLong(KEY_LAST_REQUEST_MS, now)
            .apply()
        _status.value = current.copy(lastRequestTimestampMs = now)
    }

    /**
     * Increments today's used quota count after a cloud AI response succeeds.
     * Failed offline / cancelled / transient attempts do not consume the user's daily budget.
     */
    fun recordSuccessfulRequest(): AiQuotaStatus = synchronized(lock) {
        val now = nowProvider()
        val today = dayKeyProvider(now)
        val current = readStatusLocked(now)
        val nextCount = (current.usedToday + 1).coerceAtMost(dailyLimit)
        prefs.edit()
            .putString(KEY_DAY, today)
            .putInt(KEY_USED_COUNT, nextCount)
            .putLong(KEY_LAST_REQUEST_MS, now)
            .apply()
        val updated = AiQuotaStatus(
            usedToday = nextCount,
            dailyLimit = dailyLimit,
            lastRequestTimestampMs = now,
        )
        _status.value = updated
        updated
    }

    private fun readStatusLocked(now: Long = nowProvider()): AiQuotaStatus {
        val today = dayKeyProvider(now)
        val savedDay = prefs.getString(KEY_DAY, null)
        val lastMs = prefs.getLong(KEY_LAST_REQUEST_MS, 0L)

        if (savedDay != today) {
            // New calendar day: reset daily counter cleanly
            if (savedDay != null) {
                prefs.edit()
                    .putString(KEY_DAY, today)
                    .putInt(KEY_USED_COUNT, 0)
                    .apply()
            }
            return AiQuotaStatus(
                usedToday = 0,
                dailyLimit = dailyLimit,
                lastRequestTimestampMs = if (lastMs <= now) lastMs else 0L,
            )
        }

        val used = prefs.getInt(KEY_USED_COUNT, 0).coerceIn(0, dailyLimit)
        return AiQuotaStatus(
            usedToday = used,
            dailyLimit = dailyLimit,
            lastRequestTimestampMs = if (lastMs <= now) lastMs else 0L,
        )
    }
}
