package com.serotonin.imageslider

import android.app.Application
import coil3.SingletonImageLoader
import com.serotonin.imageslider.core.util.SlideshowImageLoader

class SerotoninApplication : Application() {
    val container by lazy { AppContainer(this) }
    override fun onCreate() {
        super.onCreate()
        com.serotonin.imageslider.diagnostics.ErrorLogStore.initialize(this)
        // 사진 캐시를 넉넉히 잡아 첫 장과 전환 지연을 줄인다.
        SingletonImageLoader.setSafe(SlideshowImageLoader)
    }
}
