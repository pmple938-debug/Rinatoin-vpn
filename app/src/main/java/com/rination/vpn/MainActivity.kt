package com.rination.vpn

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val green = Color.rgb(57, 255, 120)
    private val bg = Color.rgb(5, 8, 6)
    private enum class Ui { OFF, CONNECTING, ON }
    private var ui = Ui.OFF
    private lateinit var status: TextView
    private lateinit var power: TextView
    private lateinit var tap: TextView
    private var mainShown = false
    private val handler = Handler(Looper.getMainLooper())
    private val connectTimeout = Runnable {
        if (ui == Ui.CONNECTING) {
            setUi(Ui.OFF, "ОШИБКА ПОДКЛЮЧЕНИЯ")
        }
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.getIntExtra(Config.EXTRA_STATE, -1)) {
                Config.STATE_STARTED -> setUi(Ui.ON)
                Config.STATE_STOPPED -> setUi(Ui.OFF)
                Config.STATE_FAILED -> setUi(Ui.OFF, "ОШИБКА ПОДКЛЮЧЕНИЯ")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        showSplash()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            showMainScreen()
        }, 1800)
    }

    override fun onStart() {
        super.onStart()
        val f = IntentFilter(Config.ACTION_STATE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, f, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, f)
        }
    }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(stateReceiver) } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        if (mainShown && ui != Ui.CONNECTING) setUi(if (isVpnActive()) Ui.ON else Ui.OFF)
    }

    private fun isVpnActive(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        for (n in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true
        }
        return false
    }

    private fun setUi(state: Ui, message: String? = null) {
        ui = state
        handler.removeCallbacks(connectTimeout)
        if (!mainShown) return
        when (state) {
            Ui.OFF -> {
                status.text = "●  " + (message ?: "ОТКЛЮЧЕНО")
                tap.text = "НАЖМИТЕ ДЛЯ ПОДКЛЮЧЕНИЯ"
                power.alpha = 1f
                power.background = rounded(Color.rgb(7, 17, 10), green, 500)
            }
            Ui.CONNECTING -> {
                status.text = "●  ПОДКЛЮЧЕНИЕ..."
                tap.text = "ПОДОЖДИТЕ"
                power.alpha = 0.6f
                handler.postDelayed(connectTimeout, 20000)
            }
            Ui.ON -> {
                status.text = "●  ПОДКЛЮЧЕНО • ByeByeDPI"
                tap.text = "НАЖМИТЕ ДЛЯ ОТКЛЮЧЕНИЯ"
                power.alpha = 1f
                power.background = rounded(Color.rgb(20, 70, 38), green, 500)
            }
        }
    }

    private fun toggle() {
        when (ui) {
            Ui.CONNECTING -> return
            Ui.ON -> {
                startService(Intent(this, RinationVpnService::class.java).setAction(Config.ACTION_STOP))
            }
            Ui.OFF -> {
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
                }
                val prepare = VpnService.prepare(this)
                if (prepare != null) {
                    startActivityForResult(prepare, 1)
                } else {
                    startVpn()
                }
            }
        }
    }

    private fun startVpn() {
        setUi(Ui.CONNECTING)
        val i = Intent(this, RinationVpnService::class.java)
            .setAction(Config.ACTION_START)
            .putExtra("args", Config.getArgs(this))
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1) {
            if (resultCode == RESULT_OK) startVpn()
            else setUi(Ui.OFF, "РАЗРЕШЕНИЕ VPN НЕ ВЫДАНО")
        }
    }

    private fun showSettings() {
        val input = EditText(this).apply {
            setText(Config.getArgs(this@MainActivity))
            setTextColor(Color.WHITE)
            setSingleLine(false)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("ByeByeDPI: параметры обхода")
            .setMessage("Аргументы движка (ciadpi). Адрес и порт ${Config.PROXY_IP}:${Config.PROXY_PORT} добавляются сами. Применятся при следующем подключении.")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                Config.setArgs(this, input.text.toString())
            }
            .setNeutralButton("По умолчанию") { _, _ ->
                Config.setArgs(this, Config.DEFAULT_ARGS)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showSplash() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setBackgroundColor(bg)
        }

        val logo = ImageView(this).apply {
            setImageResource(com.rination.vpn.R.drawable.r_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(logo, LinearLayout.LayoutParams(dp(220), dp(220)))

        val title = TextView(this).apply {
            text = "RINATION VPN"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, dp(6))
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "FAST • SECURE • ANONYMOUS"
            textSize = 12f
            setTextColor(green)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle)

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(green)
            progressTintList = android.content.res.ColorStateList.valueOf(green)
        }
        val progressParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(4)
        ).apply {
            topMargin = dp(42)
            leftMargin = dp(24)
            rightMargin = dp(24)
        }
        root.addView(progress, progressParams)

        val loading = TextView(this).apply {
            text = "Загрузка..."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        }
        root.addView(loading)
        setContentView(root)
    }

    private fun showMainScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(16))
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply { addView(page) }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = TextView(this).apply {
            text = "R"
            textSize = 34f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD_ITALIC)
            setTextColor(green)
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(13, 35, 21), green, 18)
            layoutParams = LinearLayout.LayoutParams(dp(58), dp(58))
        }
        header.addView(logo)
        val brand = TextView(this).apply {
            text = "RINATION VPN\nFAST • SECURE • ANONYMOUS"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(dp(14), 0, 0, 0)
            typeface = Typeface.DEFAULT_BOLD
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val gear = TextView(this).apply {
            text = "⚙"
            textSize = 27f
            setTextColor(green)
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener { showSettings() }
        }
        header.addView(gear)
        page.addView(header)
        page.addView(space(22))

        val profile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(16), dp(15), dp(16))
            background = rounded(Color.rgb(10, 18, 12), green, 18)
        }
        val avatar = TextView(this).apply {
            text = "R"
            textSize = 38f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD_ITALIC)
            setTextColor(green)
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(17, 44, 26), green, 100)
            layoutParams = LinearLayout.LayoutParams(dp(68), dp(68))
        }
        profile.addView(avatar)
        val details = TextView(this).apply {
            text = "ПРОФИЛЬ\nuser: univers\nuid: 1"
            setTextColor(Color.WHITE)
            textSize = 16f
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(15), 0, 0, 0)
        }
        profile.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        val premium = TextView(this).apply {
            text = "♛\nPREMIUM\nluxe"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(green)
            typeface = Typeface.DEFAULT_BOLD
        }
        profile.addView(premium)
        page.addView(profile)
        page.addView(space(28))

        val powerWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        power = TextView(this).apply {
            text = "⏻"
            textSize = 88f
            gravity = Gravity.CENTER
            setTextColor(green)
            background = rounded(Color.rgb(7, 17, 10), green, 500)
            elevation = dp(8).toFloat()
            setOnClickListener { toggle() }
        }
        powerWrap.addView(power, LinearLayout.LayoutParams(dp(220), dp(220)))
        tap = TextView(this).apply {
            text = "НАЖМИТЕ ДЛЯ ПОДКЛЮЧЕНИЯ"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(18), 0, 0)
        }
        powerWrap.addView(tap)
        page.addView(powerWrap)
        page.addView(space(26))

        val settings = card("DNS                         Proxy                         Port\n1.1.1.1                 127.0.0.1                    1080")
        page.addView(settings)
        page.addView(space(14))

        val statusCard = card("СОСТОЯНИЕ СОЕДИНЕНИЯ")
        status = TextView(this).apply {
            text = "●  ОТКЛЮЧЕНО"
            textSize = 16f
            setTextColor(green)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        }
        statusCard.addView(status)
        page.addView(statusCard)
        page.addView(space(14))

        val mode = card("РЕЖИМ РАБОТЫ\nByeByeDPI • VPN mode\n(трафик не шифруется, IP не скрывается)")
        page.addView(mode)
        page.addView(space(18))

        setContentView(scroll)
        mainShown = true
        setUi(if (isVpnActive()) Ui.ON else Ui.OFF)
    }

    private fun card(text: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(Color.rgb(9, 17, 11), green, 14)
        }
        box.addView(TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        return box
    }

    private fun rounded(color: Int, stroke: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); setCornerRadius(dp(radius).toFloat()); setStroke(dp(1), stroke)
    }
    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
