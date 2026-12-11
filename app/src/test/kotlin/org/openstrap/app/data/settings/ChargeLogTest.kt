package org.openstrap.app.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeLogTest {
    @Test fun `a reading while charging is a charge`() = assertTrue(ChargeLog.charged(50, 52, charging = true))

    @Test fun `a first reading that isn't charging is not`() = assertFalse(ChargeLog.charged(null, 90, charging = false))

    @Test fun `a jump up between readings is a charge`() = assertTrue(ChargeLog.charged(35, 100, charging = false))

    @Test fun `a small rise or a fall is not`() {
        assertFalse(ChargeLog.charged(50, 53, charging = false))
        assertFalse(ChargeLog.charged(50, 49, charging = false))
    }

    @Test fun `drain is points lost a day since the charge`() {
        var log = BatteryLog.append(null, 0, 100, charging = false, charged = true)
        log = BatteryLog.append(log, 6 * 3600L, 97, charging = false, charged = false)
        log = BatteryLog.append(log, 12 * 3600L, 94, charging = false, charged = false)
        assertEquals(BatteryDrain(12, 12), BatteryLog.drain(log, 12 * 3600L))
    }

    @Test fun `a charge starts the log again`() {
        var log = BatteryLog.append(null, 0, 60, charging = false, charged = false)
        log = BatteryLog.append(log, 10 * 3600L, 50, charging = false, charged = false)
        log = BatteryLog.append(log, 11 * 3600L, 100, charging = false, charged = true)
        assertEquals(listOf(11 * 3600L to 100), BatteryLog.parse(log))
        assertNull(BatteryLog.drain(log, 11 * 3600L))
    }

    @Test fun `too few hours give no figure`() {
        val log = BatteryLog.append(BatteryLog.append(null, 0, 90, false, false), 3600L, 89, false, false)
        assertNull(BatteryLog.drain(log, 3600L))
    }

    @Test fun `the last charge starts the drain when the log holds one reading`() {
        val log = BatteryLog.append(null, 6 * 3600L, 94, charging = false, charged = false)
        assertEquals(BatteryDrain(24, 6), BatteryLog.drain(log, 6 * 3600L, LastCharge(0, 100)))
    }
}
