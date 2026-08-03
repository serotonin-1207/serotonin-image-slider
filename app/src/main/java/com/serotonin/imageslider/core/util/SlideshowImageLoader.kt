package com.serotonin.imageslider.core.util

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.CachePolicy
import coil3.size.Size
import okio.Path.Companion.toOkioPath

/**
 * 슬라이드쇼용 이미지 로더.
 *
 * 기본 설정만 쓰면 사진 한 장을 볼 때마다 SAF URI 에서 새로 읽고 디코딩해서
 * 첫 장이 늦게 뜨고 넘길 때마다 끊긴다. 메모리·디스크 캐시를 넉넉히 잡고
 * 다음에 나올 사진을 미리 읽어 두어 이 지연을 없앤다.
 */
object SlideshowImageLoader : SingletonImageLoader.Factory {

    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                // 화면에 띄우는 사진은 크므로 가용 메모리의 넉넉한 몫을 준다.
                MemoryCache.Builder().maxSizePercent(context, 0.30).build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory((context as Context).cacheDir.resolve("slideshow_images").toOkioPath())
                    .maxSizeBytes(512L * 1024 * 1024)
                    .build()
            }
            .build()

    /**
     * 다음에 보여 줄 사진들을 미리 읽어 캐시에 넣는다.
     * 화면에 그리지 않으므로 사용자는 알아채지 못하고, 다음 장이 즉시 뜬다.
     */
    fun prefetch(context: Context, uris: List<String>) {
        if (uris.isEmpty()) return
        val loader = SingletonImageLoader.get(context)
        uris.forEach { uri ->
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(Size.ORIGINAL)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build(),
            )
        }
    }
}
