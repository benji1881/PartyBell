package com.benji.partybell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun higherVersionIsNewer() {
        assertTrue(Updater.newer("0.1.37", "0.1.36"))
        assertTrue(Updater.newer("0.1.100", "0.1.99"))
        assertTrue(Updater.newer("0.2", "0.1.99"))
        assertTrue(Updater.newer("0.1.1", "0.1"))
    }

    @Test
    fun sameOrLowerVersionIsNotNewer() {
        assertFalse(Updater.newer("0.1.36", "0.1.36"))
        assertFalse(Updater.newer("0.1", "0.1.0"))
        assertFalse(Updater.newer("0.1.9", "0.1.10"))
        assertFalse(Updater.newer("", "0.1.36"))
    }
}
