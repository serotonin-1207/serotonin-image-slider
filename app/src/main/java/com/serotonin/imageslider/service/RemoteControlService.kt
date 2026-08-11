package com.serotonin.imageslider.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.R
import com.serotonin.imageslider.control.AppOperations
import com.serotonin.imageslider.receiver.AppControlReceiver
import com.serotonin.imageslider.upload.WirelessPhotoUploadServer

class RemoteControlService : Service() {
    private var launchPermissionView: View? = null

    /**
     * 태블릿을 깊은 절전에 들어가지 못하게 잡아 두는 잠금.
     *
     * 이 태블릿은 하드웨어(TB365FC)와 롬(TB361FU_ROW)이 맞지 않아 밤사이 커널 패닉으로 죽는다.
     * MediaTek 계열에서는 절전에 들어가고 나오는 순간에 패닉이 나는 경우가 흔해,
     * 아예 잠들지 않게 해서 그 경로를 피해 본다. 근본 해결은 PRC 롬 복원이다.
     *
     * `PARTIAL_WAKE_LOCK` 은 **CPU 만** 깨워 둔다. 화면은 꺼지고 소리도 나지 않는다.
     * 깨우는 동작을 따로 하지 않으므로 추가 소모는 거의 없다. 태블릿은 늘 충전 중이다.
     */
    private var awakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        running = true
        startAsForeground()
        attachRemoteLaunchPermissionWindow()
        // 배터리를 아끼려고 쉬는 중에는 절전 방지를 놓는다.
        // 배터리가 바닥나는 판에 CPU 를 붙잡고 있으면 앞뒤가 맞지 않는다.
        serviceScope.launch {
            kotlinx.coroutines.flow.combine(
                (application as com.serotonin.imageslider.SerotoninApplication).container.settingsRepository.settings
                    .map { it.preventDeepSleep },
                com.serotonin.imageslider.control.BatteryRest.status.map { it.resting },
            ) { prevent, resting -> prevent && !resting }
                .distinctUntilChanged()
                .collect(::applyAwakeLock)
        }
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        // 밤사이 몇 시에 죽는지 알아내기 위한 기록. 끊긴 마지막 줄이 사망 시각이다.
        serviceScope.launch {
            while (true) {
                com.serotonin.imageslider.diagnostics.HeartbeatLog.record(this@RemoteControlService)
                kotlinx.coroutines.delay(5 * 60 * 1000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when {
            intent?.action == ACTION_SERVER_STOPPED -> {
                // 무선 서버만 멈춘 것이다. 절전 방지를 쓰는 중이면 이 서비스는 계속 살아 있어야 한다.
                val keepAwake = runCatching {
                    runBlocking {
                        (application as com.serotonin.imageslider.SerotoninApplication)
                            .container.settingsRepository.settings.first().preventDeepSleep
                    }
                }.getOrDefault(false)
                if (keepAwake) startAsForeground() else stopSelf()
            }
            intent?.action == ACTION_START || intent == null -> {
                startAsForeground()
                attachRemoteLaunchPermissionWindow()
                WirelessPhotoUploadServer.startFromService(this)
            }
        }
        return START_STICKY
    }

    /**
     * 배터리 상태를 지켜본다. `ACTION_BATTERY_CHANGED` 는 잔량이나 충전 여부가 바뀔 때만 오므로
     * 따로 주기를 돌 필요가 없다.
     */
    private val batteryReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
            val percent = if (level < 0 || scale <= 0) -1 else level * 100 / scale
            val charging = (intent?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            serviceScope.launch {
                val settings = runCatching {
                    (application as com.serotonin.imageslider.SerotoninApplication)
                        .container.settingsRepository.settings.first()
                }.getOrNull() ?: return@launch
                com.serotonin.imageslider.control.BatteryRest
                    .evaluate(this@RemoteControlService, settings, percent, charging)
            }
        }
    }

    private fun applyAwakeLock(prevent: Boolean) {
        runCatching {
            if (prevent) {
                if (awakeLock?.isHeld == true) return@runCatching
                awakeLock = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Serotonin:StayAwake")
                    .apply { setReferenceCounted(false); acquire() }
            } else {
                if (awakeLock?.isHeld == true) awakeLock?.release()
                awakeLock = null
            }
        }
    }

    override fun onDestroy() {
        running = false
        runCatching { unregisterReceiver(batteryReceiver) }
        applyAwakeLock(false)
        serviceScope.cancel()
        launchPermissionView?.let { view -> runCatching { getSystemService(WindowManager::class.java).removeView(view) } }
        launchPermissionView = null
        WirelessPhotoUploadServer.stopFromService()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForeground() {
        val notification = buildNotification(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun attachRemoteLaunchPermissionWindow() {
        if (launchPermissionView != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !Settings.canDrawOverlays(this)) return
        val view = View(this).apply { alpha = .01f }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            1,
            1,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = .01f
        }
        runCatching { getSystemService(WindowManager::class.java).addView(view, params) }
            .onSuccess { launchPermissionView = view }
    }

    companion object {
        const val ACTION_START = "com.serotonin.imageslider.remote.START"

        /** 무선 서버만 멈췄다. 절전 방지가 꺼져 있을 때만 서비스도 함께 내린다. */
        const val ACTION_SERVER_STOPPED = "com.serotonin.imageslider.remote.SERVER_STOPPED"
        private const val CHANNEL_ID = "remote_control_standby"
        private const val NOTIFICATION_ID = 2002
        @Volatile private var running = false

        fun refreshNotification(context: Context) {
            if (!running) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, buildNotification(context))
        }

        private fun buildNotification(context: Context): android.app.Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "휴대폰 원격 연결", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "휴대폰에서 태블릿을 중지하거나 다시 시작할 수 있게 연결을 유지합니다."
                        setShowBadge(true)
                    },
                )
            }
            val enabled = AppOperations.enabled.value
            val open = PendingIntent.getActivity(
                context,
                20,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val controlAction = if (enabled) AppControlReceiver.ACTION_STOP_ALL else AppControlReceiver.ACTION_START_ALL
            val control = PendingIntent.getBroadcast(
                context,
                if (enabled) 21 else 22,
                Intent(context, AppControlReceiver::class.java).setAction(controlAction),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(if (enabled) "Serotonin 원격 연결 중" else "Serotonin 원격 재시작 대기")
                .setContentText(if (enabled) "휴대폰에서 재생을 제어할 수 있습니다." else "재생은 모두 중지됨 · 휴대폰에서 다시 시작 가능")
                .setContentIntent(open)
                .addAction(0, if (enabled) "모든 기능 종료" else "모든 기능 다시 시작", control)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        }
    }
}
