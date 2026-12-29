// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.link

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import gg.neighbor.musedive.AppStatus
import gg.neighbor.musedive.ProviderMode
import gg.neighbor.musedive.BuildConfig
import gg.neighbor.musedive.a11y.AccessibilityPhone
import gg.neighbor.musedive.a11y.AndroidClock
import gg.neighbor.musedive.core.command.OwnerPolicy
import gg.neighbor.musedive.core.command.PhoneDispatcher
import gg.neighbor.musedive.core.link.DefaultNetwork
import gg.neighbor.musedive.core.link.GadgetConnection
import gg.neighbor.musedive.core.link.GadgetTools
import gg.neighbor.musedive.core.link.LinkState
import gg.neighbor.musedive.core.cue.TalkPhase
import gg.neighbor.musedive.cue.Notifications
import gg.neighbor.musedive.cue.WorkNotifier
import gg.neighbor.musedive.droidDive
import gg.neighbor.musedive.talk.MuseTalkBackend
import gg.neighbor.musedive.talk.OpenAiRuntime
import gg.neighbor.musedive.talk.OpenAiTalkBackend
import gg.neighbor.musedive.talk.TalkBackend
import gg.neighbor.musedive.talk.TalkController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Holds the gadget link to the owner's Muse while the owner has pressed Start (DESIGN.md 12): the connection with
 * reconnection, the command dispatcher, the talk controller and the working/finished cues.
 */
class DroidLinkService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val app by lazy { droidDive }
    private lateinit var work: WorkNotifier
    private lateinit var dispatcher: PhoneDispatcher
    private lateinit var openAi: OpenAiRuntime
    lateinit var talk: TalkController
        private set
    private var textJob: Job? = null
    @Volatile private var connection: GadgetConnection? = null
    private var linkJob: Job? = null
    private var notificationJob: Job? = null
    private val defaultNetwork = DefaultNetwork()
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (defaultNetwork.available(network.networkHandle)) connection?.networkChanged()
            else connection?.reconnectNow()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        work = WorkNotifier(this)
        dispatcher = PhoneDispatcher(
            phone = AccessibilityPhone(this),
            clock = AndroidClock,
            owner = ::ownerPolicy,
            museConnected = { if (app.prefs.useOpenAi) true else connection?.session?.isRegistered == true },
            upload = ::upload,
            listener = work,
            trace = app.status.trace,
        )
        openAi = OpenAiRuntime(this, dispatcher)
        val museTalk = MuseTalkBackend(this, { connection?.session }, { connection?.record?.nodeId })
        val openTalk = OpenAiTalkBackend(app.prefs, openAi)
        val backend = object : TalkBackend {
            override fun ready(): Boolean = if (app.prefs.useOpenAi) openTalk.ready() else museTalk.ready()
            override suspend fun run(
                pcm: ShortArray,
                onHeard: (String) -> Unit,
                onReply: (String) -> Unit,
                onDelta: (String) -> Unit,
            ): Boolean = if (app.prefs.useOpenAi) {
                openTalk.run(pcm, onHeard, onReply, onDelta)
            } else {
                museTalk.run(pcm, onHeard, onReply, onDelta)
            }
        }
        talk = TalkController(this, scope, backend, work::replied)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
        // However the owner pauses (the Home switch, the notification, withdrawing consent), what runs stops at once.
        scope.launch {
            combine(app.prefs.policy, app.prefs.agreed) { policy, agreed -> policy.paused || !agreed }
                .distinctUntilChanged()
                .collect { paused ->
                    if (paused) {
                        textJob?.cancel()
                        talk.cancelTurn()
                        dispatcher.stopAll()
                    }
                }
        }
        scope.launch {
            while (isActive) {
                work.tick()
                delay(TICK_MS)
            }
        }
        instance = this
        running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> app.prefs.setPaused(true).also { dispatcher.stopAll() }
            ACTION_RESUME -> app.prefs.setPaused(false)
            ACTION_STOP_WORK -> {
                textJob?.cancel()
                talk.cancelTurn()
                dispatcher.stopAll()
                work.stopped()
            }
            ACTION_QUIT -> {
                app.prefs.shouldRun = false
                stopSelf()
            }
            else -> {
                if (!promote(intent?.getBooleanExtra(EXTRA_MIC, false) == true)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                app.prefs.shouldRun = true
                followStatusInNotification()
                ensureLink()
                if (intent?.action == ACTION_TALK) talk.press()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        instance = null
        running.value = false
        micReady.value = false
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) }
        textJob?.cancel()
        talk.shutdown()
        dispatcher.stopAll()
        scope.cancel()
        app.status.link.value = AppStatus.Link.Off
        getSystemService(NotificationManager::class.java).cancel(Notifications.ID_WORK)
        super.onDestroy()
    }

    /** Starts the link again with a newly imported pairing or provider. */
    fun restartLink() {
        val old = linkJob
        linkJob = scope.launch {
            old?.cancelAndJoin()
            textJob?.cancelAndJoin()
            openAi.reset()
            if (app.prefs.useOpenAi) {
                connection = null
                app.status.link.value = if (app.prefs.openAiConfig() != null) AppStatus.Link.Ready else AppStatus.Link.NotPaired
            } else {
                linkLoop()
            }
        }
    }

    /** Runs one typed request through the OpenAI-compatible agent. False when that mode is not selected. */
    fun sendText(text: String): Boolean {
        if (!app.prefs.useOpenAi || text.isBlank()) return false
        val previous = textJob
        textJob = scope.launch {
            previous?.join()
            app.status.heard.value = text
            app.status.reply.value = ""
            app.status.talk.value = TalkPhase.THINKING
            try {
                val reply = openAi.runText(text) { partial -> app.status.reply.value = partial }
                app.status.reply.value = reply
                work.replied(reply)
                app.status.talk.value = TalkPhase.ANSWERING
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.status.reply.value = e.message ?: "Request failed"
            } finally {
                app.status.talk.value = TalkPhase.IDLE
            }
        }
        return true
    }

    // Started only after startForeground: its notification would otherwise overwrite a newer one posted from here.
    private fun followStatusInNotification() {
        if (notificationJob != null) return
        notificationJob = scope.launch {
            combine(app.status.link, app.prefs.policy, app.status.talk, app.prefs.provider) { link, policy, phase, provider ->
                LinkNotice(link, policy.paused, phase, provider.mode == ProviderMode.OPENAI)
            }.collect { notice ->
                getSystemService(NotificationManager::class.java)
                    .notify(Notifications.ID_LINK, Notifications.link(
                        this@DroidLinkService, notice.link, notice.paused, notice.phase, notice.openAi,
                    ))
            }
        }
    }

    private fun ensureLink() {
        if (app.prefs.useOpenAi) {
            linkJob?.cancel()
            linkJob = null
            connection = null
            app.status.link.value = if (app.prefs.openAiConfig() != null) AppStatus.Link.Ready else AppStatus.Link.NotPaired
            return
        }
        if (linkJob?.isActive == true) return
        linkJob = scope.launch { linkLoop() }
    }

    private suspend fun linkLoop() {
        while (!app.prefs.useOpenAi) {
            val record = app.pairing.load()
            if (record == null) {
                app.status.link.value = AppStatus.Link.NotPaired
                // Still "paired" after a failed load means the Keystore had a transient error: try again shortly.
                if (app.pairing.paired.value) delay(LOAD_RETRY_MS) else app.pairing.paired.first { it }
                continue
            }
            val current = GadgetConnection(
                record = record,
                http = OkHttpMuseHttp(),
                sockets = OkHttpSockets(),
                appVersion = BuildConfig.VERSION_NAME,
                onInvoke = dispatcher::handle,
                onState = ::onLinkState,
                onRecordChanged = app.pairing::save,
            )
            connection = current
            try {
                current.run()
            } finally {
                connection = null
                dispatcher.museGone()
            }
            // Muse forgot this gadget, or its tokens can no longer be refreshed: the owner has to pair again.
            app.pairing.clear()
            app.status.link.value = AppStatus.Link.PairAgain
            app.pairing.paired.first { it }
        }
    }

    private fun onLinkState(state: LinkState) {
        app.status.link.value = when (state) {
            LinkState.Connected -> AppStatus.Link.Ready
            is LinkState.Retrying -> AppStatus.Link.Retrying(state.reason)
            else -> AppStatus.Link.Connecting
        }
        if (state != LinkState.Connected) dispatcher.museGone()
    }

    /**
     * What Muse may do now. Without the owner's consent it may do nothing. A release build also treats DroidDive
     * itself as blocked, so Muse cannot change these settings; debug builds keep their test screen in this package.
     */
    private fun ownerPolicy(): OwnerPolicy {
        val policy = app.prefs.policy.value
        val own = if (BuildConfig.DEBUG) emptySet() else setOf(packageName)
        return policy.copy(paused = policy.paused || !app.prefs.agreed.value, blockedPackages = policy.blockedPackages + own)
    }

    private suspend fun upload(jpeg: ByteArray): String? {
        val session = connection?.session ?: return null
        val path = GadgetTools.SCREEN_UPLOAD_PATH
        return if (session.uploadFile(path, jpeg, path.substringAfterLast('/'), "image/jpeg")) path else null
    }

    /**
     * Foreground with the microphone only when started from something the owner can see (Android lets a service
     * use the microphone only then); otherwise without it, and the next talk press goes through TalkActivity.
     */
    private fun promote(withMic: Boolean): Boolean {
        val notification = Notifications.link(
            this, app.status.link.value, app.prefs.policy.value.paused, app.status.talk.value, app.prefs.useOpenAi,
        )
        val micAllowed = withMic && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(Notifications.ID_LINK, notification)
            } else {
                val special = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                try {
                    startForeground(Notifications.ID_LINK, notification,
                        if (micAllowed) special or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else special)
                } catch (e: SecurityException) {
                    startForeground(Notifications.ID_LINK, notification, special)
                    return true
                }
            }
            if (micAllowed) micReady.value = true
            true
        } catch (e: IllegalStateException) {
            // Android 12+ refuses a foreground start from the background (e.g. a sticky restart).
            false
        }
    }

    private data class LinkNotice(val link: AppStatus.Link, val paused: Boolean, val phase: TalkPhase, val openAi: Boolean)

    companion object {
        const val ACTION_START = "gg.neighbor.musedive.START"
        const val ACTION_TALK = "gg.neighbor.musedive.TALK"
        const val ACTION_PAUSE = "gg.neighbor.musedive.PAUSE"
        const val ACTION_RESUME = "gg.neighbor.musedive.RESUME"
        const val ACTION_STOP_WORK = "gg.neighbor.musedive.STOP_WORK"
        const val ACTION_QUIT = "gg.neighbor.musedive.QUIT"
        private const val EXTRA_MIC = "microphone"
        private const val TICK_MS = 500L
        private const val LOAD_RETRY_MS = 5_000L

        val running = MutableStateFlow(false)
        /** The service runs as a microphone foreground service, so a talk press can record straight away. */
        val micReady = MutableStateFlow(false)
        @Volatile var instance: DroidLinkService? = null
            private set

        /** False when Android refuses a foreground start from the background (Android 12+). */
        fun start(context: Context, withMicrophone: Boolean, talk: Boolean = false): Boolean {
            val intent = Intent(context, DroidLinkService::class.java)
                .setAction(if (talk) ACTION_TALK else ACTION_START)
                .putExtra(EXTRA_MIC, withMicrophone)
            return runCatching { context.startForegroundService(intent) }.isSuccess
        }

        fun pendingAction(context: Context, action: String): PendingIntent = PendingIntent.getService(
            context, action.hashCode(), Intent(context, DroidLinkService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun quit(context: Context) {
            context.startService(Intent(context, DroidLinkService::class.java).setAction(ACTION_QUIT))
        }
    }
}
