package net.gozar.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.net.TrafficStats
import android.os.Process
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.setup
import io.nekohasekai.libbox.newCommandServer

class GozarVpnService : VpnService(), CommandServerHandler {

    private var tunFd: ParcelFileDescriptor? = null
    private var aetherSpec: AetherSpec? = null
    private var torSpec: String? = null
    private var blockFd: ParcelFileDescriptor? = null
    private val scope = CoroutineScope(Dispatchers.IO)
    private var pollJob: Job? = null
    private var configName: String = "VPN"
    private var stopLabel: String = "Disconnect"
    @Volatile private var tearingDown = false
    private var autoSelector: AutoSelector? = null
    private var autoJob: Job? = null
    @Volatile private var commandServer: CommandServer? = null
    @Volatile private var activeConfig: String = ""

    override fun onCreate() {
        super.onCreate()
        TorLog.sink = { line -> Log.i("VPN", line) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                runCatching { blockFd?.close() }; blockFd = null
                die(null)
                return START_NOT_STICKY
            }
            ACTION_WARM -> {
                if (tunFd != null) {
                    VpnBridge.sendConnected(applicationContext)
                    return START_STICKY
                }
                return START_NOT_STICKY
            }
            else -> {
                val configJson = intent?.getStringExtra(EXTRA_CONFIG)
                aetherSpec = AetherSpec.parse(intent?.getStringExtra(EXTRA_AETHER))
                torSpec = intent?.getStringExtra(EXTRA_TOR)
                configName = intent?.getStringExtra(EXTRA_NAME) ?: "VPN"
                stopLabel = intent?.getStringExtra(EXTRA_STOP_LABEL) ?: "Disconnect"
                if (configJson.isNullOrEmpty()) {
                    die("No config provided")
                    return START_NOT_STICKY
                }
                startTunnel(configJson)
            }
        }
        return START_STICKY
    }

    private fun startTunnel(configJson: String) {
        if (commandServer != null) return
        tearingDown = false
        activeConfig = configJson
        startForeground(NOTIF_ID, buildNotification())
        scope.launch {
            try {
                val workDir = getExternalFilesDir(null) ?: filesDir
                workDir.mkdirs()
                setup(SetupOptions(
                    basePath = filesDir.absolutePath,
                    workingPath = workDir.absolutePath,
                    tempPath = cacheDir.absolutePath,
                    fixAndroidStack = false,
                    commandServerListenPort = 0,
                    commandServerSecret = "",
                    logMaxLines = 3000,
                    debug = BuildConfig.DEBUG,
                    crashReportSource = "KimiVPN",
                    appVersion = BuildConfig.VERSION_CODE.toString(),
                    appMarketingVersion = BuildConfig.VERSION_NAME,
                    oomKillerEnabled = false,
                    oomKillerDisabled = false,
                    oomMemoryLimit = 0L,
                    powerReportEnabled = false,
                    platformMetadata = """{"os":"Android"}"""
                ))
                val platform = SingBoxPlatform.create(this@GozarVpnService) { mtu ->
                    val builder = Builder()
                        .setSession("KimiVPN")
                        .setMtu(mtu.coerceIn(576, 9000))
                        .addAddress("172.19.0.1", 30)
                        .addDnsServer("1.1.1.1")
                        .addRoute("0.0.0.0", 0)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
                    builder.addAddress("fdfe:dcba:9876::1", 126)
                    builder.addRoute("::", 0)
                    applyPerApp(builder)
                    val pfd = builder.establish() ?: error("VPN permission not granted")
                    tunFd = pfd
                    pfd.fd
                }
                val server = checkNotNull(newCommandServer(this@GozarVpnService, platform))
                server.start()
                commandServer = server
                val store = ConfigStore.get(applicationContext)
                val include = if (store.perAppMode.value == PerAppMode.ALLOWLIST) store.perAppList.value else emptyList()
                val exclude = if (store.perAppMode.value == PerAppMode.BLOCKLIST) store.perAppList.value + packageName else listOf(packageName)
                server.startOrReloadService(configJson, OverrideOptions(false, include, exclude))
                if (tunFd == null) error("sing-box did not establish the Android TUN")
                VpnBridge.sendConnected(applicationContext)
                startPolling()
                startAutoSelect()
                Log.i(TAG, "sing-box libbox started; Android TUN established")
            } catch (e: Exception) {
                Log.e(TAG, "sing-box failed to start", e)
                die(e.message ?: "sing-box failed to start")
            }
        }
    }

    private fun stopCore() {
        val server = commandServer
        commandServer = null
        if (server != null) runCatching {
            server.closeService()
            server.goClose()
        }.onFailure { Log.w(TAG, "libbox shutdown failed", it) }
    }

    override fun serviceStop() {
        if (!tearingDown) die(null)
    }

    override fun serviceReload() {
        val server = commandServer ?: return
        val config = activeConfig
        if (config.isNotBlank()) scope.launch {
            runCatching {
                server.startOrReloadService(config, OverrideOptions(false, emptyList(), listOf(packageName)))
            }.onFailure { Log.e(TAG, "libbox reload failed", it) }
        }
    }

    override fun getSystemProxyStatus(): SystemProxyStatus = SystemProxyStatus(false, false)
    override fun setSystemProxyEnabled(enabled: Boolean) = Unit
    override fun triggerNativeCrash() { throw RuntimeException("libbox requested native crash") }
    override fun writeDebugMessage(message: String) { Log.d("sing-box", message) }
    override fun connectSSHAgent(): Int = -1

    private fun startAutoSelect() {
        if (autoJob?.isActive == true) return
        val store = ConfigStore.get(applicationContext)
        val selector = AutoSelector(applicationContext, store) { target ->
            switchTunnel(target)
        }
        autoSelector = selector
        autoJob = scope.launch {
            store.autoSelect.collect { on ->
                if (on) selector.start(this) else selector.stop()
            }
        }
    }

    private fun stopAutoSelect() {
        autoJob?.cancel(); autoJob = null
        autoSelector?.stop(); autoSelector = null
    }

    private fun switchTunnel(config: ProxyConfig) {
        if (tearingDown) return
        val store = ConfigStore.get(applicationContext)
        val json = ConfigBuilder.build(
            config, store.fragment.value, store.splitRouting.value,
            store.sniffing.value, store.sniffTypes.value,
            adBlock = store.adBlock.value,
            fakeDns = store.fakeDns.value,
            encryptedDns = store.encryptedDns.value,
            onionRouting = store.onionRouting.value
        )
        Log.d(TAG, "switching tunnel to ${config.name}")
        pollJob?.cancel(); pollJob = null
        stopCore()
        AetherController.stop()
        TorController.stop()
        runCatching { tunFd?.close() }; tunFd = null
        aetherSpec = AetherSpec.from(config)
        torSpec = if (config.protocol == "tor")
            config.torCountry + "|" + (if (config.torThroughVpn) "1" else "0") else null
        configName = config.name
        VpnState.setConnecting(config.id)
        startTunnel(json)
    }

    private fun setupGeoAssets() {
        val dir = filesDir
        runCatching {
            listOf("geoip.dat", "geosite.dat").forEach { name ->
                val out = File(dir, name)
                if (!out.exists() || out.length() == 0L) {
                    assets.open(name).use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "geo assets not bundled: ${it.message}") }
    }

    private fun applyPerApp(builder: Builder) {
        val store = ConfigStore.get(applicationContext)
        val mode = store.perAppMode.value
        val list = store.perAppList.value

        when (mode) {
            PerAppMode.ALLOWLIST -> {
                if (list.isEmpty()) {
                    runCatching { builder.addDisallowedApplication(packageName) }
                } else {
                    list.forEach { pkg ->
                        runCatching { builder.addAllowedApplication(pkg) }
                    }
                }
            }
            PerAppMode.BLOCKLIST -> {
                (list + packageName).forEach { pkg ->
                    runCatching { builder.addDisallowedApplication(pkg) }
                }
            }
            PerAppMode.OFF -> {
                runCatching { builder.addDisallowedApplication(packageName) }
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var lastUp = 0L
            var lastDown = 0L
            while (isActive && !tearingDown) {
                val up = TrafficStats.getUidTxBytes(Process.myUid()).coerceAtLeast(0L)
                val down = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
                val upSpeed = (up - lastUp).coerceAtLeast(0L)
                val downSpeed = (down - lastDown).coerceAtLeast(0L)
                lastUp = up; lastDown = down

                VpnBridge.sendCounters(applicationContext, up, down, upSpeed, downSpeed)

                if (!tearingDown) {
                    getSystemService(NotificationManager::class.java)
                        ?.notify(NOTIF_ID, buildNotification(downSpeed, upSpeed))
                }

                delay(1000)
            }
        }
    }

    private fun die(error: String?) {
        if (tearingDown) return
        val killOn = runCatching { ConfigStore.get(applicationContext).killSwitch.value }.getOrDefault(false)
        if (error != null && killOn) {
            AetherController.stop()
            TorController.stop()
            enterKillSwitch(error)
            return
        }
        tearingDown = true
        stopAutoSelect()
        pollJob?.cancel()
        pollJob = null
        runCatching { Gozarcore.stop() }
        AetherController.stop()
        TorController.stop()
        if (error != null) VpnBridge.sendError(applicationContext, error)
        else VpnBridge.sendDisconnected(applicationContext)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID) }
        stopSelf()
        scope.launch {
            delay(60)
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    private fun enterKillSwitch(reason: String) {
        pollJob?.cancel(); pollJob = null
        runCatching { Gozarcore.stop() }
        runCatching { tunFd?.close() }; tunFd = null
        val b = Builder()
            .setSession("GozarNet (blocked)")
            .setMtu(1500)
            .addAddress("10.10.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
        applyPerApp(b)
        blockFd = runCatching { b.establish() }.getOrNull()
        VpnBridge.sendError(applicationContext, reason)
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIF_ID, buildBlockedNotification())
        }
    }

    override fun onDestroy() {
        stopAutoSelect()
        stopCore()
        runCatching { tunFd?.close() }; tunFd = null
        AetherController.stop()
        TorController.stop()
        runCatching { blockFd?.close() }; blockFd = null
        runCatching { getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID) }
        super.onDestroy()
    }

    private fun buildNotification(downSpeed: Long = 0, upSpeed: Long = 0): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "GozarNet", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1, Intent(this, GozarVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val speedLine = "↓ ${fmt(downSpeed)}/s   ↑ ${fmt(upSpeed)}/s"
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(configName)
            .setContentText(speedLine)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pi)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, stopLabel, stopPi
                ).build()
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun buildBlockedNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "GozarNet", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1, Intent(this, GozarVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Kill switch active")
            .setContentText("Connection lost — internet is blocked to prevent leaks")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pi)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, stopLabel, stopPi
                ).build()
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun fmt(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }

    companion object {
        private const val TAG = "GozarVpnService"
        private const val CHANNEL_ID = "gozarnet_vpn"
        private const val NOTIF_ID = 1
        const val ACTION_STOP = "net.gozar.app.STOP"
        const val ACTION_WARM = "net.gozar.app.WARM"
        const val EXTRA_CONFIG = "net.gozar.app.CONFIG"
        const val EXTRA_AETHER = "net.gozar.app.AETHER"
        const val EXTRA_TOR = "net.gozar.app.TOR"
        const val EXTRA_NAME = "net.gozar.app.NAME"
        const val EXTRA_STOP_LABEL = "net.gozar.app.STOP_LABEL"
    }
}