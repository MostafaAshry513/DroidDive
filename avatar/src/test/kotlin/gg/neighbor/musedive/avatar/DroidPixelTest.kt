// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.avatar

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DroidPixelTest {
    @Test fun overlayHasClearBackgroundAndOpaqueCharacter() {
        org.junit.Assume.assumeTrue(DroidPixel.available)
        for (mode in listOf(DroidMode.IDLE, DroidMode.LISTENING, DroidMode.THINKING, DroidMode.SPEAKING)) {
            val pose = DroidPose.still(DroidLook(mode))
            val pixels = IntArray(4096)
            assertTrue(DroidPixel.render(DroidPixel.Renderer.OVERLAY, pose, pixels))
            assertEquals(0, pixels.first())
            assertTrue(pixels.count { it == 0 } > 500)
            assertTrue(pixels.count { it ushr 24 == 255 } > 200)
            assertTrue(DroidPixel.render(DroidPixel.Renderer.LIVE, pose, pixels))
            assertTrue(pixels.all { it ushr 24 == 255 })
        }
    }

    @Test fun availabilityMatchesBuild() {
        val built = File(checkNotNull(System.getProperty(DroidPixel.HOST_LIBRARY_PROPERTY))).isFile
        assertEquals(built, DroidPixel.available)
        if (!built) {
            assertNull(DroidPixel.accent(DroidMode.IDLE, false))
            assertNull(DroidStills.frame(DroidLook(DroidMode.IDLE), false))
        }
    }

    @Test fun sdkPaletteMatchesModeOrder() {
        org.junit.Assume.assumeTrue(DroidPixel.available)
        val expected = listOf(0xa9c0ff, 0xa77dff, 0x5cb8ff, 0xe07bff, 0x6ff0bf, 0xff5c5c, 0x7c72d0)
        assertEquals(expected, DroidMode.entries.map { DroidPixel.accent(it, false) })
        assertEquals(0xffb54d, DroidPixel.accent(DroidMode.THINKING, true))
        assertEquals(0xa77dff, DroidPixel.accent(DroidMode.IDLE, true))
    }

    @Test fun portraitsContainOpaqueArtAndLiveMouthMoves() {
        org.junit.Assume.assumeTrue(DroidPixel.available)
        for (mode in DroidMode.entries) {
            val pixels = checkNotNull(DroidStills.frame(DroidLook(mode), false))
            assertTrue(pixels.all { it ushr 24 == 255 })
            assertTrue(mode.name, pixels.toSet().size > 2)
        }
        val pose = DroidPose.still(DroidLook(DroidMode.SPEAKING))
        fun live(level: Float) = IntArray(4096).also {
            assertTrue(DroidPixel.render(DroidPixel.Renderer.LIVE, pose.copy(level = level), it))
        }
        assertFalse(live(0f).contentEquals(live(1f)))
    }
}
