// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.avatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DroidClockTest {
    @Test
    fun modesKeepTheRenderersNumbers() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), DroidMode.entries.map { it.ordinal })
        assertEquals(
            listOf("BOOT", "IDLE", "LISTENING", "THINKING", "SPEAKING", "ERROR", "OFF"),
            DroidMode.entries.map { it.name },
        )
    }

    @Test
    fun oneFrameEveryTwentyFifthOfASecond() {
        val clock = DroidClock()
        assertFalse(clock.hasFrame(10.0))
        val first = clock.pose(DroidLook(DroidMode.IDLE), 10.0)
        assertTrue(clock.hasFrame(10.039))
        assertSame(first, clock.pose(DroidLook(DroidMode.IDLE), 10.039))
        assertFalse(clock.hasFrame(10.041))
    }

    @Test
    fun modeTimeStartsAtEachChange() {
        val clock = DroidClock()
        assertEquals(0f, clock.pose(DroidLook(DroidMode.IDLE), 10.0).modeTime, 1e-4f)
        assertEquals(0.5f, clock.pose(DroidLook(DroidMode.IDLE), 10.5).modeTime, 1e-4f)
        assertEquals(0f, clock.pose(DroidLook(DroidMode.LISTENING), 11.0).modeTime, 1e-4f)
        assertEquals(0.2f, clock.pose(DroidLook(DroidMode.LISTENING), 11.2).modeTime, 1e-4f)
    }

    @Test
    fun offSkipsThePowerDownWave() {
        val clock = DroidClock()
        assertEquals(2f, clock.pose(DroidLook(DroidMode.OFF), 4.0).modeTime, 1e-4f)
        assertEquals(5f, DroidPose.still(DroidLook(DroidMode.OFF)).modeTime, 1e-4f)
        assertEquals(3f, DroidPose.still(DroidLook(DroidMode.IDLE)).modeTime, 1e-4f)
    }

    @Test
    fun cheerHopsAndFadesWithinASecond() {
        val clock = DroidClock()
        clock.cheer(20.0)
        assertEquals(1f, clock.pose(DroidLook(DroidMode.IDLE), 20.0).happy, 1e-4f)
        assertEquals(0.5f, clock.pose(DroidLook(DroidMode.IDLE), 20.45).happy, 1e-3f)
        assertEquals(0f, clock.pose(DroidLook(DroidMode.IDLE), 21.0).happy, 1e-4f)
    }

    @Test
    fun levelOnlyWhileListeningOrSpeaking() {
        val clock = DroidClock()
        assertEquals(0.6f, clock.pose(DroidLook(DroidMode.LISTENING, level = 0.6f), 1.0).level, 1e-4f)
        assertEquals(0.4f, clock.pose(DroidLook(DroidMode.SPEAKING, level = 0.4f), 2.0).level, 1e-4f)
        assertEquals(0f, clock.pose(DroidLook(DroidMode.IDLE, level = 0.9f), 3.0).level, 1e-4f)
        assertEquals(1f, clock.pose(DroidLook(DroidMode.LISTENING, level = 3f), 4.0).level, 1e-4f)
    }

    @Test
    fun withoutAMeasuredLevelTheMouthFlapsAndTheRingsBreathe() {
        val clock = DroidClock()
        assertEquals(0.2f, clock.pose(DroidLook(DroidMode.SPEAKING), 0.0).level, 1e-4f)
        assertEquals(0.9f, clock.pose(DroidLook(DroidMode.SPEAKING), 1.0 / 9).level, 1e-3f)
        val breaths = (0..40).map { clock.pose(DroidLook(DroidMode.LISTENING), 10.0 + it * 0.04).level }
        assertTrue(breaths.min() >= 0.29f && breaths.max() <= 0.61f && breaths.max() - breaths.min() > 0.2f)
    }

    @Test
    fun workingOnlyWhileThinking() {
        assertTrue(DroidPose.still(DroidLook(DroidMode.THINKING, working = true)).working)
        assertFalse(DroidPose.still(DroidLook(DroidMode.IDLE, working = true)).working)
        assertFalse(DroidClock().pose(DroidLook(DroidMode.SPEAKING, working = true), 1.0).working)
    }

    @Test
    fun portraitsHoldAMidLevel() {
        assertEquals(0.7f, DroidPose.still(DroidLook(DroidMode.SPEAKING)).level, 1e-4f)
        assertEquals(0.5f, DroidPose.still(DroidLook(DroidMode.LISTENING)).level, 1e-4f)
        assertEquals(0.5f, DroidPose.still(DroidLook(DroidMode.IDLE)).level, 1e-4f)
    }
}
