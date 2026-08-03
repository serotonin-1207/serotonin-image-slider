package com.serotonin.imageslider.control

import android.content.Context
import android.content.Intent
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.core.util.ScheduleEvaluator
import com.serotonin.imageslider.service.MusicPlaybackService
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime

/**
 * 재생 모드 전환을 한 곳에서 처리한다.
 * 태블릿 화면과 휴대폰 웹 리모컨이 같은 동작을 하도록 공유한다.
 *
 * 세 가지 모드의 뜻:
 * - [PlaybackMode.RULES] 자동 운영. 설정한 시간표대로 켜지고 꺼진다. 정상 상태다.
 * - [PlaybackMode.FORCE_RUNNING] 수동 재생. 시간표를 무시하고 계속 재생한다.
 * - [PlaybackMode.FORCE_STOPPED] 수동 정지. 시간표를 무시하고 정지한다.
 *
 * 수동 모드는 사용자가 직접 되돌리기 전까지 유지된다.
 * 그래서 화면에서 반드시 안내하고, 현재 모드를 보여 주어야 한다.
 */
object PlaybackModeActions {

    /** 시간표를 무시하고 지금 재생한다. */
    fun forceRun(context: Context) {
        if (!AppOperations.enabled.value) return
        PlaybackModeController.set(context, PlaybackMode.FORCE_RUNNING)
        SlideshowLauncher.launch(context)
        MusicPlaybackService.send(context, MusicPlaybackService.ACTION_PLAY)
    }

    /** 시간표를 무시하고 지금 정지한다. */
    fun forceStop(context: Context) {
        PlaybackModeController.set(context, PlaybackMode.FORCE_STOPPED)
        MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP)
        context.sendBroadcast(Intent(MainActivity.ACTION_STOP_SLIDESHOW).setPackage(context.packageName))
    }

    /**
     * 설정한 시간표대로 자동 운영한다.
     * 지금이 운영 시간 안이면 곧바로 시작하고, 밖이면 정지한 채 다음 시작 시각을 기다린다.
     */
    suspend fun followSchedule(context: Context) {
        PlaybackModeController.set(context, PlaybackMode.RULES)
        val settings = (context.applicationContext as SerotoninApplication).container.settingsRepository.settings.first()
        val now = ZonedDateTime.now()
        val photoActive = settings.operationsEnabled && settings.photoEnabled &&
            ScheduleEvaluator.isActive(now, settings.photoStartTime, settings.photoEndTime, settings.photoBreakSchedule)
        val musicActive = settings.operationsEnabled && settings.musicEnabled &&
            ScheduleEvaluator.isActive(now, settings.musicStartTime, settings.musicEndTime, settings.musicBreakSchedule)
        if (photoActive) SlideshowLauncher.launch(context)
        else context.sendBroadcast(Intent(MainActivity.ACTION_STOP_SLIDESHOW).setPackage(context.packageName))
        MusicPlaybackService.send(context, if (musicActive) MusicPlaybackService.ACTION_PLAY else MusicPlaybackService.ACTION_STOP)
    }
}

/** 화면에 보여 줄 모드 이름과 안내 문구. 태블릿과 웹에서 같은 표현을 쓴다. */
object PlaybackModeCopy {
    const val AUTO_NAME = "자동 운영"
    const val MANUAL_RUN_NAME = "수동 재생"
    const val MANUAL_STOP_NAME = "수동 정지"

    const val AUTO_DESCRIPTION = "설정한 시간표에 따라 자동으로 시작하고 종료합니다."
    const val MANUAL_RUN_DESCRIPTION = "시간표를 무시하고 계속 재생합니다."
    const val MANUAL_STOP_DESCRIPTION = "시간표를 무시하고 정지해 있습니다."

    const val MANUAL_STOP_TITLE = "수동 정지로 전환할까요?"
    const val MANUAL_STOP_MESSAGE =
        "지금 재생을 멈추고 수동 정지 상태가 됩니다.\n\n" +
            "이 상태에서는 설정하신 시작 시각이 되어도 사진과 음악이 자동으로 재생되지 않습니다. " +
            "예약 시간표가 적용되지 않으며, 이 상태는 직접 해제하실 때까지 계속 유지됩니다.\n\n" +
            "다시 시간표대로 운영하시려면 ‘자동 운영으로 전환’을 눌러 주십시오."

    const val MANUAL_RUN_TITLE = "수동 재생으로 전환할까요?"
    const val MANUAL_RUN_MESSAGE =
        "지금 바로 재생을 시작하고 수동 재생 상태가 됩니다.\n\n" +
            "이 상태에서는 설정하신 종료 시각이 지나도 재생이 멈추지 않습니다. " +
            "예약 시간표가 적용되지 않으며, 이 상태는 직접 해제하실 때까지 계속 유지됩니다.\n\n" +
            "다시 시간표대로 운영하시려면 ‘자동 운영으로 전환’을 눌러 주십시오."

    const val AUTO_TITLE = "자동 운영으로 전환합니다"
    const val AUTO_MESSAGE =
        "설정하신 예약 시간표에 따라 자동으로 운영합니다.\n\n" +
            "현재 시각이 운영 시간 안이면 곧바로 재생을 시작하고, " +
            "운영 시간이 아니면 다음 시작 시각까지 기다립니다."
}
