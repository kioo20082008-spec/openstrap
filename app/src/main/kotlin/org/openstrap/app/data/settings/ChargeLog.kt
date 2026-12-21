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
    /** The most the first reading off the charger may be under the last one on it and still date the unplug. */
    private const val UNPLUG_SLACK = 2

    /**
     * Whether the reading [percent] is a charge: [charging] now, [JUMP] or more above the [previous] reading, or the
     * first one off the charger ([wasCharging]) still about as full, so the charge is dated at the unplug rather than
     * when the level last moved on the charger. One much lower was unplugged long before it was seen.
     */
    fun charged(previous: Int?, percent: Int, charging: Boolean, wasCharging: Boolean = false): Boolean =
        charging || (previous != null && (percent - previous >= JUMP || (wasCharging && previous - percent <= UNPLUG_SLACK)))
}

/**
 * How fast the strap's battery goes down: [perDay] points a day, worked out over [hours] of readings. [early] while
 * that is too little to be sure of. At this rate the battery is empty at [emptyAt] (epoch seconds).
 */
data class BatteryDrain(val perDay: Int, val hours: Int, val early: Boolean, val emptyAt: Long)

/**
 * The battery readings since the last charge, kept as "epoch:percent" pairs (newest last) so the app can say how much
 * the strap loses a day. A charge starts the log again. The strap reports whole points and the app keeps a reading
 * when the level changes, so a few hours and a point or two say nothing: see [drain].
 */
object BatteryLog {
    /** Only the last week of readings counts, so the figure follows a changed habit. */
    const val WINDOW_S = 7 * 24 * 3600L
    /** No figure from less time than this, or a smaller drop than [MIN_DROP]. */
    const val MIN_SPAN_S = 12 * 3600L
    const val MIN_DROP = 4
    /** The figure stays [BatteryDrain.early] until it covers both of these. */
    const val SURE_SPAN_S = 36 * 3600L
    const val SURE_DROP = 10
    /** Just off the charger the level falls faster than the strap really uses it; that stretch doesn't count. */
    const val SETTLE_S = 2 * 3600L
    /** The strap is sold as lasting up to 10 days, so no estimate is slower than a tenth a day. */
    const val MAX_LIFE_DAYS = 10
    /** A rise this big between readings is a top up too small for [ChargeLog.JUMP]; the count starts after it. */
    private const val RISE = 3
    private const val DAY_S = 24 * 3600L
    /** Two weeks: the whole stretch since a charge, for the chart; a charge starts the log again anyway. */
    private const val KEEP_S = 14 * DAY_S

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
     * The readings since the last charge up to [now], for the chart and [drain]. [charge] (when the app saw the last
     * charge end, and the battery then) starts them when the log has nothing as old: the strap often reports its
     * battery only when it reconnects, so the log alone can hold a single reading hours after the charge.
     */
    fun points(log: String?, now: Long, charge: LastCharge? = null): List<Pair<Long, Int>> {
        val logged = parse(log).filter { it.first in (now - KEEP_S)..now }
        val start = charge?.percent?.let { p -> charge.atSeconds to p }
            ?.takeIf { (at, _) -> at in (now - KEEP_S)..now && logged.none { it.first <= at } }
        return listOfNotNull(start) + logged
    }

    /**
     * Points lost a day up to [now], or null until the readings cover [MIN_SPAN_S] and [MIN_DROP]. It counts from the
     * level the battery settled at after [charge] ([SETTLE_S]), over the last [WINDOW_S], and from any later top up.
     * Time the strap was out of reach counts too: the level lost meanwhile shows in the next reading.
     */
    fun drain(log: String?, now: Long, charge: LastCharge? = null): BatteryDrain? {
        val r = points(log, now, charge)
        if (r.size < 2) return null
        // The last reading at or before a moment is the level held then.
        fun heldAt(t: Long) = r.indexOfLast { it.first <= t }.coerceAtLeast(0)
        var from = heldAt(now - WINDOW_S)
        if (charge != null) from = maxOf(from, heldAt(charge.atSeconds + SETTLE_S))
        for (i in from + 1 until r.size) if (r[i].second - r[i - 1].second >= RISE) from = i
        val (startAt, startPercent) = r[from]
        val (endAt, endPercent) = r.last()
        val span = endAt - startAt
        val lost = startPercent - endPercent
        if (span < MIN_SPAN_S || lost < MIN_DROP) return null
        val rate = maxOf(lost * DAY_S.toDouble() / span, 100.0 / MAX_LIFE_DAYS)
        return BatteryDrain(
            perDay = Math.round(rate).toInt(),
            hours = (span / 3600).toInt(),
            early = span < SURE_SPAN_S || lost < SURE_DROP,
            emptyAt = endAt + (endPercent * DAY_S / rate).toLong(),
        )
    }
}
