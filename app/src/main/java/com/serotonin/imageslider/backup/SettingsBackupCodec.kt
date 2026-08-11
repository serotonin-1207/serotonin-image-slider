package com.serotonin.imageslider.backup

import com.serotonin.imageslider.domain.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

object SettingsBackupCodec {
    fun encode(s: AppSettings): String = JSONObject().apply {
        put("format", "serotonin-settings")
        put("version", 1)
        put("createdAt", Instant.now().toString())
        put("settings", JSONObject().apply {
            put("photoEnabled", s.photoEnabled); put("musicEnabled", s.musicEnabled)
            put("photoStartTime", s.photoStartTime); put("photoEndTime", s.photoEndTime)
            put("musicStartTime", s.musicStartTime); put("musicEndTime", s.musicEndTime)
            put("photoOrder", s.photoOrder.name); put("musicOrder", s.musicOrder.name)
            put("photoResumeMode", s.photoResumeMode.name); put("musicResumeMode", s.musicResumeMode.name)
            put("photoIntervalSeconds", s.photoIntervalSeconds); put("transitionType", s.transitionType)
            put("transitionDurationMs", s.transitionDurationMs); put("musicRepeatMode", s.musicRepeatMode.name)
            put("musicVolumePercent", s.musicVolumePercent); put("showNowPlaying", s.showNowPlaying)
            put("showPhotoProgress", s.showPhotoProgress); put("fadeInDurationMs", s.fadeInDurationMs)
            put("fadeOutDurationMs", s.fadeOutDurationMs); put("autoStartOnBoot", s.autoStartOnBoot)
            put("landscapeOrientation", s.landscapeOrientation); put("immersiveMode", s.immersiveMode)
            put("hiddenMediaUris", JSONArray(s.hiddenMediaUris.toList()))
            put("kenBurnsEnabled", s.kenBurnsEnabled)
            put("videoSoundEnabled", s.videoSoundEnabled); put("videoVolumePercent", s.videoVolumePercent)
            put("screenProtectionEnabled", s.screenProtectionEnabled)
            put("dimAfterMinutes", s.dimAfterMinutes); put("blackAfterMinutes", s.blackAfterMinutes)
            put("activePreset", s.activePreset); put("photoDisplayMode", s.photoDisplayMode.name)
            put("showDateTime", s.showDateTime); put("showPhotoDate", s.showPhotoDate)
            put("showLocation", s.showLocation); put("overlayMessage", s.overlayMessage)
            put("personDetectionEnabled", s.personDetectionEnabled); put("personAbsenceMinutes", s.personAbsenceMinutes)
            put("showCalendar", s.showCalendar); put("calendarScalePercent", s.calendarScalePercent)
            put("overlayTextSizePercent", s.overlayTextSizePercent); put("preferPhotoGps", s.preferPhotoGps)
            put("errorReportEmail", s.errorReportEmail)
            put("calendarOffsetX", s.calendarOffsetX.toDouble()); put("calendarOffsetY", s.calendarOffsetY.toDouble())
            put("showWeather", s.showWeather); put("weatherCity", s.weatherCity)
            put("weatherScalePercent", s.weatherScalePercent)
            put("weatherUseDeviceLocation", s.weatherUseDeviceLocation)
            put("photoBreakSchedule", s.photoBreakSchedule); put("musicBreakSchedule", s.musicBreakSchedule)
            // 새 설정을 추가하면 여기와 decode 양쪽에 반드시 함께 넣는다.
            // 빠뜨리면 백업 파일에 담기지 않아 복원할 때 조용히 사라진다.
            put("showYearsAgoToday", s.showYearsAgoToday); put("yearsAgoTodayBoost", s.yearsAgoTodayBoost)
            put("showFamilyAges", s.showFamilyAges); put("familyMembers", s.familyMembers)
            put("showBirthdayGreeting", s.showBirthdayGreeting)
            put("screenOffOnBreak", s.screenOffOnBreak)
            put("preventDeepSleep", s.preventDeepSleep)
            put("musicVolumeSchedule", s.musicVolumeSchedule)
            put("batterySaverEnabled", s.batterySaverEnabled)
            put("batteryStopPercent", s.batteryStopPercent)
            put("batteryResumePercent", s.batteryResumePercent)
            put("trashRetentionDays", s.trashRetentionDays)
        })
    }.toString(2)

    fun decode(text: String, current: AppSettings): AppSettings {
        val root = JSONObject(text)
        require(root.optString("format") == "serotonin-settings") { "세로토닌 설정 백업 파일이 아닙니다." }
        val j = root.getJSONObject("settings")
        fun set(name: String) = j.optJSONArray(name)?.let { a -> buildSet { for (i in 0 until a.length()) add(a.optString(i)) } } ?: emptySet()
        fun <T : Enum<T>> enum(name: String, default: T): T = default.declaringJavaClass.enumConstants
            ?.firstOrNull { it.name == j.optString(name, default.name) } ?: default
        return current.copy(
            photoEnabled = j.optBoolean("photoEnabled", current.photoEnabled), musicEnabled = j.optBoolean("musicEnabled", current.musicEnabled),
            photoStartTime = j.optString("photoStartTime", current.photoStartTime), photoEndTime = j.optString("photoEndTime", current.photoEndTime),
            musicStartTime = j.optString("musicStartTime", current.musicStartTime), musicEndTime = j.optString("musicEndTime", current.musicEndTime),
            photoOrder = enum("photoOrder", current.photoOrder), musicOrder = enum("musicOrder", current.musicOrder),
            photoResumeMode = enum("photoResumeMode", current.photoResumeMode), musicResumeMode = enum("musicResumeMode", current.musicResumeMode),
            photoIntervalSeconds = j.optInt("photoIntervalSeconds", current.photoIntervalSeconds), transitionType = j.optString("transitionType", current.transitionType),
            transitionDurationMs = j.optLong("transitionDurationMs", current.transitionDurationMs), musicRepeatMode = enum("musicRepeatMode", current.musicRepeatMode),
            musicVolumePercent = j.optInt("musicVolumePercent", current.musicVolumePercent), showNowPlaying = j.optBoolean("showNowPlaying", current.showNowPlaying),
            showPhotoProgress = j.optBoolean("showPhotoProgress", current.showPhotoProgress), fadeInDurationMs = j.optLong("fadeInDurationMs", current.fadeInDurationMs),
            fadeOutDurationMs = j.optLong("fadeOutDurationMs", current.fadeOutDurationMs), autoStartOnBoot = j.optBoolean("autoStartOnBoot", current.autoStartOnBoot),
            landscapeOrientation = j.optBoolean("landscapeOrientation", current.landscapeOrientation), immersiveMode = j.optBoolean("immersiveMode", current.immersiveMode),
            hiddenMediaUris = set("hiddenMediaUris"),
            kenBurnsEnabled = j.optBoolean("kenBurnsEnabled", current.kenBurnsEnabled), videoSoundEnabled = j.optBoolean("videoSoundEnabled", current.videoSoundEnabled),
            videoVolumePercent = j.optInt("videoVolumePercent", current.videoVolumePercent).coerceIn(0, 100),
            screenProtectionEnabled = j.optBoolean("screenProtectionEnabled", false), dimAfterMinutes = j.optInt("dimAfterMinutes", current.dimAfterMinutes),
            blackAfterMinutes = j.optInt("blackAfterMinutes", current.blackAfterMinutes), activePreset = j.optString("activePreset", current.activePreset),
            photoDisplayMode = enum("photoDisplayMode", current.photoDisplayMode), showDateTime = j.optBoolean("showDateTime", current.showDateTime),
            showPhotoDate = j.optBoolean("showPhotoDate", current.showPhotoDate), showLocation = j.optBoolean("showLocation", current.showLocation),
            overlayMessage = j.optString("overlayMessage", current.overlayMessage),
            personDetectionEnabled = j.optBoolean("personDetectionEnabled", current.personDetectionEnabled),
            personAbsenceMinutes = j.optInt("personAbsenceMinutes", current.personAbsenceMinutes).coerceIn(1, 120),
            showCalendar = j.optBoolean("showCalendar", current.showCalendar),
            calendarScalePercent = j.optInt("calendarScalePercent", current.calendarScalePercent).coerceIn(50, 200),
            overlayTextSizePercent = j.optInt("overlayTextSizePercent", current.overlayTextSizePercent).coerceIn(70, 160),
            preferPhotoGps = j.optBoolean("preferPhotoGps", current.preferPhotoGps),
            errorReportEmail = j.optString("errorReportEmail", current.errorReportEmail),
            calendarOffsetX = j.optDouble("calendarOffsetX", current.calendarOffsetX.toDouble()).toFloat(),
            calendarOffsetY = j.optDouble("calendarOffsetY", current.calendarOffsetY.toDouble()).toFloat(),
            showWeather = j.optBoolean("showWeather", current.showWeather),
            weatherCity = j.optString("weatherCity", current.weatherCity).take(60),
            weatherScalePercent = j.optInt("weatherScalePercent", current.weatherScalePercent).coerceIn(70, 300),
            weatherUseDeviceLocation = j.optBoolean("weatherUseDeviceLocation", current.weatherUseDeviceLocation),
            photoBreakSchedule = j.optString("photoBreakSchedule", current.photoBreakSchedule).take(240),
            musicBreakSchedule = j.optString("musicBreakSchedule", current.musicBreakSchedule).take(240),
            showYearsAgoToday = j.optBoolean("showYearsAgoToday", current.showYearsAgoToday),
            yearsAgoTodayBoost = j.optBoolean("yearsAgoTodayBoost", current.yearsAgoTodayBoost),
            showFamilyAges = j.optBoolean("showFamilyAges", current.showFamilyAges),
            familyMembers = j.optString("familyMembers", current.familyMembers).take(480),
            showBirthdayGreeting = j.optBoolean("showBirthdayGreeting", current.showBirthdayGreeting),
            screenOffOnBreak = j.optBoolean("screenOffOnBreak", current.screenOffOnBreak),
            preventDeepSleep = j.optBoolean("preventDeepSleep", current.preventDeepSleep),
            musicVolumeSchedule = j.optString("musicVolumeSchedule", current.musicVolumeSchedule).take(240),
            batterySaverEnabled = j.optBoolean("batterySaverEnabled", current.batterySaverEnabled),
            batteryStopPercent = j.optInt("batteryStopPercent", current.batteryStopPercent).coerceIn(5, 90),
            batteryResumePercent = j.optInt("batteryResumePercent", current.batteryResumePercent).coerceIn(10, 100),
            trashRetentionDays = j.optInt("trashRetentionDays", current.trashRetentionDays).coerceIn(1, 365),
        )
    }
}
