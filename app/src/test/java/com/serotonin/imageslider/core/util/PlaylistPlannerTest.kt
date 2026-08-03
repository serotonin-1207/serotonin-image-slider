package com.serotonin.imageslider.core.util

import com.serotonin.imageslider.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class PlaylistPlannerTest {
    private val items = (1L..5L).map { MediaRecord(it, 1, MediaType.PHOTO, "content://photo/$it", "$it.jpg", "image/jpeg", 10, 0) }

    @Test fun sequentialOrderIsStable() = assertEquals(items, PlaylistPlanner.order(items, PlaybackOrder.SEQUENTIAL))

    @Test fun shuffleIsDeterministicForSavedSeed() {
        assertEquals(PlaylistPlanner.order(items, PlaybackOrder.SHUFFLE, 42), PlaylistPlanner.order(items, PlaybackOrder.SHUFFLE, 42))
        assertEquals(items.toSet(), PlaylistPlanner.order(items, PlaybackOrder.SHUFFLE, 42).toSet())
    }

    @Test fun resumeFindsUriAndSafelyFallsBack() {
        assertEquals(3, PlaylistPlanner.restoreIndex(items, "content://photo/4"))
        assertEquals(4, PlaylistPlanner.restoreIndex(items, "content://missing", 99))
    }
}
