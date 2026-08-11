package com.serotonin.imageslider.update

import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticVersionTest {
    @Test fun newerMinorVersionWins() {
        assertTrue(SemanticVersion("1.15.0") > SemanticVersion("1.14.1"))
    }

    @Test fun missingPatchIsTreatedAsZero() {
        assertTrue(SemanticVersion("2.0").compareTo(SemanticVersion("2.0.0")) == 0)
    }

    @Test fun stableVersionWinsOverPreRelease() {
        assertTrue(SemanticVersion("1.15.0") > SemanticVersion("1.15.0-beta.2"))
    }

    @Test fun numericPreReleaseIdentifiersCompareNumerically() {
        assertTrue(SemanticVersion("1.15.0-beta.10") > SemanticVersion("1.15.0-beta.2"))
    }
}
