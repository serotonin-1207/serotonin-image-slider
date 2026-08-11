package com.serotonin.imageslider.control

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.R
import com.serotonin.imageslider.core.util.BatteryGuard
import com.serotonin.imageslider.core.util.ScreenOff
import com.serotonin.imageslider.diagnostics.BootDiagnostics
import com.serotonin.imageslider.domain.model.AppSettings
import com.serotonin.imageslider.receiver.BootRecoveryReceiver
import com.serotonin.imageslider.service.MusicPlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 배터리가 바닥나기 전에 재생을 멈추고 충전을 기다린다.
 *
 * 액자는 늘 충전기를 꽂아 두는 물건이라 배터리로 도는 것은 코드가 빠졌거나 정전이 났다는 뜻이다.
 * 그대로 두면 완전 방전으로 꺼진다. 미리 멈추고 화면을 끄면 남은 배터리로 훨씬 오래 버티고,
 * 알림으로 충전을 부탁할 수 있다.
 *
 * 판정 자체는 [BatteryGuard] 가 한다. 여기서는 그 결정을 실제 동작으로 옮긴다.
 *
 * **되돌아올 때 시간표를 다시 본다.** 충전이 끝난 시각이 운영 시간 밖일 수 있으므로
 * 무턱대고 재생하지 않고 [BootRecoveryReceiver] 의 복구 경로를 그대로 쓴다.
 * 부팅 복구와 같은 판정을 거치니 규칙이 갈라지지 않는다.
 */
object BatteryRest {
    data class Status(
        val resting: Boolean = false,
        val level: Int = -1,
        val charging: Boolean = false,
        val resumePercent: Int = BatteryGuard.DEFAULT_RESUME_PERCENT,
    ) {
        val message: String get() = BatteryGuard.message(level, charging, resumePercent)
    }

    private val mutableStatus = MutableStateFlow(Status())
    val status: StateFlow<Status> = mutableStatus.asStateFlow()

    private const val CHANNEL_ID = "battery_rest"
    private const val NOTIFICATION_ID = 2003

    /** 배터리 상태가 바뀔 때마다 부른다. 상태가 실제로 뒤집힐 때만 동작한다. */
    fun evaluate(context: Context, settings: AppSettings, level: Int, charging: Boolean) {
        val app = context.applicationContext
        val previous = mutableStatus.value
        if (!settings.batterySaverEnabled) {
            if (previous.resting) wake(app, "설정에서 배터리 절약을 껐다")
            mutableStatus.value = Status(false, level, charging, previous.resumePercent)
            return
        }
        val resume = BatteryGuard.normalizeResume(settings.batteryStopPercent, settings.batteryResumePercent)
        val resting = BatteryGuard.shouldRest(previous.resting, level, charging, settings.batteryStopPercent, resume)
        mutableStatus.value = Status(resting, level, charging, resume)
        if (resting == previous.resting) {
            // 쉬는 동안에도 잔량·충전 여부는 계속 바뀐다. 알림 문구만 새로 고친다.
            if (resting) notify(app, mutableStatus.value)
            return
        }
        if (resting) rest(app, mutableStatus.value) else wake(app, "배터리 ${level}% 로 회복")
    }

    private fun rest(context: Context, status: Status) {
        BootDiagnostics.record(context, "배터리 절약 대기 시작", "level=${status.level} charging=${status.charging}")
        MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP)
        // 앱은 살려 둔다. 닫아 버리면 충전이 끝났을 때 다시 띄우다 백그라운드 제한에 걸린다.
        context.sendBroadcast(Intent(MainActivity.ACTION_STOP_SLIDESHOW).setPackage(context.packageName))
        notify(context, status)
        // 화면이 가장 많이 먹는다. 끄는 것이 이 기능의 핵심이다.
        // 기기 관리자를 허용하지 않았으면 태블릿 자체 화면 꺼짐 시간을 기다린다.
        ScreenOff.lockNow(context)
    }

    private fun wake(context: Context, reason: String) {
        BootDiagnostics.record(context, "배터리 절약 대기 해제", reason)
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        // 지금이 운영 시간인지 다시 판정해서 복구한다. 밤중에 충전이 끝났다고 켜지면 안 된다.
        BootRecoveryReceiver.schedule(context, "battery-recovered", delayMs = 2_000)
    }

    private fun notify(context: Context, status: Status) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "배터리 부족", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "배터리가 부족해 재생을 멈추고 충전을 기다릴 때 알립니다."
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            30,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("충전기를 꽂아 주세요")
                .setContentText(status.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(status.message))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build(),
        )
    }
}
