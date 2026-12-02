package com.satish.musicplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.satish.musicplayer.ui.theme.isDarkThemeForTime
import java.time.LocalTime

class ThemeTimeBoundaryTest {

    @Test
    fun `dark theme is active before 6 AM at 05_59`() {
        assertTrue(isDarkThemeForTime(LocalTime.of(5, 59)))
    }

    @Test
    fun `light theme activates at 06_00`() {
        assertFalse(isDarkThemeForTime(LocalTime.of(6, 0)))
    }

    @Test
    fun `light theme stays active through 17_59`() {
        assertFalse(isDarkThemeForTime(LocalTime.of(17, 59)))
    }

    @Test
    fun `dark theme activates at 18_00`() {
        assertTrue(isDarkThemeForTime(LocalTime.of(18, 0)))
    }

    @Test
    fun `dark theme stays active late night at 23_59 and 00_00`() {
        assertTrue(isDarkThemeForTime(LocalTime.of(23, 59)))
        assertTrue(isDarkThemeForTime(LocalTime.of(0, 0)))
    }
}
