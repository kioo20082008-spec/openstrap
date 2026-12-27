package org.openstrap.app.data.selfcheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Removing an incident keeps what the user said about it, and "applied" means something changed. */
class SelfReviewFixesTest {
    private val today = LocalDate.of(2026, 11, 18)

    private fun decision(check: String, day: LocalDate = today, severity: Severity = Severity.Medium, vararg changes: Pair<Knob, Float>) =
        Decision(Finding(check, Domain.Energy, severity, day, listOf(1f), Plan.Inform), changes.toMap())

    private fun settle(s: SelfLearning.State, d: Decision) = SelfLearning.settle(s, listOf(d), 1_800_000_000L, d.finding.day)

    @Test fun `an undone incident that is removed is not applied again`() {
        val found = decision("a.a", changes = arrayOf(Knob.Cap to 60f))
        var s = settle(SelfLearning.State.Empty, found)
        val id = s.incidents.single().id
        s = SelfLearning.dismiss(SelfLearning.undo(s, id), id, today)
        s = settle(SelfLearning.decode(SelfLearning.encode(s)), found)
        assertTrue(s.incidents.isEmpty())
        assertTrue(SelfLearning.learned(s, today).isDefault)
        // A later episode is a new one.
        val later = today.plusDays(10)
        assertEquals(1, settle(s, decision("a.a", later, changes = arrayOf(Knob.Cap to 60f))).incidents.size)
    }

    @Test fun `an older day's change does not mark a newer incident applied`() {
        var s = settle(SelfLearning.State.Empty, decision("a.a"))
        s = settle(s, decision("a.a", today.minusDays(1), changes = arrayOf(Knob.Cap to 60f)))
        assertEquals(SelfLearning.Status.Informed, s.incidents.single().status)
    }

    @Test fun `the AI can put a knob back to its published value`() {
        var s = settle(SelfLearning.State.Empty, decision("ai.rest", today.minusDays(1), changes = arrayOf(Knob.Rest to 0.75f)))
        s = settle(s, decision("ai.rest", changes = arrayOf(Knob.Rest to 1f)))
        assertEquals(1f, SelfLearning.learned(s, today).rest, 0f)
    }
}
