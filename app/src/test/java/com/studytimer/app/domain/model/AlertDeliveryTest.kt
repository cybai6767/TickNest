package com.studytimer.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDeliveryTest {
    @Test
    fun foregroundCueFillsInWhenNotificationsAreOff() {
        assertTrue(shouldPlayForegroundCue(CompletionSound.GENTLE_CHIME, false, true, true))
        assertFalse(shouldPlayForegroundCue(CompletionSound.GENTLE_CHIME, true, true, true))
    }

    @Test
    fun foregroundCueRespectsSilentSelectionAndPhoneSoundControls() {
        assertFalse(shouldPlayForegroundCue(CompletionSound.GENTLE_CHIME, false, false, true))
        assertFalse(shouldPlayForegroundCue(CompletionSound.GENTLE_CHIME, false, true, false))
        assertFalse(shouldPlayForegroundCue(CompletionSound.SILENT, false, true, true))
    }
}
