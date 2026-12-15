package com.studytimer.app.i18n

import com.studytimer.app.domain.export.BackupParseResult
import com.studytimer.app.domain.export.ZamanBackupCodec
import com.studytimer.app.domain.export.ZamanBackupPayload
import com.studytimer.app.domain.goals.DailyStudyTargetCalculator
import com.studytimer.app.domain.goals.DailyTargetValidationResult
import com.studytimer.app.domain.model.AlertChannelResolver
import com.studytimer.app.domain.model.AlertSettings
import com.studytimer.app.domain.model.AppearanceSettings
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.domain.stats.StatsRange
import com.studytimer.app.domain.stats.StudyStatisticsCalculator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class LanguageTest {
    private val previous = Language.current
    private val now = Instant.parse("2026-12-15T10:00:00Z").toEpochMilli()

    @After
    fun resetLanguage() {
        Language.current = previous
    }

    @Test
    fun labelsAndDatesFollowLanguageChangesInTheSameProcess() {
        fun today() = StudyStatisticsCalculator.calculate(
            emptyList(), emptyList(), StatsRange.TODAY, now, ZoneOffset.UTC,
        ).rangeDateLabel

        Language.current = Language.ENGLISH
        val english = today()
        assertTrue(english.contains("Dec"))
        Language.current = Language.CHINESE
        assertTrue(today().contains("2026年12月15日"))
        assertEquals("本周", StatsRange.THIS_WEEK.labelFor(StatsPeriodMode.CALENDAR))
        assertEquals("近 7 天", StatsRange.THIS_WEEK.labelFor(StatsPeriodMode.ROLLING))
        val invalid = DailyStudyTargetCalculator.validateTargetMinutes("1", "60")
        assertTrue((invalid as DailyTargetValidationResult.Invalid).message.contains("分钟"))
        Language.current = Language.ENGLISH
        assertEquals(english, today())
        assertEquals("This week", StatsRange.THIS_WEEK.label)
    }

    @Test
    fun localizedNotificationLabelsPreserveChannelIdentity() {
        Language.current = Language.ENGLISH
        val english = AlertChannelResolver.resolve(AlertSettings())
        Language.current = Language.CHINESE
        val chinese = AlertChannelResolver.resolve(AlertSettings())
        assertEquals(english.channelId, chinese.channelId)
        assertEquals("计时结束", chinese.name)
    }

    @Test
    fun backupCanBeReadAcrossLanguagesWithoutTranslatingItsKeys() {
        val data = ZamanBackupPayload(
            subjects = emptyList(), sessions = emptyList(), goals = emptyList(),
            preferences = TimerPreferencesSnapshot(), appearance = AppearanceSettings(),
            alerts = AlertSettings(), lastSelectedSubjectId = null,
        )
        Language.current = Language.ENGLISH
        val json = ZamanBackupCodec.encode(data, now).jsonContent
        Language.current = Language.CHINESE
        assertEquals(json, ZamanBackupCodec.encode(data, now).jsonContent)
        assertTrue(ZamanBackupCodec.parseAndValidate(json) is BackupParseResult.Valid)
        val error = ZamanBackupCodec.parseAndValidate("") as BackupParseResult.Invalid
        assertEquals("备份文件为空。", error.message)
    }
}
