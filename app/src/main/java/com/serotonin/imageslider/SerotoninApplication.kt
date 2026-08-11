package com.serotonin.imageslider

import android.app.Application
import coil3.SingletonImageLoader
import com.serotonin.imageslider.core.util.SlideshowImageLoader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SerotoninApplication : Application() {
    val container by lazy { AppContainer(this) }
    override fun onCreate() {
        super.onCreate()
        com.serotonin.imageslider.diagnostics.ErrorLogStore.initialize(this)
        // 사진 캐시를 넉넉히 잡아 첫 장과 전환 지연을 줄인다.
        SingletonImageLoader.setSafe(SlideshowImageLoader)
        // 보관 기간이 지난 휴지통 파일을 치운다. 사진은 용량이 커서 쌓이면 저장 공간을 먹는다.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                val days = container.settingsRepository.settings.first().trashRetentionDays
                com.serotonin.imageslider.media.MediaTrash.purgeExpired(this@SerotoninApplication, days)
            }
        }
    }
}
