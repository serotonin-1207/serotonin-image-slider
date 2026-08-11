package com.serotonin.imageslider.domain.model

enum class MediaType { PHOTO, MUSIC }
enum class StorageType { INTERNAL, SD_CARD, USB, OTHER }
enum class FolderStatus { AVAILABLE, DISCONNECTED, PERMISSION_REQUIRED, NOT_FOUND, READ_ERROR }
enum class PlaybackOrder { SEQUENTIAL, SHUFFLE }
enum class ResumeMode { RESUME, START_OVER }
enum class RepeatMode { ALL, ONE, NONE }
enum class PhotoDisplayMode { FIT_BLUR, FIT_BLACK, FILL_CROP }

data class StorageFolder(
    val id: Long = 0,
    val type: MediaType,
    val displayName: String,
    val treeUri: String,
    val storageType: StorageType,
    val enabled: Boolean = true,
    val includeSubfolders: Boolean = true,
    val status: FolderStatus = FolderStatus.AVAILABLE,
    val itemCount: Int = 0,
    val lastScannedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class MediaRecord(
    val id: Long,
    val folderId: Long,
    val mediaType: MediaType,
    val uri: String,
    val displayName: String,
    val mimeType: String?,
    val size: Long,
    val modifiedAt: Long,


    val hidden: Boolean = false,
)

data class PlaybackState(
    val mediaType: MediaType,
    val currentUri: String? = null,
    val currentIndex: Int = 0,
    val positionMs: Long = 0,
    val shuffleEnabled: Boolean = true,
    val shuffleOrder: String = "",
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val resumeMode: ResumeMode = ResumeMode.RESUME,
    val paused: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class ScheduleRule(
    val id: Long = 0,
    val mediaType: MediaType,
    val enabled: Boolean = true,
    val daysOfWeek: String = "1,2,3,4,5,6,7",
    val startTime: String = "06:00",
    val endTime: String = "21:00",
    val sortOrder: Int = 0,
)

data class AppSettings(
    val operationsEnabled: Boolean = true,
    val photoEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val photoStartTime: String = "07:00",
    val photoEndTime: String = "22:00",
    val musicStartTime: String = "07:00",
    val musicEndTime: String = "22:00",
    val photoOrder: PlaybackOrder = PlaybackOrder.SHUFFLE,
    val musicOrder: PlaybackOrder = PlaybackOrder.SHUFFLE,
    val photoResumeMode: ResumeMode = ResumeMode.RESUME,
    val musicResumeMode: ResumeMode = ResumeMode.RESUME,
    val photoIntervalSeconds: Int = 7,
    val transitionType: String = "GLOW_OUT",
    val transitionDurationMs: Long = 1_400,
    val musicRepeatMode: RepeatMode = RepeatMode.ALL,
    val musicVolumePercent: Int = 71,
    val showNowPlaying: Boolean = true,
    val showPhotoProgress: Boolean = true,
    val fadeInDurationMs: Long = 1_200,
    val fadeOutDurationMs: Long = 1_200,
    val autoStartOnBoot: Boolean = true,
    val landscapeOrientation: Boolean = true,
    val immersiveMode: Boolean = true,


    val hiddenMediaUris: Set<String> = emptySet(),


    val kenBurnsEnabled: Boolean = true,
    val videoSoundEnabled: Boolean = false,
    val videoVolumePercent: Int = 65,
    val screenProtectionEnabled: Boolean = false,
    val dimAfterMinutes: Int = 10,
    val blackAfterMinutes: Int = 30,
    val activePreset: String = "사용자 설정",
    val photoDisplayMode: PhotoDisplayMode = PhotoDisplayMode.FIT_BLUR,
    val showDateTime: Boolean = true,
    val showPhotoDate: Boolean = true,
    val showLocation: Boolean = true,
    val overlayMessage: String = "",
    val personDetectionEnabled: Boolean = true,
    val personAbsenceMinutes: Int = 30,
    val showCalendar: Boolean = true,
    val calendarScalePercent: Int = 120,
    val overlayTextSizePercent: Int = 100,
    val preferPhotoGps: Boolean = true,
    val errorReportEmail: String = "serotonin.1207@gmail.com",
    val calendarOffsetX: Float = 42.5f,
    val calendarOffsetY: Float = -79f,
    val showWeather: Boolean = true,
    val weatherCity: String = "서울",
    val weatherScalePercent: Int = 150,
    val weatherUseDeviceLocation: Boolean = true,
    val photoBreakSchedule: String = "",
    val musicBreakSchedule: String = "",
    /** 휴식이 시작되거나 운영 시간이 끝나면 화면을 즉시 끈다. 기기 관리자 허용이 있어야 즉시 꺼진다. */
    val screenOffOnBreak: Boolean = true,
    /**
     * 운영 시간이 끝나도 태블릿을 깊은 절전에 들어가지 않게 한다.
     * 화면은 꺼지고 소리도 나지 않으며, CPU 만 깨어 있다.
     * 절전에 들었다 나오는 순간에 나는 커널 패닉을 피하려는 목적이다.
     */
    val preventDeepSleep: Boolean = true,
    /** 오늘과 월·일이 같은 사진에 `3년 전 오늘` 을 촬영 날짜 옆에 붙인다. */
    val showYearsAgoToday: Boolean = false,
    /** 「몇 년 전 오늘」 사진을 재생목록 사이사이에 끼워 더 자주 보이게 한다. */
    val yearsAgoTodayBoost: Boolean = true,
    /**
     * 시간대별 음악 크기. `HH:mm-HH:mm=NN` 을 `;` 로 이은 문자열이며 `VolumeSchedule` 이 읽는다.
     * 걸리는 구간이 없으면 [musicVolumePercent] 를 쓴다.
     */
    val musicVolumeSchedule: String = "",
    /** 배터리가 바닥나기 전에 스스로 멈추고 충전을 기다린다. */
    val batterySaverEnabled: Boolean = true,
    val batteryStopPercent: Int = 15,
    /** 되돌아오는 값은 멈추는 값보다 높아야 한다. `BatteryGuard.normalizeResume` 이 보정한다. */
    val batteryResumePercent: Int = 40,
    /** 휴지통 보관 기간(일). 지나면 자동으로 완전히 지운다. */
    val trashRetentionDays: Int = 30,
    val showFamilyAges: Boolean = false,
    /** `이름|yyyy-MM-dd` 항목을 `;`로 이어 붙인 문자열. FamilyAges 로 인코딩·디코딩한다. */
    val familyMembers: String = "",
    val showBirthdayGreeting: Boolean = true,
)
