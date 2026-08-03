package com.serotonin.imageslider.control

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.AlarmManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.R
import com.serotonin.imageslider.service.RemoteControlService

object SlideshowLauncher {
    fun launch(context: Context) {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || android.provider.Settings.canDrawOverlays(app)) {
            ContextCompat.startForegroundService(
                app,
                Intent(app, RemoteControlService::class.java).setAction(RemoteControlService.ACTION_START),
            )
        }
        val backgroundLaunchOptions = if (Build.VERSION.SDK_INT >= 35) {
            ActivityOptions.makeBasic().apply {
                setPendingIntentCreatorBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS,
                )
            }.toBundle()
        } else null
        val intent = Intent(app, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_START_SLIDESHOW, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // Foreground/visible devices can open immediately. The full-screen alarm
        // notification below remains the fallback for Android background limits.
        runCatching { app.startActivity(intent) }
        // Android blocks a foreground service from directly bringing an Activity
        // to the front. An exact alarm delivery receives the temporary background
        // launch allowance that scheduled 06:00 starts already use successfully.
        val alarmIntent = Intent(app, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_START_SLIDESHOW, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val alarmPending = PendingIntent.getActivity(
            app,
            4_002,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            backgroundLaunchOptions,
        )
        val alarmManager = app.getSystemService(AlarmManager::class.java)
        val triggerAt = SystemClock.elapsedRealtime() + 300
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarmPending)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarmPending)
            }
        }
        val pending = PendingIntent.getActivity(
            app,
            4_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            backgroundLaunchOptions,
        )
        val manager = app.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "슬라이드쇼 원격 시작", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "휴대폰 명령으로 잠긴 화면에서 슬라이드쇼를 시작합니다."
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                },
            )
        }
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Serotonin 슬라이드쇼 시작")
                .setContentText("휴대폰에서 재생을 시작했습니다.")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .setAutoCancel(true)
                .setTimeoutAfter(15_000)
                .build(),
        )
    }

    fun clearNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    private const val CHANNEL_ID = "remote_slideshow_start"
    private const val NOTIFICATION_ID = 4_001
}
