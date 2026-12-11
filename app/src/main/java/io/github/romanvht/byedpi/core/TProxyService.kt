package io.github.romanvht.byedpi.core

/**
 * JNI-обёртка над hev-socks5-tunnel (tun2socks): превращает трафик из
 * TUN-интерфейса VpnService в SOCKS5-подключения к локальному ByeDPI.
 *
 * Имя пакета и класса должны совпадать с экспортами libbyedpi.so:
 * Java_io_github_romanvht_byedpi_core_TProxyService_startTunnel / stopTunnel.
 */
class TProxyService {
    companion object {
        init {
            System.loadLibrary("byedpi")
        }
    }

    /** Блокирует поток, пока туннель работает. config — YAML-строка hev-socks5-tunnel. */
    fun start(config: String, tunFd: Int) {
        startTunnel(config, tunFd)
    }

    fun stop() {
        stopTunnel()
    }

    private external fun startTunnel(config: String, fd: Int)
    private external fun stopTunnel()
}
