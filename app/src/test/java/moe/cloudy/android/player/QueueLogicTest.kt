package moe.cloudy.android.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueLogicTest {
    @Test
    fun manualNextLeavesTheCurrentSongInRepeatOne() {
        val step = nextQueueStep(repeatMode = 2, shuffle = false, size = 3, index = 1, selfEnded = false)
        assertEquals(QueueStep.Play(2), step)
    }

    @Test
    fun onlyANaturalEndReplaysRepeatOne() {
        val step = nextQueueStep(repeatMode = 2, shuffle = false, size = 3, index = 1, selfEnded = true)
        assertEquals(QueueStep.ReplayCurrent, step)
    }

    @Test
    fun manualNextWrapsAtTheEndInOrderMode() {
        val step = nextQueueStep(repeatMode = 0, shuffle = false, size = 3, index = 2, selfEnded = false)
        assertEquals(QueueStep.Play(0), step)
    }

    @Test
    fun anEndedQueueStopsInOrderAndLoopsInLoopMode() {
        assertEquals(
            QueueStep.Stop,
            nextQueueStep(repeatMode = 0, shuffle = false, size = 2, index = 1, selfEnded = true),
        )
        assertEquals(
            QueueStep.Play(0),
            nextQueueStep(repeatMode = 1, shuffle = false, size = 2, index = 1, selfEnded = true),
        )
    }

    @Test
    fun shuffleNeverPicksTheCurrentIndex() {
        val atStart = nextQueueStep(repeatMode = 1, shuffle = true, size = 4, index = 0, selfEnded = true) { 0 }
        val inMiddle = nextQueueStep(repeatMode = 1, shuffle = true, size = 4, index = 2, selfEnded = true) { 2 }
        assertEquals(QueueStep.Play(1), atStart)
        assertEquals(QueueStep.Play(3), inMiddle)
    }

    @Test
    fun oneSongReplaysOrStopsByModeOnlyWhenNaturalEnd() {
        assertEquals(QueueStep.Play(0), nextQueueStep(0, false, 1, 0, false))
        assertEquals(QueueStep.Stop, nextQueueStep(0, false, 1, 0, true))
        assertEquals(QueueStep.ReplayCurrent, nextQueueStep(2, false, 1, 0, true))
    }

    @Test
    fun previousAlwaysGoesBack() {
        assertEquals(0, previousQueueIndex(shuffle = false, size = 3, index = 1))
        assertEquals(2, previousQueueIndex(shuffle = false, size = 3, index = 0))
        assertNull(previousQueueIndex(shuffle = false, size = 0, index = 0))
    }

    @Test
    fun theFourModesCycleAndNormalizeTheOldFlags() {
        assertEquals(PlayMode.ORDER, modeOf(0, false))
        assertEquals(PlayMode.LOOP, modeOf(1, false))
        assertEquals(PlayMode.ONE, modeOf(2, true))
        assertEquals(PlayMode.SHUFFLE, modeOf(0, true))
        assertEquals(PlayMode.LOOP, nextMode(PlayMode.ORDER))
        assertEquals(PlayMode.ONE, nextMode(PlayMode.LOOP))
        assertEquals(PlayMode.SHUFFLE, nextMode(PlayMode.ONE))
        assertEquals(PlayMode.ORDER, nextMode(PlayMode.SHUFFLE))
        assertEquals(2 to false, normalizeMode(2, true))
        assertEquals(1 to true, normalizeMode(0, true))
    }
}
