package org.openstrap.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiStreakTodayTest {
    @Test fun `today without a load yet does not end a high load run`() {
        val days = (0 until 10).map { i ->
            val back = 9L - i
            AiDay(AI_TODAY.minusDays(back), load = if (back == 0L) null else if (back <= 3L) 200f else 50f)
        }
        val streak = AiInsights.of(aiInput(days = 0, nights = 0, workouts = 0).copy(days = days)).highLoad!!
        assertEquals(3, streak.now)
    }
}
