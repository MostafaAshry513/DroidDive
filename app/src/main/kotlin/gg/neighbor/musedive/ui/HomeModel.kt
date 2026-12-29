package gg.neighbor.musedive.ui.home

import gg.neighbor.musedive.AppStatus.Link
import gg.neighbor.musedive.R
import gg.neighbor.musedive.avatar.DroidLook
import gg.neighbor.musedive.avatar.DroidMode
import gg.neighbor.musedive.core.cue.TalkPhase
import gg.neighbor.musedive.cue.Notifications

data class HomeInputs(
    val essentials: Boolean, val stepsLeft: Int, val link: Link, val talk: TalkPhase,
    val paused: Boolean, val running: Boolean, val working: Boolean, val microphone: Boolean = true,
    val openAi: Boolean = false,
)

enum class Primary(val label: Int) {
    TALK(R.string.home_talk), SEND(R.string.home_send), START(R.string.home_start),
    STOP(R.string.action_stop), RESUME(R.string.action_resume), SETUP(R.string.home_setup), PAIR(R.string.pair_title),
    PAIR_AI(R.string.provider_title),
}

data class HomeModel(
    val look: DroidLook, val phase: Int, val primary: Primary, val stepsLeft: Int? = null,
    val raw: String? = null, val talking: Boolean = false, val problem: Boolean = false,
) {
    companion object {
        fun of(input: HomeInputs): HomeModel = with(input) {
            val off = DroidLook(DroidMode.OFF)
            if (paused && essentials) return HomeModel(off, R.string.home_phase_paused, Primary.RESUME)
            if (running && working && talk == TalkPhase.IDLE) {
                return HomeModel(
                    DroidLook(DroidMode.THINKING, working = true),
                    if (openAi) R.string.home_phase_working_ai else R.string.home_phase_working,
                    Primary.STOP,
                )
            }
            if (running && talk != TalkPhase.IDLE) {
                val mode = when (talk) {
                    TalkPhase.PREPARING -> DroidMode.BOOT
                    TalkPhase.LISTENING -> DroidMode.LISTENING
                    TalkPhase.ANSWERING -> DroidMode.SPEAKING
                    else -> DroidMode.THINKING
                }
                val key = when {
                    working -> Primary.STOP
                    talk == TalkPhase.LISTENING || talk == TalkPhase.PREPARING -> Primary.SEND
                    else -> Primary.TALK
                }
                return HomeModel(DroidLook(mode, working && mode == DroidMode.THINKING),
                    Notifications.talkText(talk, openAi), key, talking = true)
            }
            if (!essentials) return HomeModel(off, R.string.home_phase_setup, Primary.SETUP)
            if (link == Link.PairAgain || link == Link.NotPaired) {
                return HomeModel(
                    DroidLook(DroidMode.ERROR),
                    if (openAi) R.string.provider_not_configured else R.string.link_pair_again,
                    if (openAi) Primary.PAIR_AI else Primary.PAIR,
                    problem = true,
                )
            }
            if (!running) return HomeModel(off, R.string.home_phase_off, Primary.START)
            if (!microphone) return HomeModel(off, R.string.talk_no_mic, Primary.SETUP)
            val ready = link == Link.Ready
            HomeModel(
                DroidLook(if (ready) DroidMode.IDLE else DroidMode.BOOT),
                if (ready) R.string.home_phase_ready else Notifications.linkText(link, openAi),
                Primary.TALK, stepsLeft.takeIf { it > 0 }, (link as? Link.Retrying)?.reason,
            )
        }
    }
}
