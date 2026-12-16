package com.studytimer.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationAccessTest {
    @Test
    fun firstStartAsksOnlyWhenPermissionIsMissing() {
        assertEquals(NotificationAction.ASK, notificationAction(true, false, false, explicit = false))
        assertEquals(NotificationAction.NONE, notificationAction(false, false, false, explicit = false))
    }

    @Test
    fun subsequentStartsRespectDenialEvenWhenAndroidAllowsAnotherRequest() {
        assertEquals(NotificationAction.NONE, notificationAction(true, true, true, explicit = false))
        assertEquals(NotificationAction.NONE, notificationAction(true, true, false, explicit = false))
    }

    @Test
    fun explicitTapRetriesWhenPossibleAndOtherwiseOpensSystemSettings() {
        assertEquals(NotificationAction.ASK, notificationAction(true, true, true, explicit = true))
        assertEquals(NotificationAction.OPEN_SETTINGS, notificationAction(true, true, false, explicit = true))
        assertEquals(NotificationAction.OPEN_SETTINGS, notificationAction(false, true, false, explicit = true))
    }
}
