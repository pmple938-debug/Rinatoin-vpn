package com.rination.vpn

import android.content.Context

object Config {
    const val ACTION_START = "com.rination.vpn.action.START"
    const val ACTION_STOP = "com.rination.vpn.action.STOP"
    const val ACTION_STATE = "com.rination.vpn.action.STATE"
    const val EXTRA_STATE = "state"

    const val STATE_STOPPED = 0
    const val STATE_STARTED = 1
    const val STATE_FAILED = 2

    const val PROXY_IP = "127.0.0.1"
    const val PROXY_PORT = 1080
    const val DNS = "1.1.1.1"

    /** Стратегия обхода DPI по умолчанию (аргументы ciadpi). Можно менять в настройках ⚙. */
    const val DEFAULT_ARGS = "--split 1+s --disorder 3+s --tlsrec 1+s --auto=torst"

    private const val PREFS = "rination"
    private const val KEY_ARGS = "dpi_args"

    fun getArgs(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ARGS, DEFAULT_ARGS)?.takeIf { it.isNotBlank() } ?: DEFAULT_ARGS

    fun setArgs(ctx: Context, value: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ARGS, value.trim()).apply()
    }
}
