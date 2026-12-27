package org.openstrap.app.data.ailearn

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.openstrap.app.data.selfcheck.Plausibility
import org.openstrap.app.data.selfcheck.SelfLearning

class AiReviewFixesTest {
    private val today = LEARN_TODAY

    private fun ask(self: SelfLearning.State) = AiLearning.finish(
        LearnAnswer(proposals = listOf(RawProposal("rest", 0.5, "طاقته منخفضة عند الاستيقاظ خمسة أيام", 80))),
        null, today.minusDays(30), today, 1_800_000_000L, AiLearnState.Empty, self, Plausibility { emptyMap() }, true, true, 0, 0,
    ).selfCheck

    @Test fun `asking again the same day does not move a knob a second step`() {
        val once = ask(SelfLearning.State.Empty)
        val twice = ask(once)
        assertEquals(0.75f, SelfLearning.learned(once, today).rest, 0f)
        assertEquals(0.75f, SelfLearning.learned(twice, today).rest, 0f)
    }

    @Test fun `a section whose statements cannot be read is not cleared`() {
        val unreadable = JSONObject().put("sleep", JSONArray().put(JSONObject().put("sentence", "ينام سبع ساعات تقريباً")))
        assertFalse(ProfileSection.Sleep in BodyProfile.fromJson(unreadable)!!.sections)
        val empty = JSONObject().put("sleep", JSONArray())
        assertEquals(emptyList<Statement>(), BodyProfile.fromJson(empty)!!.sections[ProfileSection.Sleep])
    }
}
