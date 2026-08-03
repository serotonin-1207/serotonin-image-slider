package com.serotonin.imageslider.core.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VideoPlaybackIssue(val fileName: String, val error: String, val occurredAt: Long)

object VideoPlaybackDiagnostics {
    private val mutableLastIssue = MutableStateFlow<VideoPlaybackIssue?>(null)
    val lastIssue: StateFlow<VideoPlaybackIssue?> = mutableLastIssue.asStateFlow()
    fun record(fileName: String, error: androidx.media3.common.PlaybackException) {
        mutableLastIssue.value = VideoPlaybackIssue(fileName, error.errorCodeName, System.currentTimeMillis())
        com.serotonin.imageslider.diagnostics.ErrorLogStore.record("영상 재생 실패", "파일=$fileName\n오류=${error.errorCodeName}", error)
    }
}
