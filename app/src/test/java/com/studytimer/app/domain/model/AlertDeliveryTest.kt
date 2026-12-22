package com.studytimer.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDeliveryTest {
    @Test
    fun foregroundSoundAndVibrationRespectDeviceAndAppSettingsIndependently() {
        val alerts = AlertSettings(completionSound = CompletionSound.CUSTOM)
        assertEquals(ForegroundCue(true, true), alerts.foregroundCue(true, true, true))
        assertEquals(ForegroundCue(false, true), alerts.foregroundCue(true, false, true))
        assertEquals(ForegroundCue(false, false), alerts.foregroundCue(true, false, false))
        assertEquals(ForegroundCue(false, false), alerts.foregroundCue(false, true, true))
        assertEquals(ForegroundCue(true, false), alerts.copy(vibrationEnabled = false).foregroundCue(true, true, true))
        assertEquals(ForegroundCue(false, true),
            alerts.copy(completionSound = CompletionSound.SILENT).foregroundCue(true, true, true))
    }

    @Test
    fun separateStudyBreakAndAutomaticTransitionTones() {
        val alerts = AlertSettings(completionSound = CompletionSound.CUSTOM,
            breakStartSound = BreakSound.CHIME, breakEndSound = BreakSound.BELL)
        assertEquals(CompletionSound.GENTLE_CHIME, alerts.forCue(TimerCue.BREAK_START).completionSound)
        for (phase in TimerPhase.entries) {
            val expected = if (phase.isBreak()) CompletionSound.SOFT_BELL else CompletionSound.CUSTOM
            assertEquals(expected, alerts.forCompletion(phase, false).completionSound)
            assertEquals(expected, alerts.forCompletion(phase, true).completionSound)
        }
        assertEquals(CompletionSound.GENTLE_CHIME, alerts.copy(completionSound = CompletionSound.SILENT)
            .forCompletion(TimerPhase.FOCUS, true).completionSound)
        assertEquals(CompletionSound.CUSTOM, alerts.copy(breakEndSound = BreakSound.DEFAULT)
            .forCue(TimerCue.BREAK_END).completionSound)
    }

    @Test
    fun importedAudioDefaultsOnButRetainsAnExplicitOptOut() {
        assertTrue(studyAudioEnabled("existing", null))
        assertTrue(studyAudioEnabled("existing", true))
        assertFalse(studyAudioEnabled("existing", false))
        assertFalse(studyAudioEnabled(null, true))
        assertFalse(studyAudioEnabled(null, null))
    }
}
