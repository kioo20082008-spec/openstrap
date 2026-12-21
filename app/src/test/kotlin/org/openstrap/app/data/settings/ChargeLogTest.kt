package org.openstrap.app.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeLogTest {
    private val h = 3600L

    private fun log(vararg readings: Pair<Int, Int>) =
        readings.joinToString(",") { "${it.first * h}:${it.second}" }

    @Test fun `a reading while charging is a charge`() = assertTrue(ChargeLog.charged(50, 52, charging = true))

    @Test fun `a first reading that isn't charging is not`() = assertFalse(ChargeLog.charged(null, 90, charging = false))

    @Test fun `a jump up between readings is a charge`() = assertTrue(ChargeLog.charged(35, 100, charging = false))

    @Test fun `a small rise or a fall is not`() {
        assertFalse(ChargeLog.charged(50, 53, charging = false))
        assertFalse(ChargeLog.charged(50, 49, charging = false))
    }

    @Test fun `the unplug is a charge, unless seen much later`() {
        assertTrue(ChargeLog.charged(99, 100, charging = false, wasCharging = true))
        assertTrue(ChargeLog.charged(100, 100, charging = false, wasCharging = true))
        assertFalse(ChargeLog.charged(100, 80, charging = false, wasCharging = true))
    }

    @Test fun `a charge starts the log again`() {
        var log = BatteryLog.append(null, 0, 60, charging = false, charged = false)
        log = BatteryLog.append(log, 10 * h, 50, charging = false, charged = false)
        log = BatteryLog.append(log, 11 * h, 100, charging = false, charged = true)
        assertEquals(listOf(11 * h to 100), BatteryLog.parse(log))
        assertNull(BatteryLog.drain(log, 11 * h))
    }

    @Test fun `a few hours and points give no figure`() {
        // What the strap page once called 20% a day.
        assertNull(BatteryLog.drain(log(0 to 94, 5 to 90), 5 * h))
        // Long enough, but too small a drop.
        assertNull(BatteryLog.drain(log(0 to 94, 20 to 91), 20 * h))
    }

    @Test fun `a first figure is marked early`() {
        val d = BatteryLog.drain(log(0 to 90, 12 to 84), 12 * h)!!
        assertEquals(12, d.perDay)
        assertTrue(d.early)
        assertEquals(12 * h + 7 * 24 * h, d.emptyAt)
    }

    @Test fun `two days of readings make it sure`() {
        val d = BatteryLog.drain(log(0 to 90, 24 to 78, 48 to 66), 48 * h)!!
        assertEquals(12, d.perDay)
        assertFalse(d.early)
    }

    @Test fun `the settling drop after a charge doesn't count`() {
        val charge = LastCharge(0, 100)
        val d = BatteryLog.drain(log(0 to 100, 1 to 95, 25 to 83, 49 to 71), 49 * h, charge)!!
        // From 95 at hour 1 to 71 at hour 49.
        assertEquals(12, d.perDay)
        assertEquals(48, d.hours)
    }

    @Test fun `the charge starts the readings when the log holds one`() {
        val d = BatteryLog.drain(log(24 to 88), 24 * h, LastCharge(0, 100))!!
        assertEquals(12, d.perDay)
        assertEquals(24, d.hours)
    }

    @Test fun `a gap out of reach still counts`() {
        assertEquals(10, BatteryLog.drain(log(0 to 90, 72 to 60), 72 * h)!!.perDay)
    }

    @Test fun `no estimate is longer than the strap's ten days`() {
        val d = BatteryLog.drain(log(0 to 100, 96 to 80), 96 * h)!!
        assertEquals(10, d.perDay)
        assertEquals(96 * h + 8 * 24 * h, d.emptyAt)
    }

    @Test fun `a small top up starts the count again`() {
        assertNull(BatteryLog.drain(log(0 to 80, 48 to 56, 49 to 61), 49 * h))
        assertEquals(12, BatteryLog.drain(log(0 to 80, 48 to 56, 49 to 61, 73 to 49), 73 * h)!!.perDay)
    }

    @Test fun `only the last week counts`() {
        val d = BatteryLog.drain(log(0 to 100, 48 to 60, 72 to 55, 216 to 25), 240 * h)!!
        // From 55, the level held a week before now.
        assertEquals(10, d.perDay)
        assertEquals(144, d.hours)
    }
}
