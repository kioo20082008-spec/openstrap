package org.openstrap.app.data.settings

/** When the strap was last charged ([atSeconds], epoch seconds) and its battery then ([percent], when known). */
data class LastCharge(val atSeconds: Long, val percent: Int?)

/**
 * What counts as the strap having been charged, from the battery readings the app sees. A strap off the wrist on its
 * charger is often out of reach, so a reading that is higher than the last by [JUMP] points or more also counts:
 * a battery only goes up by being charged.
 */
object ChargeLog {
    /** The rise, in battery points between two readings, that can only be a charge. */
    const val JUMP = 8

    /** Whether the reading [percent] is a charge: [charging] now, or [JUMP] or more above the [previous] reading. */
    fun charged(previous: Int?, percent: Int, charging: Boolean): Boolean =
        charging || (previous != null && percent - previous >= JUMP)
}

/** How fast the strap's battery goes down: [perDay] points a day, worked out over the last [hours] since a charge. */
data class BatteryDrain(val perDay: Int, val hours: Int)

/**
 * The battery readings since the last charge, kept as "epoch:percent" pairs (newest last) so the app can say how much
 * the strap loses a day. A charge starts the log again; only the last [WINDOW_S] counts toward the drain.
 */
object BatteryLog {
    const val WINDOW_S = 24 * 3600L
    /** Shorter than this and a point or two of rounding would swing the daily figure too far. */
    const val MIN_SPAN_S = 4 * 3600L
    /** Two weeks: the whole stretch since a charge, for the chart; a charge starts the log again anyway. */
    private const val KEEP_S = 14 * 24 * 3600L

    fun parse(log: String?): List<Pair<Long, Int>> =
        log.orEmpty().split(',').mapNotNull { e ->
            val at = e.substringBefore(':', "").toLongOrNull() ?: return@mapNotNull null
            val p = e.substringAfter(':', "").toIntOrNull() ?: return@mapNotNull null
            at to p
        }

    /** [log] with the reading [percent] at [at] added; a [charged] reading starts it again, and one while charging isn't kept. */
    fun append(log: String?, at: Long, percent: Int, charging: Boolean, charged: Boolean): String {
        val kept = if (charged) emptyList() else parse(log).filter { it.first >= at - KEEP_S && it.first <= at }
        val next = if (charging) kept else kept + (at to percent)
        return next.joinToString(",") { "${it.first}:${it.second}" }
    }

    /**
     * Points lost a day over the last [WINDOW_S] of [log] up to [now], or null while it covers under [MIN_SPAN_S].
     * [charge] (when the app saw the last charge end, and the battery then) starts the stretch when the log has
     * nothing as old: the strap often reports its battery only when it reconnects, so the log alone can hold a single
     * reading hours after the charge.
     */
    fun drain(log: String?, now: Long, charge: LastCharge? = null): BatteryDrain? {
        val logged = parse(log).filter { it.first in (now - WINDOW_S)..now }
        val start = charge?.percent?.let { p -> charge.atSeconds to p }
            ?.takeIf { (at, _) -> at in (now - WINDOW_S)..now && logged.none { it.first <= at } }
        val r = listOfNotNull(start) + logged
        if (r.size < 2) return null
        val span = r.last().first - r.first().first
        if (span < MIN_SPAN_S) return null
        val lost = (r.first().second - r.last().second).coerceAtLeast(0)
        return BatteryDrain(Math.round(lost * WINDOW_S.toDouble() / span).toInt(), (span / 3600).toInt())
    }
}
