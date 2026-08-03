package com.serotonin.imageslider.remote

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class RemoteSlideshowStatus(
    val running: Boolean = false,
    val title: String = "",
    val index: Int = 0,
    val total: Int = 0,
    val paused: Boolean = false,


    val isVideo: Boolean = false,
)

object SlideshowRemoteControl {
    private val mutableStatus = MutableStateFlow(RemoteSlideshowStatus())
    val status = mutableStatus.asStateFlow()
    private val mutableCommands = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val commands = mutableCommands.asSharedFlow()
    fun update(status: RemoteSlideshowStatus) { mutableStatus.value = status }
    fun command(value: String) { mutableCommands.tryEmit(value) }

    /** 슬라이드쇼만 닫고 홈 화면으로 돌아간다. 앱은 살려 둔다. */
    const val EXIT = "exit"
}
