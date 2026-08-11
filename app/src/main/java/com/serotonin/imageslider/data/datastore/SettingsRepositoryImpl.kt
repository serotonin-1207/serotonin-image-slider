package com.serotonin.imageslider.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.serotonin.imageslider.domain.model.*
import com.serotonin.imageslider.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(name = "app_settings")

class SettingsRepositoryImpl(private val context: Context) : SettingsRepository {
    private object Keys {
        val operationsEnabled = booleanPreferencesKey("operations_enabled")
        val photoEnabled = booleanPreferencesKey("photo_enabled")
        val musicEnabled = booleanPreferencesKey("music_enabled")
        val photoStart = stringPreferencesKey("photo_start")
        val photoEnd = stringPreferencesKey("photo_end")
        val musicStart = stringPreferencesKey("music_start")
        val musicEnd = stringPreferencesKey("music_end")
        val photoOrder = stringPreferencesKey("photo_order")
        val musicOrder = stringPreferencesKey("music_order")
        val photoResume = stringPreferencesKey("photo_resume")
        val musicResume = stringPreferencesKey("music_resume")
        val interval = intPreferencesKey("photo_interval")
        val repeatMode = stringPreferencesKey("music_repeat_mode")
        val musicVolume = intPreferencesKey("music_volume_percent")
        val showNowPlaying = booleanPreferencesKey("show_now_playing")
        val showPhotoProgress = booleanPreferencesKey("show_photo_progress")
        val transitionType = stringPreferencesKey("transition_type")
        val transitionDuration = longPreferencesKey("transition_duration")
        val fadeIn = longPreferencesKey("fade_in")
        val fadeOut = longPreferencesKey("fade_out")
        val autoStart = booleanPreferencesKey("auto_start")
        val landscape = booleanPreferencesKey("landscape")
        val immersive = booleanPreferencesKey("immersive")


        val hidden = stringSetPreferencesKey("hidden_media_uris")


        val kenBurns = booleanPreferencesKey("ken_burns")
        // v2 uses the requested video-priority behavior as the default, without inheriting the old muted default.
        val videoSound = booleanPreferencesKey("video_audio_priority_v2")
        val videoVolume = intPreferencesKey("video_volume_percent")
        // Album mode v2 defaults to an always-visible screen instead of inheriting the old black overlay.
        val screenProtection = booleanPreferencesKey("screen_protection_album_v2")
        val dimMinutes = intPreferencesKey("dim_minutes")
        val blackMinutes = intPreferencesKey("black_minutes")
        val activePreset = stringPreferencesKey("active_preset")
        val photoDisplayMode = stringPreferencesKey("photo_display_mode")
        val showDateTime = booleanPreferencesKey("show_date_time")
        val showPhotoDate = booleanPreferencesKey("show_photo_date")
        val showLocation = booleanPreferencesKey("show_location")
        val overlayMessage = stringPreferencesKey("overlay_message")
        val personDetection = booleanPreferencesKey("person_detection")
        val personAbsenceMinutes = intPreferencesKey("person_absence_minutes")
        val showCalendar = booleanPreferencesKey("show_calendar")
        val calendarScale = intPreferencesKey("calendar_scale")
        val overlayTextSize = intPreferencesKey("overlay_text_size")
        val preferPhotoGps = booleanPreferencesKey("prefer_photo_gps")
        val errorReportEmail = stringPreferencesKey("error_report_email")
        val calendarOffsetX = floatPreferencesKey("calendar_offset_x")
        val calendarOffsetY = floatPreferencesKey("calendar_offset_y")
        val showWeather = booleanPreferencesKey("show_weather")
        val weatherCity = stringPreferencesKey("weather_city")
        val weatherScale = intPreferencesKey("weather_scale")
        val weatherUseDeviceLocation = booleanPreferencesKey("weather_use_device_location")
        val photoBreakSchedule = stringPreferencesKey("photo_break_schedule")
        val musicBreakSchedule = stringPreferencesKey("music_break_schedule")
        val showYearsAgoToday = booleanPreferencesKey("show_years_ago_today")
        val yearsAgoTodayBoost = booleanPreferencesKey("years_ago_today_boost")
        val showFamilyAges = booleanPreferencesKey("show_family_ages")
        val familyMembers = stringPreferencesKey("family_members")
        val showBirthdayGreeting = booleanPreferencesKey("show_birthday_greeting")
        val screenOffOnBreak = booleanPreferencesKey("screen_off_on_break")
        val preventDeepSleep = booleanPreferencesKey("prevent_deep_sleep")
        val musicVolumeSchedule = stringPreferencesKey("music_volume_schedule")
        val batterySaver = booleanPreferencesKey("battery_saver_enabled")
        val batteryStop = intPreferencesKey("battery_stop_percent")
        val batteryResume = intPreferencesKey("battery_resume_percent")
        val trashRetentionDays = intPreferencesKey("trash_retention_days")
    }

    override val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { p ->
            AppSettings(
                operationsEnabled = p[Keys.operationsEnabled] ?: true,
                photoEnabled = p[Keys.photoEnabled] ?: true,
                musicEnabled = p[Keys.musicEnabled] ?: true,
                photoStartTime = p[Keys.photoStart] ?: "07:00",
                photoEndTime = p[Keys.photoEnd] ?: "22:00",
                musicStartTime = p[Keys.musicStart] ?: "07:00",
                musicEndTime = p[Keys.musicEnd] ?: "22:00",
                photoOrder = enumOrDefault(p[Keys.photoOrder], PlaybackOrder.SHUFFLE),
                musicOrder = enumOrDefault(p[Keys.musicOrder], PlaybackOrder.SHUFFLE),
                photoResumeMode = enumOrDefault(p[Keys.photoResume], ResumeMode.RESUME),
                musicResumeMode = enumOrDefault(p[Keys.musicResume], ResumeMode.RESUME),
                photoIntervalSeconds = p[Keys.interval] ?: 7,
                transitionType = p[Keys.transitionType] ?: "GLOW_OUT",
                transitionDurationMs = p[Keys.transitionDuration] ?: 1_400,
                musicRepeatMode = enumOrDefault(p[Keys.repeatMode], RepeatMode.ALL),
                musicVolumePercent = (p[Keys.musicVolume] ?: 71).coerceIn(0, 100),
                showNowPlaying = p[Keys.showNowPlaying] ?: true,
                showPhotoProgress = p[Keys.showPhotoProgress] ?: true,
                fadeInDurationMs = p[Keys.fadeIn] ?: 1_200,
                fadeOutDurationMs = p[Keys.fadeOut] ?: 1_200,
                autoStartOnBoot = p[Keys.autoStart] ?: true,
                landscapeOrientation = p[Keys.landscape] ?: true,
                immersiveMode = p[Keys.immersive] ?: true,


                hiddenMediaUris = p[Keys.hidden] ?: emptySet(),


                kenBurnsEnabled = p[Keys.kenBurns] ?: true,
                videoSoundEnabled = p[Keys.videoSound] ?: false,
                videoVolumePercent = (p[Keys.videoVolume] ?: 65).coerceIn(0, 100),
                screenProtectionEnabled = p[Keys.screenProtection] ?: false,
                dimAfterMinutes = (p[Keys.dimMinutes] ?: 10).coerceIn(1, 120),
                blackAfterMinutes = (p[Keys.blackMinutes] ?: 30).coerceIn(2, 240),
                activePreset = p[Keys.activePreset] ?: "사용자 설정",
                photoDisplayMode = enumOrDefault(p[Keys.photoDisplayMode], PhotoDisplayMode.FIT_BLUR),
                showDateTime = p[Keys.showDateTime] ?: true,
                showPhotoDate = p[Keys.showPhotoDate] ?: true,
                showLocation = p[Keys.showLocation] ?: true,
                overlayMessage = p[Keys.overlayMessage].orEmpty(),
                personDetectionEnabled = p[Keys.personDetection] ?: true,
                personAbsenceMinutes = (p[Keys.personAbsenceMinutes] ?: 30).coerceIn(1, 120),
                showCalendar = p[Keys.showCalendar] ?: true,
                calendarScalePercent = (p[Keys.calendarScale] ?: 120).coerceIn(50, 200),
                overlayTextSizePercent = (p[Keys.overlayTextSize] ?: 100).coerceIn(70, 160),
                preferPhotoGps = p[Keys.preferPhotoGps] ?: true,
                errorReportEmail = p[Keys.errorReportEmail] ?: "serotonin.1207@gmail.com",
                calendarOffsetX = (p[Keys.calendarOffsetX] ?: 42.5f).coerceIn(-1800f, 300f),
                calendarOffsetY = (p[Keys.calendarOffsetY] ?: -79f).coerceIn(-700f, 700f),
                showWeather = p[Keys.showWeather] ?: true,
                weatherCity = p[Keys.weatherCity] ?: "서울",
                weatherScalePercent = (p[Keys.weatherScale] ?: 150).coerceIn(70, 300),
                weatherUseDeviceLocation = p[Keys.weatherUseDeviceLocation] ?: true,
                photoBreakSchedule = p[Keys.photoBreakSchedule].orEmpty(),
                musicBreakSchedule = p[Keys.musicBreakSchedule].orEmpty(),
                showYearsAgoToday = p[Keys.showYearsAgoToday] ?: false,
                yearsAgoTodayBoost = p[Keys.yearsAgoTodayBoost] ?: true,
                showFamilyAges = p[Keys.showFamilyAges] ?: false,
                familyMembers = p[Keys.familyMembers].orEmpty(),
                showBirthdayGreeting = p[Keys.showBirthdayGreeting] ?: true,
                screenOffOnBreak = p[Keys.screenOffOnBreak] ?: true,
                preventDeepSleep = p[Keys.preventDeepSleep] ?: true,
                musicVolumeSchedule = p[Keys.musicVolumeSchedule].orEmpty(),
                batterySaverEnabled = p[Keys.batterySaver] ?: true,
                batteryStopPercent = (p[Keys.batteryStop] ?: 15).coerceIn(5, 90),
                batteryResumePercent = (p[Keys.batteryResume] ?: 40).coerceIn(10, 100),
                trashRetentionDays = (p[Keys.trashRetentionDays] ?: 30).coerceIn(1, 365),
            )
        }

    override suspend fun update(settings: AppSettings) {
        context.settingsDataStore.edit { p ->
            p[Keys.operationsEnabled] = settings.operationsEnabled
            p[Keys.photoEnabled] = settings.photoEnabled
            p[Keys.musicEnabled] = settings.musicEnabled
            p[Keys.photoStart] = settings.photoStartTime
            p[Keys.photoEnd] = settings.photoEndTime
            p[Keys.musicStart] = settings.musicStartTime
            p[Keys.musicEnd] = settings.musicEndTime
            p[Keys.photoOrder] = settings.photoOrder.name
            p[Keys.musicOrder] = settings.musicOrder.name
            p[Keys.photoResume] = settings.photoResumeMode.name
            p[Keys.musicResume] = settings.musicResumeMode.name
            p[Keys.interval] = settings.photoIntervalSeconds.coerceIn(3, 600)
            p[Keys.transitionType] = settings.transitionType
            p[Keys.transitionDuration] = settings.transitionDurationMs
            p[Keys.repeatMode] = settings.musicRepeatMode.name
            p[Keys.musicVolume] = settings.musicVolumePercent.coerceIn(0, 100)
            p[Keys.showNowPlaying] = settings.showNowPlaying
            p[Keys.showPhotoProgress] = settings.showPhotoProgress
            p[Keys.fadeIn] = settings.fadeInDurationMs
            p[Keys.fadeOut] = settings.fadeOutDurationMs
            p[Keys.autoStart] = settings.autoStartOnBoot
            p[Keys.landscape] = settings.landscapeOrientation
            p[Keys.immersive] = settings.immersiveMode


            p[Keys.hidden] = settings.hiddenMediaUris


            p[Keys.kenBurns] = settings.kenBurnsEnabled
            p[Keys.videoSound] = settings.videoSoundEnabled
            p[Keys.videoVolume] = settings.videoVolumePercent.coerceIn(0, 100)
            p[Keys.screenProtection] = settings.screenProtectionEnabled
            p[Keys.dimMinutes] = settings.dimAfterMinutes.coerceIn(1, 120)
            p[Keys.blackMinutes] = settings.blackAfterMinutes.coerceAtLeast(settings.dimAfterMinutes + 1).coerceAtMost(240)
            p[Keys.activePreset] = settings.activePreset
            p[Keys.photoDisplayMode] = settings.photoDisplayMode.name
            p[Keys.showDateTime] = settings.showDateTime
            p[Keys.showPhotoDate] = settings.showPhotoDate
            p[Keys.showLocation] = settings.showLocation
            p[Keys.overlayMessage] = settings.overlayMessage.take(120)
            p[Keys.personDetection] = settings.personDetectionEnabled
            p[Keys.personAbsenceMinutes] = settings.personAbsenceMinutes.coerceIn(1, 120)
            p[Keys.showCalendar] = settings.showCalendar
            p[Keys.calendarScale] = settings.calendarScalePercent.coerceIn(50, 200)
            p[Keys.overlayTextSize] = settings.overlayTextSizePercent.coerceIn(70, 160)
            p[Keys.preferPhotoGps] = settings.preferPhotoGps
            p[Keys.errorReportEmail] = settings.errorReportEmail.trim().take(160)
            p[Keys.calendarOffsetX] = settings.calendarOffsetX.coerceIn(-1800f, 300f)
            p[Keys.calendarOffsetY] = settings.calendarOffsetY.coerceIn(-700f, 700f)
            p[Keys.showWeather] = settings.showWeather
            p[Keys.weatherCity] = settings.weatherCity.take(60)
            p[Keys.weatherScale] = settings.weatherScalePercent.coerceIn(70, 300)
            p[Keys.weatherUseDeviceLocation] = settings.weatherUseDeviceLocation
            p[Keys.photoBreakSchedule] = settings.photoBreakSchedule.take(240)
            p[Keys.musicBreakSchedule] = settings.musicBreakSchedule.take(240)
            p[Keys.showYearsAgoToday] = settings.showYearsAgoToday
            p[Keys.yearsAgoTodayBoost] = settings.yearsAgoTodayBoost
            p[Keys.showFamilyAges] = settings.showFamilyAges
            p[Keys.familyMembers] = settings.familyMembers.take(480)
            p[Keys.showBirthdayGreeting] = settings.showBirthdayGreeting
            p[Keys.screenOffOnBreak] = settings.screenOffOnBreak
            p[Keys.preventDeepSleep] = settings.preventDeepSleep
            p[Keys.musicVolumeSchedule] = settings.musicVolumeSchedule.take(240)
            p[Keys.batterySaver] = settings.batterySaverEnabled
            p[Keys.batteryStop] = settings.batteryStopPercent.coerceIn(5, 90)
            p[Keys.batteryResume] = com.serotonin.imageslider.core.util.BatteryGuard
                .normalizeResume(settings.batteryStopPercent.coerceIn(5, 90), settings.batteryResumePercent)
            p[Keys.trashRetentionDays] = settings.trashRetentionDays.coerceIn(1, 365)
        }
        com.serotonin.imageslider.backup.AutomaticSettingsBackup.schedule(context, settings)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String?, default: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
}
