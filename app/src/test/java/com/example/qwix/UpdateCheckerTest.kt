package com.example.qwix

import com.example.qwix.utils.UpdateChecker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun isNewer_comparesNumerically() {
        assertTrue(UpdateChecker.isNewer("v1.1", "1.0"))
        assertTrue(UpdateChecker.isNewer("v1.10", "1.9"))
        assertTrue(UpdateChecker.isNewer("v2.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("v1.0", "1.0"))
        assertFalse(UpdateChecker.isNewer("v1.0.0", "1.0"))
        assertFalse(UpdateChecker.isNewer("v0.9", "1.0"))
    }
}
