package com.serotonin.imageslider.core.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * 무인 액자로 돌리는 데 반드시 필요한 Android 권한 한 벌.
 *
 * 이 앱은 화면이 꺼진 상태에서 예약 시각에 스스로 화면을 켜야 하는데,
 * Android 는 그것을 기본으로 막는다. 아래 네 가지가 모두 있어야 다음이 보장된다.
 *
 * - 예약한 시각에 슬라이드쇼가 켜짐
 * - 휴식이 끝난 뒤 다시 켜짐
 * - 휴대폰에서 원격으로 켜짐
 *
 * **하나라도 빠지면 증상이 "가끔 안 켜진다"로만 나타나 원인을 찾기 어렵다.**
 * 그래서 첫 실행 때 안내 화면을 띄우고, 홈 화면에도 경고를 남긴다.
 *
 * 권한은 사용자가 직접 눌러야만 부여된다. 앱이 대신 켤 수 있는 방법은 없다.
 */
data class RequiredPermission(
    val key: String,
    val title: String,
    /** 왜 필요한지. 어르신도 알 수 있게 증상으로 설명한다. */
    val reason: String,
    /** 허용 화면에서 무엇을 눌러야 하는지. */
    val howTo: String,
    val granted: Boolean,
    /** 눌렀을 때 열 Android 설정 화면. null 이면 [runtimePermission] 으로 직접 물어본다. */
    val settingsIntent: Intent?,
    /**
     * false 면 이것이 없어도 무인 운영은 된다. 해당 기능만 못 쓴다.
     * 안내 화면에서 「꼭 필요한 설정」과 「원하실 때만」으로 나눠 보여 준다.
     */
    val essential: Boolean = true,
    /** 설정 화면이 아니라 앱이 직접 묻는 권한(카메라·위치)일 때 채운다. */
    val runtimePermission: String? = null,
)

object RequiredPermissions {

    const val OVERLAY = "overlay"
    const val FULL_SCREEN = "fullScreen"
    const val EXACT_ALARM = "exactAlarm"
    const val BATTERY = "battery"
    const val SCREEN_OFF = "screenOff"
    const val CAMERA = "camera"
    const val LOCATION = "location"

    fun overlayGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)

    fun fullScreenGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun exactAlarmGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun batteryExempt(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)

    /** 지금 상태를 담은 목록. 아직 안 된 것이 앞에 온다. */
    fun check(context: Context): List<RequiredPermission> {
        val self = Uri.parse("package:${context.packageName}")
        val items = listOf(
            RequiredPermission(
                key = OVERLAY,
                title = "다른 앱 위에 표시",
                reason = "이것이 없으면 화면이 꺼져 있을 때 사진이 저절로 켜지지 않습니다. 가장 중요한 항목입니다.",
                howTo = "목록에서 ‘serotonin Image Slider’를 찾아 스위치를 켜 주세요.",
                granted = overlayGranted(context),
                settingsIntent = if (Build.VERSION.SDK_INT >= 23) {
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self)
                } else null,
            ),
            RequiredPermission(
                key = FULL_SCREEN,
                title = "전체 화면 알림",
                reason = "잠긴 화면 위로 사진을 띄우는 마지막 수단입니다. 위 항목이 막혔을 때 대신 작동합니다.",
                howTo = "‘이 앱에 전체 화면 알림 허용’ 스위치를 켜 주세요.",
                granted = fullScreenGranted(context),
                settingsIntent = if (Build.VERSION.SDK_INT >= 34) {
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self)
                } else null,
            ),
            RequiredPermission(
                key = EXACT_ALARM,
                title = "알람 및 리마인더",
                reason = "정해 둔 시각에 정확히 시작하고 끝내기 위해 필요합니다. 없으면 몇 분씩 늦어집니다.",
                howTo = "‘알람 및 리마인더 설정 허용’ 스위치를 켜 주세요.",
                granted = exactAlarmGranted(context),
                settingsIntent = if (Build.VERSION.SDK_INT >= 31) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self)
                } else null,
            ),
            RequiredPermission(
                key = BATTERY,
                title = "배터리 최적화 제외",
                reason = "이것이 없으면 태블릿이 앱을 재워 버려 예약이 걸러집니다.",
                howTo = "‘허용’을 눌러 주세요.",
                granted = batteryExempt(context),
                // 이 화면은 곧바로 예/아니오 대화상자가 뜬다.
                settingsIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self),
            ),
            RequiredPermission(
                key = SCREEN_OFF,
                title = "화면 즉시 끄기",
                reason = "휴식이 시작되거나 운영 시간이 끝날 때 화면을 곧바로 끕니다. 없으면 태블릿의 화면 꺼짐 시간이 지난 뒤에 꺼집니다.",
                howTo = "‘활성화’를 눌러 주세요. 화면을 끄는 것 외에 다른 일은 하지 않습니다.",
                granted = ScreenOff.available(context),
                settingsIntent = ScreenOff.enableIntent(context),
            ),
            RequiredPermission(
                key = CAMERA,
                title = "전면 카메라",
                reason = "사람이 없을 때 화면을 어둡게 하는 기능에 씁니다. 얼굴 영상은 저장하거나 보내지 않습니다.",
                howTo = "‘허용’을 눌러 주세요.",
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
                settingsIntent = null,
                essential = false,
                runtimePermission = Manifest.permission.CAMERA,
            ),
            RequiredPermission(
                key = LOCATION,
                title = "위치",
                reason = "날씨를 현재 지역으로 자동으로 맞춥니다. 허용하지 않으면 직접 입력한 도시의 날씨를 보여 줍니다.",
                howTo = "‘허용’을 눌러 주세요.",
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
                settingsIntent = null,
                essential = false,
                runtimePermission = Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
        return items.sortedWith(compareByDescending<RequiredPermission> { it.essential }.thenBy { it.granted })
    }

    /** 무인 운영에 꼭 필요한데 아직 안 된 것. 홈 화면 경고는 이것만 센다. */
    fun missing(context: Context): List<RequiredPermission> =
        check(context).filter { it.essential && !it.granted }

    fun allGranted(context: Context): Boolean = missing(context).isEmpty()
}
