package com.serotonin.imageslider.core.util

import com.serotonin.imageslider.domain.model.MediaRecord
import com.serotonin.imageslider.domain.model.PlaybackOrder
import kotlin.random.Random

object PlaylistPlanner {
    fun order(items: List<MediaRecord>, mode: PlaybackOrder, seed: Int = System.currentTimeMillis().toInt()): List<MediaRecord> =
        if (mode == PlaybackOrder.SHUFFLE) items.shuffled(Random(seed)) else items

    fun restoreIndex(items: List<MediaRecord>, uri: String?, fallback: Int = 0): Int {
        if (items.isEmpty()) return 0
        val byUri = items.indexOfFirst { it.uri == uri }
        return if (byUri >= 0) byUri else fallback.coerceIn(0, items.lastIndex)
    }
}
