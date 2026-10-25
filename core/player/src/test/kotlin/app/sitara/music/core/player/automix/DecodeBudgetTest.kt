package app.sitara.music.core.player.automix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A decode used to count loop turns (about an hour against a codec that stopped answering) and never heard a cancel. */
class DecodeBudgetTest {
    private var clock = 0L

    @Test
    fun `a decode goes on until its time is up`() {
        val budget = DecodeBudget({ true }, { clock })
        clock = DECODE_BUDGET_MS - 1
        assertTrue(budget.allows())
        clock = DECODE_BUDGET_MS
        assertFalse(budget.allows())
        assertFalse(budget.cancelled)
    }

    @Test
    fun `a cancelled analysis stops its decode at once`() {
        var active = true
        val budget = DecodeBudget({ active }, { clock })
        assertTrue(budget.allows())
        active = false
        assertFalse(budget.allows())
        assertTrue(budget.cancelled)
    }

    // A song of unknown length used to have its start decoded and kept as its end.
    @Test
    fun `the end of a song of unknown length is not read, its start is`() {
        assertNull(regionOf(SongSide.OUTRO, 0))
        assertEquals(0L to 30_000_000L, regionOf(SongSide.INTRO, 0))
        assertEquals(70_000_000L to 100_000_000L, regionOf(SongSide.OUTRO, 100_000_000))
        assertEquals(0L to 30_000_000L, regionOf(SongSide.OUTRO, 20_000_000))
    }
}
