// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui.home

import gg.neighbor.musedive.AppStatus.Link
import gg.neighbor.musedive.R
import gg.neighbor.musedive.avatar.DroidLook
import gg.neighbor.musedive.avatar.DroidMode
import gg.neighbor.musedive.core.cue.TalkPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeModelTest {
    private val ready = HomeInputs(
        essentials = true, stepsLeft = 0, link = Link.Ready, talk = TalkPhase.IDLE,
        paused = false, running = true, working = false,
    )

    @Test
    fun readyRestsAndOffersTalk() {
        val home = HomeModel.of(ready)
        assertEquals(DroidLook(DroidMode.IDLE), home.look)
        assertEquals(Primary.TALK, home.primary)
        assertEquals(R.string.home_phase_ready, home.phase)
        assertFalse(home.problem)
        assertNull(home.stepsLeft)
    }

    @Test
    fun unfinishedEssentialsLeadToSetupAndMuseSleeps() {
        val home = HomeModel.of(ready.copy(essentials = false, stepsLeft = 4, link = Link.NotPaired, running = false))
        assertEquals(Primary.SETUP, home.primary)
        assertEquals(DroidMode.OFF, home.look.mode)
        assertEquals(R.string.home_phase_setup, home.phase)
        assertNull("the main key already says so", home.stepsLeft)
    }

    @Test
    fun optionalStepsLeftShowAsAHint() {
        assertEquals(2, HomeModel.of(ready.copy(stepsLeft = 2)).stepsLeft)
    }

    @Test
    fun linkNotRunningOffersStart() {
        val home = HomeModel.of(ready.copy(running = false, link = Link.Off))
        assertEquals(Primary.START, home.primary)
        assertEquals(DroidMode.OFF, home.look.mode)
        assertEquals(R.string.home_phase_off, home.phase)
    }

    @Test
    fun connectingBootsAndRetryingSaysWhy() {
        assertEquals(DroidMode.BOOT, HomeModel.of(ready.copy(link = Link.Connecting)).look.mode)
        val retrying = HomeModel.of(ready.copy(link = Link.Retrying("timeout")))
        assertEquals(DroidMode.BOOT, retrying.look.mode)
        assertEquals("timeout", retrying.raw)
        assertEquals(Primary.TALK, retrying.primary)
    }

    @Test
    fun pairAgainIsAProblemWithItsOwnKey() {
        val home = HomeModel.of(ready.copy(link = Link.PairAgain))
        assertEquals(Primary.PAIR, home.primary)
        assertEquals(DroidMode.ERROR, home.look.mode)
        assertTrue(home.problem)
    }

    @Test
    fun openAiWithoutAProviderOffersProviderSetup() {
        val home = HomeModel.of(ready.copy(link = Link.NotPaired, openAi = true))
        assertEquals(Primary.PAIR_AI, home.primary)
        assertEquals(R.string.provider_not_configured, home.phase)
        assertTrue(home.problem)
    }

    @Test
    fun pausedSleepsAndOffersResume() {
        val home = HomeModel.of(ready.copy(paused = true))
        assertEquals(Primary.RESUME, home.primary)
        assertEquals(DroidMode.OFF, home.look.mode)
        assertEquals(R.string.home_phase_paused, home.phase)
    }

    @Test
    fun workingGlowsWarmAndOffersStop() {
        val home = HomeModel.of(ready.copy(working = true))
        assertEquals(DroidLook(DroidMode.THINKING, working = true), home.look)
        assertEquals(Primary.STOP, home.primary)
        assertEquals(R.string.home_phase_working, home.phase)
    }

    @Test
    fun aTurnFollowsTheTalkPhase() {
        fun at(phase: TalkPhase) = HomeModel.of(ready.copy(talk = phase))
        assertEquals(DroidMode.BOOT, at(TalkPhase.PREPARING).look.mode)
        assertEquals(DroidMode.LISTENING, at(TalkPhase.LISTENING).look.mode)
        assertEquals(DroidMode.THINKING, at(TalkPhase.SENDING).look.mode)
        assertEquals(DroidMode.THINKING, at(TalkPhase.THINKING).look.mode)
        assertEquals(DroidMode.SPEAKING, at(TalkPhase.ANSWERING).look.mode)
        assertEquals(Primary.SEND, at(TalkPhase.LISTENING).primary)
        assertEquals(Primary.SEND, at(TalkPhase.PREPARING).primary)
        assertEquals(Primary.TALK, at(TalkPhase.ANSWERING).primary)
        assertTrue(at(TalkPhase.THINKING).talking)
        assertFalse(at(TalkPhase.IDLE).talking)
    }

    @Test
    fun stopWinsWhileMuseWorksDuringATurn() {
        val home = HomeModel.of(ready.copy(working = true, talk = TalkPhase.ANSWERING))
        assertEquals(Primary.STOP, home.primary)
        assertEquals(DroidMode.SPEAKING, home.look.mode)
    }

    @Test
    fun pauseWinsOverWork() {
        assertEquals(Primary.RESUME, HomeModel.of(ready.copy(paused = true, working = true)).primary)
    }

    @Test fun setupBeforeResumeWhenConsentMissing() {
        assertEquals(Primary.SETUP, HomeModel.of(ready.copy(essentials = false, paused = true)).primary)
    }

    @Test fun noMicRoutesToSetupButDoesNotHideStop() {
        val silent = ready.copy(microphone = false)
        assertEquals(Primary.SETUP, HomeModel.of(silent).primary)
        assertEquals(Primary.STOP, HomeModel.of(silent.copy(working = true)).primary)
    }
}
