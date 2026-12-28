package github.mkbaka.assiya.platform.bukkit.api.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CombatDeadlineTest {

    @Test
    fun laterHitReusesTheWakeAndOnlyWaitsTheRemainder() {
        val deadline = CombatDeadline(0, 200)
        assertTrue(deadline.renew(50, 200))
        assertEquals(50L, deadline.remaining(200))
        assertTrue(deadline.renew(240, 200))
        assertEquals(188L, deadline.remaining(252))
        assertEquals(0L, deadline.remaining(440))
    }

    @Test
    fun shorteningOnlyReschedulesBeforeThePendingWake() {
        val deadline = CombatDeadline(0, 200)
        assertTrue(deadline.renew(10, 300))
        assertTrue(deadline.renew(30, 190))
        assertEquals(20L, deadline.remaining(200))
        assertFalse(deadline.renew(205, 5))

        assertFalse(CombatDeadline(0, 200).renew(50, 20))
        assertEquals(0L, CombatDeadline(50, 20).remaining(70))
    }

    @Test
    fun noClockAndNonPositiveDelaysUseTheOriginalTaskDelay() {
        val original = CombatDeadline(null, 200)
        assertFalse(original.renew(null, 200))
        assertEquals(0L, original.remaining(null))
        val timed = CombatDeadline(0, 200)
        assertFalse(timed.renew(50, 0))
        assertFalse(timed.renew(50, -1))
        assertFalse(timed.renew(50, Long.MAX_VALUE))
        assertEquals(0L, CombatDeadline(50, -1).remaining(50))
    }

    @Test
    fun elapsedTicksSurviveSignedTickRollover() {
        val deadline = CombatDeadline(Int.MAX_VALUE - 9, 20)
        assertTrue(deadline.renew(Int.MIN_VALUE, 20))
        assertEquals(10L, deadline.remaining(Int.MIN_VALUE + 10))
        assertEquals(0L, deadline.remaining(Int.MIN_VALUE + 21))
    }

}
