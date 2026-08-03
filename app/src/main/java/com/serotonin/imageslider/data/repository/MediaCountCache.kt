package com.serotonin.imageslider.data.repository

import android.content.Context
import com.serotonin.imageslider.domain.model.MediaType

/**
 * 마지막으로 센 사진·음악 개수를 기억한다.
 *
 * 폴더 스캔은 사진이 많을수록 오래 걸리는데, 홈 화면은 그동안 `미디어 확인 중…`만
 * 보여 주고 있었다. 지난번 개수를 먼저 띄우고 실제 스캔은 뒤에서 돌게 하면
 * 화면이 곧바로 채워진다.
 *
 * 앱 설정(DataStore)에 넣지 않는다. 설정이 바뀌면 미디어 목록 흐름이 다시 도는데,
 * 개수를 거기에 저장하면 스스로를 다시 부르는 셈이 된다.
 */
object MediaCountCache {
    private const val PREFS = "media_counts"

    private fun key(type: MediaType) = "count_${type.name}"
    private fun folderKey(type: MediaType) = "folders_${type.name}"

    fun lastCount(context: Context, type: MediaType): Int? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(key(type), -1).takeIf { it >= 0 }

    fun lastFolderCount(context: Context, type: MediaType): Int? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(folderKey(type), -1).takeIf { it >= 0 }

    fun save(context: Context, type: MediaType, itemCount: Int, folderCount: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(key(type), itemCount)
            .putInt(folderKey(type), folderCount)
            .apply()
    }
}
