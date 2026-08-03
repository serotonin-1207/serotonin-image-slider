package com.serotonin.imageslider.control

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.R
import com.serotonin.imageslider.domain.model.AppSettings
import com.serotonin.imageslider.receiver.AppControlReceiver

object AppStatusNotifier {
    private const val CHANNEL_ID = "app_operation_status"
    private const val NOTIFICATION_ID = 2001

    fun show(context: Context, settings: AppSettings) {
        if (!settings.operationsEnabled) return cancel(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return

        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "앱 자동 운영 상태", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "예약 실행 상태와 전체 기능 종료 버튼을 표시합니다."
                    setShowBadge(true)
                },
            )
        }

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AppControlReceiver::class.java).setAction(AppControlReceiver.ACTION_STOP_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val schedule = buildList {
            if (settings.photoEnabled) add("사진 ${settings.photoStartTime}~${settings.photoEndTime}")
            if (settings.musicEnabled) add("음악 ${settings.musicStartTime}~${settings.musicEndTime}")
        }.joinToString(" · ").ifBlank { "자동 재생 기능이 대기 중입니다." }

        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Serotonin 자동 운영 중")
                .setContentText(schedule)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$schedule\n알림을 누르면 앱을 열 수 있습니다."))
                .setContentIntent(openIntent)
                .addAction(0, "모든 기능 종료", stopIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build(),
        )
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }
}
