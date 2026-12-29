package io.github.aedev.flow.localserver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import io.github.aedev.flow.localserver.control.HandoffDelivery
import io.github.aedev.flow.localserver.control.RemoteSession
import io.github.aedev.flow.localserver.control.ServerResume
import io.github.aedev.flow.localserver.http.FIRST_PORT
import io.github.aedev.flow.localserver.http.PORT_SPAN
import io.github.aedev.flow.localserver.http.lanAddress
import io.github.aedev.flow.localserver.http.startOnFreePort
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.phone.phoneSide
import io.github.aedev.flow.localserver.phone.releaseHeadlessViewModels
import io.github.aedev.flow.localserver.phone.watchSessions
import io.github.aedev.flow.localserver.remote.SETTINGS_ROUTE
import io.github.aedev.flow.localserver.web.DynamicColorHelper
import io.github.aedev.flow.localserver.web.WebTheme
import io.github.aedev.flow.widget.core.action.WidgetDeepLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Embedded web server foreground service + notification. */
class ServerService : Service() {
    private var server: LocalHttpServer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var handoffJob: Job? = null
    private var relayJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Null intent: sticky restart after switch.
        if (intent == null && !ServerResume.consume(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isRunning) {
            startServer()
        }
        return if (intent?.action == ACTION_KEEP) START_STICKY else START_NOT_STICKY
    }

    private fun startServer() {
        WebTheme.lightColors = DynamicColorHelper.getThemeColors(this, false)
        WebTheme.darkColors = DynamicColorHelper.getThemeColors(this, true)

        ensureChannel()
        mutablePortsBusy.value = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification(null), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification(null))
        }

        try {
            val bound =
                startOnFreePort {
                    LocalHttpServer(this, it).also { candidate ->
                        runCatching { candidate.startServer() }.onFailure {
                            candidate.stopServer()
                            throw it
                        }
                    }
                }
            if (bound == null) {
                mutablePortsBusy.value = true
                serverLog("Ports $FIRST_PORT-${FIRST_PORT + PORT_SPAN - 1} are all in use")
                stopSelf()
                return
            }
            server = bound.value
            mutablePort.value = bound.port
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(localAddress))
            mutableRunning.value = true
            val delivery = HandoffDelivery(this)
            RemoteSession.handoffOutcome = delivery::outcome
            handoffJob =
                serviceScope.launch {
                    RemoteSession.handoffs.collect { handoff ->
                        runCatching { delivery.deliver(handoff) }.onFailure {
                            if (it is CancellationException) throw it
                            serverLog("Handoff delivery failed: ${it.message}")
                        }
                    }
                }
            relayJob = serviceScope.launch(Dispatchers.Main) { phoneSide.follow(PhoneData(applicationContext).history) }

            try {
                val pm = getSystemService(POWER_SERVICE) as PowerManager?
                if (pm != null && wakeLock?.isHeld != true) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FlowLocalServer::WakeLock").apply { acquire() }
                }
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager?
                if (wm != null && wifiLock?.isHeld != true) {
                    wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "FlowLocalServer::WifiLock").apply { acquire() }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            serverLog("Local server running at: $localAddress")
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun stopServer() {
        RemoteSession.handoffOutcome = null
        handoffJob?.cancel()
        handoffJob = null
        relayJob?.cancel()
        relayJob = null
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wifiLock?.let { if (it.isHeld) runCatching { it.release() } }
        server?.stopServer()
        server = null
        releaseHeadlessViewModels()
        watchSessions.endAll()
        mutableRunning.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // Android 15+ dataSync FGS cap (~6h): stop without restart (background start limit).
    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        serverLog("Foreground service time limit reached, stopping local server")
        stopSelf(startId)
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    // Server switch: first settings entry.
    private fun notification(address: String?) =
        NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setContentTitle(NOTIFICATION_TITLE)
            .apply { if (address != null) setContentText("Listening on: $address") }
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    WidgetDeepLink.openRoute(this, SETTINGS_ROUTE),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            ).setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, "Local web server", NotificationManager.IMPORTANCE_LOW)
                channel.setSound(null, null)
                channel.enableVibration(false)
                channel.setShowBadge(false)
                manager.createNotificationChannel(channel)
            }
        }
    }

    val localAddress: String
        get() {
            val localIp = getLocalIpAddress()
            return if (localIp != null) "http://$localIp:$port" else "http://127.0.0.1:$port"
        }

    companion object {
        private const val CHANNEL_ID = "flow_local_server"
        private const val NOTIFICATION_ID = 4097
        private const val NOTIFICATION_TITLE = "Local server running"
        private val mutablePort = MutableStateFlow(FIRST_PORT)

        /** Bound port (from [FIRST_PORT]). */
        val port: Int
            get() = mutablePort.value

        private val mutablePortsBusy = MutableStateFlow(false)

        /** True: all ports taken. */
        val portsBusy: StateFlow<Boolean> = mutablePortsBusy.asStateFlow()

        private val mutableRunning = MutableStateFlow(false)

        // Socket-bound state (saved "enabled" may be stale).
        val runningState: StateFlow<Boolean> = mutableRunning.asStateFlow()

        val isRunning: Boolean
            get() = mutableRunning.value

        fun start(context: Context) {
            val intent = Intent(context, ServerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        private const val ACTION_KEEP = "io.github.aedev.flow.localserver.KEEP_ACROSS_RESTART"

        /** Sticky restart (background Activity start blocked). */
        fun keepAcrossRestart(context: Context) {
            ServerResume.arm(context)
            context.startService(Intent(context, ServerService::class.java).setAction(ACTION_KEEP))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ServerService::class.java))
        }

        @JvmStatic
        fun getLocalIpAddress(): String? = lanAddress()
    }
}
