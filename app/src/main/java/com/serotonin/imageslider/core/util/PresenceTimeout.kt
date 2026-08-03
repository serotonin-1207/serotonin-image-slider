package com.serotonin.imageslider.core.util

object PresenceTimeout {
    fun shouldProtect(lastSeenAt: Long, now: Long, absenceMinutes: Int): Boolean =
        now - lastSeenAt >= absenceMinutes.coerceIn(1, 120) * 60_000L
}
