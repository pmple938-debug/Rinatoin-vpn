package com.rination.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import io.github.romanvht.byedpi.core.ByeDpiProxy
import io.github.romanvht.byedpi.core.TProxyService
import java.net.InetSocketAddress
import java.net.Socket

/**
 * VPN-сервис: поднимает ByeDPI (локальный SOCKS5) и tun2socks поверх TUN-интерфейса.
 * Работает в отдельном процессе ":native" (см. манифест): движок ByeDPI нельзя
 * запустить дважды в одном процессе, поэтому после остановки процесс завершается.
 */
class RinationVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var proxy: ByeDpiProxy? = null
    private var tunnel: TProxyService? = null
    private var proxyThread: Thread? = null
    private var tunnelThread: Thread? = null

    @Volatile private var running = false
    @Volatile private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Config.ACTION_STOP -> {
                shutdown(Config.STATE_STOPPED)
            }
            Config.ACTION_START -> {
                if (!running && !stopping) {
                    running = true
                    showForeground()
                    val args = intent.getStringExtra("args") ?: Config.DEFAULT_ARGS
                    Thread({ startEngine(args) }, "rination-start").start()
                }
            }
            else -> {
                // Перезапуск системой / «Always-on VPN» без аргументов: просто завершаемся.
                if (!running) {
                    showForeground()
                    shutdown(Config.STATE_STOPPED)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startEngine(userArgs: String) {
        try {
            val argv = ArrayList<String>()
            argv.add("ciadpi")
            argv.add("--ip"); argv.add(Config.PROXY_IP)
            argv.add("--port"); argv.add(Config.PROXY_PORT.toString())
            userArgs.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { argv.add(it) }

            val p = ByeDpiProxy()
            proxy = p
            val failedEarly = booleanArrayOf(false)
            proxyThread = Thread({
                try {
                    p.startProxy(argv.toTypedArray())
                } catch (_: Throwable) {
                }
                // Если прокси завершился сам (ошибка в аргументах и т.п.)
                if (running && !stopping) {
                    failedEarly[0] = true
                    shutdown(Config.STATE_FAILED)
                }
            }, "ByeDPI").also { it.start() }

            if (!waitForProxy(failedEarly)) {
                shutdown(Config.STATE_FAILED)
                return
            }

            val builder = Builder()
                .setSession("Rination VPN")
                .setMtu(8500)
                .addAddress("10.10.10.10", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer(Config.DNS)
            // Трафик самого приложения (ByeDPI) не должен заходить обратно в туннель.
            builder.addDisallowedApplication(packageName)
            val pi = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.setConfigureIntent(pi)

            val fd = builder.establish()
            if (fd == null) {
                shutdown(Config.STATE_FAILED)
                return
            }
            tun = fd

            val config = """
                tunnel:
                  mtu: 8500
                  ipv4: 10.10.10.10
                socks5:
                  port: ${Config.PROXY_PORT}
                  address: ${Config.PROXY_IP}
                  udp: 'udp'
                misc:
                  task-stack-size: 81920
            """.trimIndent()

            val t = TProxyService()
            tunnel = t
            val tunFd = fd.fd
            tunnelThread = Thread({
                try {
                    t.start(config, tunFd)
                } catch (_: Throwable) {
                }
                if (running && !stopping) shutdown(Config.STATE_FAILED)
            }, "HEV").also { it.start() }

            // Даём туннелю секунду на запуск и сообщаем интерфейсу.
            Thread.sleep(600)
            if (running && !stopping) sendState(Config.STATE_STARTED)
        } catch (e: Throwable) {
            shutdown(Config.STATE_FAILED)
        }
    }

    private fun waitForProxy(failedEarly: BooleanArray): Boolean {
        val deadline = System.currentTimeMillis() + 6000
        while (System.currentTimeMillis() < deadline) {
            if (failedEarly[0] || stopping) return false
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(Config.PROXY_IP, Config.PROXY_PORT), 300)
                }
                return true
            } catch (_: Exception) {
                Thread.sleep(150)
            }
        }
        return false
    }

    @Synchronized
    private fun shutdown(state: Int) {
        if (stopping) return
        stopping = true
        running = false
        Thread({
            try { tunnel?.stop() } catch (_: Throwable) {}
            try { proxy?.stopProxy() } catch (_: Throwable) {}
            try { tunnelThread?.join(1500) } catch (_: Throwable) {}
            try { proxyThread?.join(1500) } catch (_: Throwable) {}
            try { tun?.close() } catch (_: Throwable) {}
            tun = null
            sendState(state)
            Handler(Looper.getMainLooper()).post {
                try {
                    if (Build.VERSION.SDK_INT >= 24) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                    } else {
                        @Suppress("DEPRECATION")
                        stopForeground(true)
                    }
                } catch (_: Throwable) {}
                stopSelf()
                // Движок ByeDPI одноразовый для процесса — завершаем процесс :native.
                Handler(Looper.getMainLooper()).postDelayed({
                    Process.killProcess(Process.myPid())
                }, 300)
            }
        }, "rination-stop").start()
    }

    override fun onRevoke() {
        // Пользователь отключил VPN из системы / его заменило другое VPN-приложение.
        shutdown(Config.STATE_STOPPED)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!stopping) {
            // Сервис уничтожен системой: освобождаем всё и завершаем процесс.
            try { tunnel?.stop() } catch (_: Throwable) {}
            try { proxy?.stopProxy() } catch (_: Throwable) {}
            try { tun?.close() } catch (_: Throwable) {}
            sendState(Config.STATE_STOPPED)
            Process.killProcess(Process.myPid())
        }
    }

    private fun sendState(state: Int) {
        sendBroadcast(
            Intent(Config.ACTION_STATE)
                .setPackage(packageName)
                .putExtra(Config.EXTRA_STATE, state)
        )
    }

    private fun showForeground() {
        val channelId = "rination_vpn"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Rination VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RinationVpnService::class.java).setAction(Config.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, channelId)
        } else {
            Notification.Builder(this)
        }
        val n = b.setContentTitle("Rination VPN")
            .setContentText("ByeByeDPI включён")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "Отключить",
                    stop
                ).build()
            )
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }
}
