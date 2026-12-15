package com.studytimer.app.domain.validation

import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.model.OneSessionOverride
import com.studytimer.app.domain.model.OneSessionStage
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.CountdownPreset
import com.studytimer.app.domain.model.PomodoroPreset
import com.studytimer.app.domain.model.PomodoroTiming
import com.studytimer.app.domain.model.TimerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerPresetValidatorTest {

    private val existingPresets = listOf(
        TimerPreset(
            id = "p-1",
            name = "Deep Work",
            config = TimerConfig(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 20, longBreakInterval = 3),
        )
    )

    @Test
    fun supportsShortOneMinuteDurationsForEmulatorNaturalTransitionQa() {
        val result = TimerPresetValidator.validatePreset(
            rawName = "  Quick QA  ",
            focusMinutesText = "1",
            shortBreakMinutesText = "1",
            longBreakMinutesText = "2",
            longBreakIntervalText = "2",
            customCountdownMinutesText = "1",
            autoStartBreak = true,
            autoStartNextFocus = false,
            existingPresets = existingPresets,
        )
        assertTrue(result is TimerPresetValidationResult.Valid)
        val valid = result as TimerPresetValidationResult.Valid
        assertEquals("Quick QA", valid.normalizedName)
        assertEquals(1, valid.config.focusMinutes)
        assertEquals(1, valid.config.shortBreakMinutes)
        assertEquals(2, valid.config.longBreakMinutes)
        assertEquals(2, valid.config.longBreakInterval)
        assertEquals(1, valid.config.customCountdownMinutes)
        assertTrue(valid.config.autoStartBreak)
    }

    @Test
    fun rejectsBlankReservedDuplicateAndOutOfRangeValuesWithInlineErrors() {
        val blankName = TimerPresetValidator.validatePreset(
            rawName = "   ",
            focusMinutesText = "25",
            shortBreakMinutesText = "5",
            longBreakMinutesText = "15",
            longBreakIntervalText = "4",
            customCountdownMinutesText = "30",
            autoStartBreak = false,
            autoStartNextFocus = false,
            existingPresets = existingPresets,
        ) as TimerPresetValidationResult.Invalid
        assertNotNull(blankName.nameError)

        val reserved = TimerPresetValidator.validatePreset(
            rawName = "default",
            focusMinutesText = "25",
            shortBreakMinutesText = "5",
            longBreakMinutesText = "15",
            longBreakIntervalText = "4",
            customCountdownMinutesText = "30",
            autoStartBreak = false,
            autoStartNextFocus = false,
            existingPresets = existingPresets,
        ) as TimerPresetValidationResult.Invalid
        assertNotNull(reserved.nameError)

        val dup = TimerPresetValidator.validatePreset(
            rawName = "deep work",
            focusMinutesText = "25",
            shortBreakMinutesText = "5",
            longBreakMinutesText = "15",
            longBreakIntervalText = "4",
            customCountdownMinutesText = "30",
            autoStartBreak = false,
            autoStartNextFocus = false,
            existingPresets = existingPresets,
        ) as TimerPresetValidationResult.Invalid
        assertNotNull(dup.nameError)

        val outOfRange = TimerPresetValidator.validateConfig(
            focusMinutesText = "0",
            shortBreakMinutesText = "61",
            longBreakMinutesText = "91",
            longBreakIntervalText = "1",
            customCountdownMinutesText = "241",
            autoStartBreak = false,
            autoStartNextFocus = false,
        ) as TimerConfigValidationResult.Invalid
        assertNotNull(outOfRange.focusError)
        assertNotNull(outOfRange.shortBreakError)
        assertNotNull(outOfRange.longBreakError)
        assertNotNull(outOfRange.intervalError)
        assertNotNull(outOfRange.countdownError)

        // Editing own preset allows case-only rename
        val selfRename = TimerPresetValidator.validatePreset(
            rawName = "DEEP WORK",
            focusMinutesText = "45",
            shortBreakMinutesText = "10",
            longBreakMinutesText = "20",
            longBreakIntervalText = "3",
            customCountdownMinutesText = "45",
            autoStartBreak = false,
            autoStartNextFocus = false,
            existingPresets = existingPresets,
            excludePresetId = "p-1",
        )
        assertTrue(selfRename is TimerPresetValidationResult.Valid)
    }

    @Test
    fun codecRoundTripsSpecialCharactersAndHandlesCorruptInputSafely() {
        val original = listOf(
            TimerPreset(
                id = "id-1",
                name = "Exam\tPrep \\ Sprint",
                config = TimerConfig(
                    focusMinutes = 1,
                    shortBreakMinutes = 1,
                    longBreakMinutes = 3,
                    longBreakInterval = 2,
                    customCountdownMinutes = 10,
                    autoStartBreak = true,
                    autoStartNextFocus = true,
                ),
            ),
            TimerPreset(
                id = "id-2",
                name = "Classic Plus",
                config = TimerConfig(focusMinutes = 30, shortBreakMinutes = 5, longBreakMinutes = 15, longBreakInterval = 4),
            ),
        )

        val encoded = TimerPresetCodec.encode(original)
        val decoded = TimerPresetCodec.decode(encoded)
        assertEquals(original, decoded)

        assertTrue(TimerPresetCodec.decode(null).isEmpty())
        assertTrue(TimerPresetCodec.decode("").isEmpty())
        assertTrue(TimerPresetCodec.decode("corrupt-header\nbad").isEmpty())
    }

    @Test
    fun preferencesSnapshotRetainsBaseConfigWhenSwitchingFromOrDeletingPreset() {
        val customBase = TimerConfig(focusMinutes = 20, shortBreakMinutes = 4, longBreakMinutes = 12, longBreakInterval = 3)
        val preset = PomodoroPreset(
            id = "p-1",
            name = "Deep Work",
            timing = PomodoroTiming(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 20, longBreakInterval = 3),
        )

        val withPresetActive = TimerPreferencesSnapshot(
            baseConfig = customBase,
            pomodoroPresets = listOf(preset),
            activePomodoroPresetId = preset.id,
        )
        assertEquals(50L * 60_000L, withPresetActive.effectivePolicy.focusDurationMs)

        // Switching back to Default (activePomodoroPresetId = null) restores untouched customBase
        val switchedToDefault = withPresetActive.copy(activePomodoroPresetId = null)
        assertEquals(20L * 60_000L, switchedToDefault.effectivePolicy.focusDurationMs)

        // Deleting the active preset also falls back cleanly to untouched customBase
        val afterPresetDeleted = withPresetActive.copy(pomodoroPresets = emptyList())
        assertEquals(20L * 60_000L, afterPresetDeleted.effectivePolicy.focusDurationMs)
    }

    @Test
    fun oneSessionOverrideChangesEffectiveConfigWithoutMutatingBaseOrSavedPreset() {
        val savedPreset = PomodoroPreset(
            id = "deep",
            name = "Deep Work",
            timing = PomodoroTiming(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 20, longBreakInterval = 3),
        )
        val snapshot = TimerPreferencesSnapshot(
            baseConfig = TimerConfig.CLASSIC_DEFAULT,
            pomodoroPresets = listOf(savedPreset),
            activePomodoroPresetId = "deep",
        )
        val oneSession = TimerConfig(
            focusMinutes = 40,
            shortBreakMinutes = 5,
            longBreakMinutes = 15,
            longBreakInterval = 4,
            customCountdownMinutes = 18,
        )
        val withOverride = snapshot.withOneSessionOverride(
            OneSessionOverride(mode = TimerMode.POMODORO, config = oneSession, stage = OneSessionStage.ARMED)
        )
        assertEquals(40, withOverride.effectiveConfigFor(TimerMode.POMODORO).focusMinutes)
        // Countdown mode is unaffected by a Pomodoro-scoped override!
        assertEquals(30, withOverride.effectiveConfigFor(TimerMode.CUSTOM_COUNTDOWN).customCountdownMinutes)
        assertEquals(true, withOverride.hasOneSessionOverrideFor(TimerMode.POMODORO))
        assertEquals(false, withOverride.hasOneSessionOverrideFor(TimerMode.CUSTOM_COUNTDOWN))
        // Base config and saved preset remain completely untouched
        assertEquals(25, withOverride.baseConfig.focusMinutes)
        assertEquals(50, withOverride.pomodoroPresets.single().timing.focusMinutes)
        assertEquals("deep", withOverride.activePomodoroPresetId)

        // Clearing override restores the saved preset cleanly
        val cleared = withOverride.withOneSessionOverride(null)
        assertEquals(false, cleared.hasOneSessionOverride)
        assertEquals(50, cleared.effectiveConfigFor(TimerMode.POMODORO).focusMinutes)
    }

    @Test
    fun oneSessionOverrideCodecRoundTripsAcrossProcessDeathAndRejectsCorruptValues() {
        val original = OneSessionOverride(
            mode = TimerMode.POMODORO,
            stage = OneSessionStage.FOCUS_RUNNING,
            config = TimerConfig(
                focusMinutes = 50,
                shortBreakMinutes = 10,
                longBreakMinutes = 20,
                longBreakInterval = 3,
                customCountdownMinutes = 30,
                autoStartBreak = true,
                autoStartNextFocus = false,
            ),
        )
        val encoded = OneSessionOverrideCodec.encode(original)
        assertEquals(original, OneSessionOverrideCodec.decode(encoded))
        assertEquals(null, OneSessionOverrideCodec.decode(null))
        assertEquals(null, OneSessionOverrideCodec.decode(""))
        assertEquals(null, OneSessionOverrideCodec.decode("corrupt|data"))
        assertEquals(null, OneSessionOverrideCodec.decode("v1|STOPWATCH|ARMED|25|5|15|4|30|0|0"))
    }

    @Test
    fun legacyMixedV1PresetMaterializesIntoBothPomodoroAndCountdownAndPreservesActiveSelection() {
        val legacyMixed = listOf(
            TimerPreset(
                id = "mix-1",
                name = "Deep Work",
                config = TimerConfig(
                    focusMinutes = 50,
                    shortBreakMinutes = 10,
                    longBreakMinutes = 20,
                    longBreakInterval = 3,
                    customCountdownMinutes = 45,
                    autoStartBreak = true,
                    autoStartNextFocus = false,
                ),
            )
        )
        val rawLegacy = TimerPresetCodec.encode(legacyMixed)

        val resolved = PresetSplitResolver.resolve(
            baseConfig = TimerConfig.CLASSIC_DEFAULT,
            splitMigrated = false,
            rawPomodoroPresets = null,
            rawActivePomodoroId = null,
            rawCountdownPresets = null,
            rawActiveCountdownId = null,
            rawLegacyPresets = rawLegacy,
            rawLegacyActiveId = "mix-1",
            oneSessionOverride = null,
            globalAutoStartBreak = null,
            globalAutoStartNextFocus = null,
        )

        // Pomodoro half materialized & active
        assertEquals(1, resolved.pomodoroPresets.size)
        assertEquals("mix-1", resolved.activePomodoroPresetId)
        assertEquals(PomodoroTiming(50, 10, 20, 3), resolved.savedPomodoroTiming)
        assertEquals(50L * 60_000L, resolved.savedPolicy.focusDurationMs)
        assertEquals(10L * 60_000L, resolved.savedPolicy.shortBreakDurationMs)

        // Countdown half materialized & active
        assertEquals(1, resolved.countdownPresets.size)
        assertEquals("mix-1", resolved.activeCountdownPresetId)
        assertEquals(45, resolved.savedCountdownMinutes)
        assertEquals(45L * 60_000L, resolved.savedPolicy.customCountdownDurationMs)

        // Legacy auto-start preference preserved before global switch is touched
        assertTrue(resolved.effectiveAutoStartBreak)
        assertEquals(false, resolved.effectiveAutoStartNextFocus)
    }

    @Test
    fun separatePomodoroAndCountdownCollectionsStayIndependentAndSharePomodoroBreak() {
        val pomoA = PomodoroPreset(id = "p-a", name = "Sprint", timing = PomodoroTiming(40, 8, 16, 3))
        val cdA = CountdownPreset(id = "c-a", name = "Sprint", minutes = 55) // same name allowed in other mode!
        val cdB = CountdownPreset(id = "c-b", name = "Quick", minutes = 12)

        val snapshot = TimerPreferencesSnapshot(
            baseConfig = TimerConfig(focusMinutes = 25, shortBreakMinutes = 5, longBreakMinutes = 15, longBreakInterval = 4, customCountdownMinutes = 30),
            pomodoroPresets = listOf(pomoA),
            activePomodoroPresetId = pomoA.id,
            countdownPresets = listOf(cdA, cdB),
            activeCountdownPresetId = cdB.id,
            globalAutoStartBreak = true,
            globalAutoStartNextFocus = false,
        )

        // Active Countdown preset (12m) does NOT alter Pomodoro (40/8/16 every 3),
        // and Countdown's shared short break uses saved Pomodoro short break (8m)!
        assertEquals(40, snapshot.savedConfig.focusMinutes)
        assertEquals(8, snapshot.savedConfig.shortBreakMinutes)
        assertEquals(12, snapshot.savedConfig.customCountdownMinutes)
        assertEquals(8L * 60_000L, snapshot.effectivePolicyFor(TimerMode.CUSTOM_COUNTDOWN).shortBreakDurationMs)
        assertEquals(12L * 60_000L, snapshot.effectivePolicyFor(TimerMode.CUSTOM_COUNTDOWN).customCountdownDurationMs)

        // Switching Countdown back to Default (null) leaves Pomodoro preset active & untouched!
        val cdDefault = snapshot.copy(activeCountdownPresetId = null)
        assertEquals("p-a", cdDefault.activePomodoroPresetId)
        assertEquals(40, cdDefault.savedConfig.focusMinutes)
        assertEquals(30, cdDefault.savedConfig.customCountdownMinutes)

        // Deleting Pomodoro preset leaves Countdown active preset (12m) untouched!
        val pomoDeleted = snapshot.copy(pomodoroPresets = emptyList(), activePomodoroPresetId = null)
        assertEquals(25, pomoDeleted.savedConfig.focusMinutes)
        assertEquals(5, pomoDeleted.savedConfig.shortBreakMinutes)
        assertEquals("c-b", pomoDeleted.activeCountdownPresetId)
        assertEquals(12, pomoDeleted.savedConfig.customCountdownMinutes)
    }

    @Test
    fun modeSpecificValidatorsAndSplitCodecsRoundTripAndEnforceModeScopedUniqueness() {
        val existingPomo = listOf(PomodoroPreset("p1", "Sprint", PomodoroTiming(45, 9, 18, 4)))
        val existingCd = listOf(CountdownPreset("c1", "Sprint", 20))

        // Duplicate name within same mode rejected
        assertNotNull(
            (TimerPresetValidator.validatePomodoroPreset("sprint", "25", "5", "15", "4", existingPomo) as PomodoroPresetValidationResult.Invalid).nameError
        )
        assertNotNull(
            (TimerPresetValidator.validateCountdownPreset("sprint", "30", existingCd) as CountdownPresetValidationResult.Invalid).nameError
        )

        // Same name in the OTHER mode is valid!
        val validCd = TimerPresetValidator.validateCountdownPreset("Deep Focus", "45", existingCd) as CountdownPresetValidationResult.Valid
        assertEquals("Deep Focus", validCd.normalizedName)
        assertEquals(45, validCd.minutes)

        val validPomo = TimerPresetValidator.validatePomodoroPreset("Deep Focus", "50", "10", "20", "3", existingPomo) as PomodoroPresetValidationResult.Valid
        assertEquals(PomodoroTiming(50, 10, 20, 3), validPomo.timing)

        // Codecs round-trip with escaped characters & handle corrupt inputs safely
        val encodedPomo = PomodoroPresetCodec.encode(existingPomo)
        assertEquals(existingPomo, PomodoroPresetCodec.decode(encodedPomo))
        assertTrue(PomodoroPresetCodec.decode("bad").isEmpty())

        val encodedCd = CountdownPresetCodec.encode(existingCd)
        assertEquals(existingCd, CountdownPresetCodec.decode(encodedCd))
        assertTrue(CountdownPresetCodec.decode("bad").isEmpty())
    }
}
