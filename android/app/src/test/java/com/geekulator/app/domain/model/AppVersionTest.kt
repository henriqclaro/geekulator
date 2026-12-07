package com.geekulator.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun appVersionReflectsCentralizedSemVerMetadata() {
        val v = AppVersion.current
        assertTrue(v.major >= 1)
        assertTrue(v.minor >= 0)
        assertTrue(v.patch >= 0)
        assertTrue(v.buildNumber >= 1)
        assertEquals("${v.major}.${v.minor}.${v.patch}", v.versionName)
        assertEquals("v${v.versionName}", v.displayTag)
        assertEquals(
            (v.major * 10000 + v.minor * 100 + v.patch) * 1000 + v.buildNumber,
            v.versionCode,
        )
        assertTrue(v.channel.isNotBlank())
    }
}
