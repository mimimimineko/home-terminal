package io.github.mimimimineko.luma.display

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.MainActivity
import io.github.mimimimineko.luma.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 画面を消す権限(端末管理アプリの「画面のロック」だけ)。 */
class ScreenOffAdmin : DeviceAdminReceiver() {
    companion object {
        private fun component(context: Context) = ComponentName(context, ScreenOffAdmin::class.java)

        fun isActive(context: Context): Boolean =
            context.getSystemService(DevicePolicyManager::class.java).isAdminActive(component(context))

        fun requestIntent(context: Context): Intent =
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "部屋が暗くなったときに画面を消すために使います。ほかの操作はしません。")

        fun turnOff(context: Context) {
            if (isActive(context)) context.getSystemService(DevicePolicyManager::class.java).lockNow()
        }
    }
}

/** Android 14 以降で、消した画面を点け直すための許可。無いまま消すと戻せなくなるので、先に確かめる。 */
object WakePermission {
    private const val OP = "android:turn_screen_on"
    private const val SETTINGS = "android.settings.TURN_SCREEN_ON_SETTINGS"

    fun isGranted(context: Context): Boolean = Build.VERSION.SDK_INT < 34 ||
        context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(OP, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

    fun openSettings(context: Context) {
        try {
            context.startActivity(Intent(SETTINGS, "package:${context.packageName}".toUri()))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}

/**
 * 画面を消しているあいだだけ動き、明るくなったら点け直す。
 * センサーが止まる端末だと分かったら設定に残し、以後は真っ黒な画面で代替する。
 */
class ScreenOffService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), foregroundType())
        if (wakeLock == null) {
            val power = getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "luma:watch").apply { acquire(MAX_WATCH_MILLIS) }
            // 画面を消しているあいだも、スマホの目覚ましの知らせをすぐ受け取れるようにする。
            wifiLock = applicationContext.getSystemService(WifiManager::class.java)?.createWifiLock(WIFI_MODE, "luma:link")?.apply { acquire() }
            watch()
        }
        return START_NOT_STICKY
    }

    private fun watch() {
        val app = application as LumaApp
        scope.launch {
            app.display.state.first { it.panel != Panel.OFF }
            turnScreenOn()
            delay(WAKE_CHECK_MILLIS)
            if (!getSystemService(PowerManager::class.java).isInteractive) {
                app.updateSettings { it.copy(display = it.display.copy(wakeFails = true)) }
            }
            stopSelf()
        }
        if (app.display.hasLightSensor) scope.launch {
            while (true) {
                delay(PROBE_EVERY_MILLIS)
                if (!app.display.sensorAlive()) {
                    app.updateSettings { it.copy(display = it.display.copy(sensorSleepsWithScreen = true)) }
                    break
                }
            }
        }
    }

    @Suppress("DEPRECATION") // 消えている画面を、画面を開き直さずに点ける方法はこれしかない。
    private fun turnScreenOn() {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "luma:on")
            .acquire(WAKE_CHECK_MILLIS * 2)
    }

    private fun foregroundType() =
        if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "消灯中の見張り", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("画面を消しています")
            .setContentText("部屋が明るくなったら点けます")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wifiLock?.let { if (it.isHeld) it.release() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        // 後から出た LOW_LATENCY は、画面が点いているときにしか効かない。
        @Suppress("DEPRECATION")
        private const val WIFI_MODE = WifiManager.WIFI_MODE_FULL_HIGH_PERF
        private const val CHANNEL = "screen-off"
        private const val NOTIFICATION_ID = 1
        private const val PROBE_EVERY_MILLIS = 60_000L
        private const val WAKE_CHECK_MILLIS = 3_000L
        private const val MAX_WATCH_MILLIS = 24 * 60 * 60 * 1000L

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, ScreenOffService::class.java))
    }
}
