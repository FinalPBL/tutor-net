package com.tutornet.app

import com.tutornet.app.core.design.theme.BackgroundLight
import com.tutornet.app.core.design.theme.PrimaryBlue
import com.tutornet.app.core.design.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DesignSystemTest {

    @Test
    fun colorTokens_areValid() {
        assertNotNull(PrimaryBlue)
        assertNotNull(BackgroundLight)
        assertEquals(0xFF1877F2.toLong(), PrimaryBlue.value.toLong() shr 32 or (PrimaryBlue.value.toLong() and 0xFFFFFFFFL))
    }

    @Test
    fun spacingTokens_areCorrect() {
        val spacing = Spacing()
        assertEquals(4, spacing.extraSmall.value.toInt())
        assertEquals(8, spacing.small.value.toInt())
        assertEquals(16, spacing.medium.value.toInt())
        assertEquals(24, spacing.large.value.toInt())
        assertEquals(32, spacing.extraLarge.value.toInt())
    }
}
