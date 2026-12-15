package com.studytimer.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertModelsTest {

    @Test
    fun defaultsPreserveSlice1DefaultChannelIdAndBehavior() {
        val defaults = AlertSettings()
        assertEquals(CompletionSound.SYSTEM_DEFAULT, defaults.completionSound)
        assertTrue(defaults.vibrationEnabled)

        val spec = AlertChannelResolver.resolve(defaults)
        assertEquals("timer_completions", spec.channelId)
        assertEquals(CompletionSound.SYSTEM_DEFAULT, spec.sound)
        assertTrue(spec.vibrationEnabled)
        assertTrue(spec.highPriority)
    }

    @Test
    fun allBuiltInSoundAndVibrationCombinationsMapToUniqueStableChannelIds() {
        val builtIns = listOf(
            CompletionSound.SYSTEM_DEFAULT,
            CompletionSound.GENTLE_CHIME,
            CompletionSound.SOFT_BELL,
            CompletionSound.SILENT,
        )
        val seenIds = mutableSetOf<String>()
        for (sound in builtIns) {
            for (vib in listOf(true, false)) {
                val spec = AlertChannelResolver.resolve(AlertSettings(sound, vib))
                assertTrue("Duplicate channelId: ${spec.channelId}", seenIds.add(spec.channelId))
                assertEquals(sound, spec.sound)
                assertEquals(vib, spec.vibrationEnabled)
                val expectedHigh = sound != CompletionSound.SILENT || vib
                assertEquals(expectedHigh, spec.highPriority)
            }
        }
        assertEquals(builtIns.size * 2, seenIds.size)
        // Verify exact legacy channel IDs are preserved untouched
        assertEquals("timer_completions", AlertChannelResolver.resolve(AlertSettings(CompletionSound.SYSTEM_DEFAULT, true)).channelId)
        assertEquals("timer_completions_default_novib", AlertChannelResolver.resolve(AlertSettings(CompletionSound.SYSTEM_DEFAULT, false)).channelId)
        assertEquals("timer_completions_chime_vib", AlertChannelResolver.resolve(AlertSettings(CompletionSound.GENTLE_CHIME, true)).channelId)
        assertEquals("timer_completions_bell_vib", AlertChannelResolver.resolve(AlertSettings(CompletionSound.SOFT_BELL, true)).channelId)
        assertEquals("timer_completions_silent_novib", AlertChannelResolver.resolve(AlertSettings(CompletionSound.SILENT, false)).channelId)
    }

    @Test
    fun customSoundResolvesToVersionedChannelIdsAndFallsBackSafelyWhenMissing() {
        val withFileVib = AlertSettings(
            completionSound = CompletionSound.CUSTOM,
            vibrationEnabled = true,
            customSoundFileName = "custom_alert_v3.mp3",
            customSoundDisplayName = "Soft Harp.mp3",
            customSoundRevision = 3L,
        )
        val specVib = AlertChannelResolver.resolve(withFileVib)
        assertEquals("timer_completions_custom_v3_vib", specVib.channelId)
        assertEquals(CompletionSound.CUSTOM, specVib.sound)
        assertTrue(specVib.vibrationEnabled)
        assertTrue(specVib.highPriority)

        val specNoVib = AlertChannelResolver.resolve(withFileVib.copy(vibrationEnabled = false))
        assertEquals("timer_completions_custom_v3_novib", specNoVib.channelId)
        assertEquals(CompletionSound.CUSTOM, specNoVib.sound)
        assertFalse(specNoVib.vibrationEnabled)
        assertTrue(specNoVib.highPriority)

        // Missing file or rev 0 falls back safely to SYSTEM_DEFAULT so visual notifications never break
        val missing = AlertSettings(
            completionSound = CompletionSound.CUSTOM,
            vibrationEnabled = true,
            customSoundFileName = null,
            customSoundRevision = 0L,
        )
        val fallback = AlertChannelResolver.resolve(missing)
        assertEquals("timer_completions", fallback.channelId)
        assertEquals(CompletionSound.SYSTEM_DEFAULT, fallback.sound)
    }

    @Test
    fun silentWithoutVibrationStaysVisualAndSilentWhileSilentWithVibrationRemainsHighPriority() {
        val visualSilent = AlertChannelResolver.resolve(
            AlertSettings(completionSound = CompletionSound.SILENT, vibrationEnabled = false)
        )
        assertFalse(visualSilent.highPriority)
        assertFalse(visualSilent.vibrationEnabled)
        assertEquals(CompletionSound.SILENT, visualSilent.sound)

        val silentVibrate = AlertChannelResolver.resolve(
            AlertSettings(completionSound = CompletionSound.SILENT, vibrationEnabled = true)
        )
        assertTrue(silentVibrate.highPriority)
        assertTrue(silentVibrate.vibrationEnabled)
        assertEquals(CompletionSound.SILENT, silentVibrate.sound)
    }

    @Test
    fun storedSoundParsingSupportsCustomAndFallsBackSafelyToSystemDefault() {
        assertEquals(CompletionSound.GENTLE_CHIME, CompletionSound.fromStored("gentle_chime"))
        assertEquals(CompletionSound.SOFT_BELL, CompletionSound.fromStored("SOFT_BELL"))
        assertEquals(CompletionSound.CUSTOM, CompletionSound.fromStored("custom"))
        assertEquals(CompletionSound.SILENT, CompletionSound.fromStored("silent"))
        assertEquals(CompletionSound.SYSTEM_DEFAULT, CompletionSound.fromStored(null))
        assertEquals(CompletionSound.SYSTEM_DEFAULT, CompletionSound.fromStored("unknown_tone"))
    }

    @Test
    fun bundledSoundUrisUseStableResourceNamesNotNumericIds() {
        val pkg = "com.studytimer.app"
        assertEquals(
            "android.resource://com.studytimer.app/raw/chime_gentle",
            AlertChannelResolver.bundledSoundUriString(pkg, CompletionSound.GENTLE_CHIME),
        )
        assertEquals(
            "android.resource://com.studytimer.app/raw/bell_soft",
            AlertChannelResolver.bundledSoundUriString(pkg, CompletionSound.SOFT_BELL),
        )
        assertEquals(null, AlertChannelResolver.bundledSoundUriString(pkg, CompletionSound.SYSTEM_DEFAULT))
        assertEquals(null, AlertChannelResolver.bundledSoundUriString(pkg, CompletionSound.CUSTOM))
        assertEquals(null, AlertChannelResolver.bundledSoundUriString(pkg, CompletionSound.SILENT))
    }
}
