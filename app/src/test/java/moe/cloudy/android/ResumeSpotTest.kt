package moe.cloudy.android

import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.store.Spot
import moe.cloudy.android.data.store.resumeSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a playlist was left, as its page offers to go on (#145). */
class ResumeSpotTest {

    private val tracks = listOf(Track(id = 1), Track(id = 2), Track(id = 3))

    @Test
    fun offersTheSpotWhereTheSongIsStillInTheList() {
        val spots = mapOf(9L to Spot(song = 3, index = 2, positionMs = 42_000, at = 1))
        val spot = resumeSpot(spots, 9L, tracks)
        assertEquals(2, spot?.index)
        assertEquals(42_000L, spot?.positionMs)
    }

    @Test
    fun noSpotForASongTheListLostOrAtTheFirstSongsStart() {
        assertNull(resumeSpot(mapOf(9L to Spot(song = 7, index = 0, positionMs = 9_000, at = 1)), 9L, tracks))
        assertNull(resumeSpot(mapOf(9L to Spot(song = 1, index = 0, positionMs = 300, at = 1)), 9L, tracks))
        assertNull(resumeSpot(emptyMap(), 9L, tracks))
    }

    // The index is looked up in the list as it is now: songs added above the
    // spot since then move it.
    @Test
    fun theIndexFollowsTheListAsItIsNow() {
        val spots = mapOf(9L to Spot(song = 2, index = 0, positionMs = 5_000, at = 1))
        val withNewFirst = listOf(Track(id = 100), Track(id = 2), Track(id = 3))
        assertEquals(1, resumeSpot(spots, 9L, withNewFirst)?.index)
    }
}
