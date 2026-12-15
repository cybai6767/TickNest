// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.validation

import com.studytimer.app.domain.model.CountdownPreset
import com.studytimer.app.domain.model.OneSessionOverride
import com.studytimer.app.domain.model.OneSessionStage
import com.studytimer.app.domain.model.PomodoroPreset
import com.studytimer.app.domain.model.PomodoroTiming
import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.model.TimerPreset
import com.studytimer.app.i18n.localized

sealed interface TimerConfigValidationResult {
    data class Valid(val config: TimerConfig) : TimerConfigValidationResult

    data class Invalid(
        val focusError: String? = null,
        val shortBreakError: String? = null,
        val longBreakError: String? = null,
        val intervalError: String? = null,
        val countdownError: String? = null,
    ) : TimerConfigValidationResult
}

sealed interface TimerPresetValidationResult {
    data class Valid(
        val normalizedName: String,
        val config: TimerConfig,
    ) : TimerPresetValidationResult

    data class Invalid(
        val nameError: String? = null,
        val focusError: String? = null,
        val shortBreakError: String? = null,
        val longBreakError: String? = null,
        val intervalError: String? = null,
        val countdownError: String? = null,
    ) : TimerPresetValidationResult
}

sealed interface PomodoroPresetValidationResult {
    data class Valid(
        val normalizedName: String,
        val timing: PomodoroTiming,
    ) : PomodoroPresetValidationResult

    data class Invalid(
        val nameError: String? = null,
        val focusError: String? = null,
        val shortBreakError: String? = null,
        val longBreakError: String? = null,
        val intervalError: String? = null,
    ) : PomodoroPresetValidationResult
}

sealed interface CountdownPresetValidationResult {
    data class Valid(
        val normalizedName: String,
        val minutes: Int,
    ) : CountdownPresetValidationResult

    data class Invalid(
        val nameError: String? = null,
        val countdownError: String? = null,
    ) : CountdownPresetValidationResult
}

object TimerPresetValidator {
    const val MAX_PRESET_NAME_LENGTH = 40
    const val RESERVED_DEFAULT_NAME = "Default"

    const val MIN_FOCUS_MINUTES = 1
    const val MAX_FOCUS_MINUTES = 180
    const val MIN_SHORT_BREAK_MINUTES = 1
    const val MAX_SHORT_BREAK_MINUTES = 60
    const val MIN_LONG_BREAK_MINUTES = 1
    const val MAX_LONG_BREAK_MINUTES = 90
    const val MIN_LONG_BREAK_INTERVAL = 2
    const val MAX_LONG_BREAK_INTERVAL = 10
    const val MIN_COUNTDOWN_MINUTES = 1
    const val MAX_COUNTDOWN_MINUTES = 240

    fun validateConfig(
        focusMinutesText: String,
        shortBreakMinutesText: String,
        longBreakMinutesText: String,
        longBreakIntervalText: String,
        customCountdownMinutesText: String,
        autoStartBreak: Boolean,
        autoStartNextFocus: Boolean,
    ): TimerConfigValidationResult {
        val (focus, focusErr) = parseBoundedInt(
            focusMinutesText,
            MIN_FOCUS_MINUTES,
            MAX_FOCUS_MINUTES,
            localized("Focus duration", "专注时长"),
            localized("min", "分钟"),
        )
        val (shortBreak, shortBreakErr) = parseBoundedInt(
            shortBreakMinutesText,
            MIN_SHORT_BREAK_MINUTES,
            MAX_SHORT_BREAK_MINUTES,
            localized("Short break", "短休息"),
            localized("min", "分钟"),
        )
        val (longBreak, longBreakErr) = parseBoundedInt(
            longBreakMinutesText,
            MIN_LONG_BREAK_MINUTES,
            MAX_LONG_BREAK_MINUTES,
            localized("Long break", "长休息"),
            localized("min", "分钟"),
        )
        val (interval, intervalErr) = parseBoundedInt(
            longBreakIntervalText,
            MIN_LONG_BREAK_INTERVAL,
            MAX_LONG_BREAK_INTERVAL,
            localized("Long-break interval", "长休息间隔"),
            localized("sessions", "轮"),
        )
        val (countdown, countdownErr) = parseBoundedInt(
            customCountdownMinutesText,
            MIN_COUNTDOWN_MINUTES,
            MAX_COUNTDOWN_MINUTES,
            localized("Countdown duration", "倒计时时长"),
            localized("min", "分钟"),
        )

        if (
            focusErr != null ||
            shortBreakErr != null ||
            longBreakErr != null ||
            intervalErr != null ||
            countdownErr != null ||
            focus == null ||
            shortBreak == null ||
            longBreak == null ||
            interval == null ||
            countdown == null
        ) {
            return TimerConfigValidationResult.Invalid(
                focusError = focusErr,
                shortBreakError = shortBreakErr,
                longBreakError = longBreakErr,
                intervalError = intervalErr,
                countdownError = countdownErr,
            )
        }

        return TimerConfigValidationResult.Valid(
            TimerConfig(
                focusMinutes = focus,
                shortBreakMinutes = shortBreak,
                longBreakMinutes = longBreak,
                longBreakInterval = interval,
                customCountdownMinutes = countdown,
                autoStartBreak = autoStartBreak,
                autoStartNextFocus = autoStartNextFocus,
            )
        )
    }

    fun validatePreset(
        rawName: String,
        focusMinutesText: String,
        shortBreakMinutesText: String,
        longBreakMinutesText: String,
        longBreakIntervalText: String,
        customCountdownMinutesText: String,
        autoStartBreak: Boolean,
        autoStartNextFocus: Boolean,
        existingPresets: List<TimerPreset>,
        excludePresetId: String? = null,
    ): TimerPresetValidationResult {
        val nameError = validatePresetName(
            rawName = rawName,
            existingIdNames = existingPresets.map { it.id to it.name },
            excludePresetId = excludePresetId,
        )

        val configResult = validateConfig(
            focusMinutesText = focusMinutesText,
            shortBreakMinutesText = shortBreakMinutesText,
            longBreakMinutesText = longBreakMinutesText,
            longBreakIntervalText = longBreakIntervalText,
            customCountdownMinutesText = customCountdownMinutesText,
            autoStartBreak = autoStartBreak,
            autoStartNextFocus = autoStartNextFocus,
        )

        if (nameError != null || configResult is TimerConfigValidationResult.Invalid) {
            val inv = configResult as? TimerConfigValidationResult.Invalid
            return TimerPresetValidationResult.Invalid(
                nameError = nameError,
                focusError = inv?.focusError,
                shortBreakError = inv?.shortBreakError,
                longBreakError = inv?.longBreakError,
                intervalError = inv?.intervalError,
                countdownError = inv?.countdownError,
            )
        }

        val validConfig = (configResult as TimerConfigValidationResult.Valid).config
        return TimerPresetValidationResult.Valid(
            normalizedName = rawName.trim(),
            config = validConfig,
        )
    }

    fun validatePomodoroPreset(
        rawName: String,
        focusMinutesText: String,
        shortBreakMinutesText: String,
        longBreakMinutesText: String,
        longBreakIntervalText: String,
        existingPresets: List<PomodoroPreset>,
        excludePresetId: String? = null,
    ): PomodoroPresetValidationResult {
        val nameError = validatePresetName(
            rawName = rawName,
            existingIdNames = existingPresets.map { it.id to it.name },
            excludePresetId = excludePresetId,
        )
        val (focus, focusErr) = parseBoundedInt(focusMinutesText, MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES, localized("Focus duration", "专注时长"), localized("min", "分钟"))
        val (shortBreak, shortErr) = parseBoundedInt(shortBreakMinutesText, MIN_SHORT_BREAK_MINUTES, MAX_SHORT_BREAK_MINUTES, localized("Short break", "短休息"), localized("min", "分钟"))
        val (longBreak, longErr) = parseBoundedInt(longBreakMinutesText, MIN_LONG_BREAK_MINUTES, MAX_LONG_BREAK_MINUTES, localized("Long break", "长休息"), localized("min", "分钟"))
        val (interval, intervalErr) = parseBoundedInt(longBreakIntervalText, MIN_LONG_BREAK_INTERVAL, MAX_LONG_BREAK_INTERVAL, localized("Long-break interval", "长休息间隔"), localized("sessions", "轮"))

        if (nameError != null || focusErr != null || shortErr != null || longErr != null || intervalErr != null ||
            focus == null || shortBreak == null || longBreak == null || interval == null
        ) {
            return PomodoroPresetValidationResult.Invalid(
                nameError = nameError,
                focusError = focusErr,
                shortBreakError = shortErr,
                longBreakError = longErr,
                intervalError = intervalErr,
            )
        }

        return PomodoroPresetValidationResult.Valid(
            normalizedName = rawName.trim(),
            timing = PomodoroTiming(
                focusMinutes = focus,
                shortBreakMinutes = shortBreak,
                longBreakMinutes = longBreak,
                longBreakInterval = interval,
            ),
        )
    }

    fun validateCountdownPreset(
        rawName: String,
        countdownMinutesText: String,
        existingPresets: List<CountdownPreset>,
        excludePresetId: String? = null,
    ): CountdownPresetValidationResult {
        val nameError = validatePresetName(
            rawName = rawName,
            existingIdNames = existingPresets.map { it.id to it.name },
            excludePresetId = excludePresetId,
        )
        val (minutes, minutesErr) = parseBoundedInt(
            countdownMinutesText,
            MIN_COUNTDOWN_MINUTES,
            MAX_COUNTDOWN_MINUTES,
            localized("Countdown duration", "倒计时时长"),
            localized("min", "分钟"),
        )
        if (nameError != null || minutesErr != null || minutes == null) {
            return CountdownPresetValidationResult.Invalid(
                nameError = nameError,
                countdownError = minutesErr,
            )
        }
        return CountdownPresetValidationResult.Valid(
            normalizedName = rawName.trim(),
            minutes = minutes,
        )
    }

    private fun validatePresetName(
        rawName: String,
        existingIdNames: List<Pair<String, String>>,
        excludePresetId: String?,
    ): String? {
        val trimmedName = rawName.trim()
        return when {
            trimmedName.isEmpty() -> localized("Preset name cannot be empty.", "预设名称不能为空。")
            trimmedName.length > MAX_PRESET_NAME_LENGTH ->
                localized("Preset name must be $MAX_PRESET_NAME_LENGTH characters or fewer.", "预设名称最多 ${MAX_PRESET_NAME_LENGTH} 个字符。")
            trimmedName.equals(RESERVED_DEFAULT_NAME, ignoreCase = true) ->
                localized("\"$RESERVED_DEFAULT_NAME\" is reserved for base settings.", "「${RESERVED_DEFAULT_NAME}」是系统保留的预设名称。")
            existingIdNames.any { (id, name) ->
                id != excludePresetId && name.trim().equals(trimmedName, ignoreCase = true)
            } -> localized("A preset named \"$trimmedName\" already exists.", "已有预设「${trimmedName}」。")
            else -> null
        }
    }

    private fun parseBoundedInt(
        raw: String,
        min: Int,
        max: Int,
        label: String,
        unit: String,
    ): Pair<Int?, String?> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null to localized("Enter $label ($min–$max $unit).", "请输入${label}（${min}–${max} ${unit}）。")
        val value = trimmed.toIntOrNull()
            ?: return null to localized("$label must be a whole number.", "${label}须为整数。")
        if (value < min || value > max) {
            return null to localized("$label must be between $min and $max $unit.", "${label}须在 ${min} 到 ${max} ${unit}之间。")
        }
        return value to null
    }
}

private object TabEscaping {
    fun escape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    fun unescape(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(value[i + 1])
                }
                i += 2
            } else {
                append(ch)
                i += 1
            }
        }
    }

    fun encodeOptionalBool(v: Boolean?): String = when (v) {
        true -> "1"
        false -> "0"
        null -> ""
    }

    fun decodeOptionalBool(raw: String?): Boolean? = when (raw) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

/**
 * Pure Kotlin codec for legacy mixed v1 [TimerPreset] lists (retained for upgrade materialization).
 */
object TimerPresetCodec {
    private const val VERSION_HEADER = "v1"

    fun encode(presets: List<TimerPreset>): String {
        if (presets.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append(VERSION_HEADER).append('\n')
        presets.forEach { preset ->
            val c = preset.config
            sb.append(TabEscaping.escape(preset.id)).append('\t')
                .append(TabEscaping.escape(preset.name)).append('\t')
                .append(c.focusMinutes).append('\t')
                .append(c.shortBreakMinutes).append('\t')
                .append(c.longBreakMinutes).append('\t')
                .append(c.longBreakInterval).append('\t')
                .append(c.customCountdownMinutes).append('\t')
                .append(if (c.autoStartBreak) "1" else "0").append('\t')
                .append(if (c.autoStartNextFocus) "1" else "0")
                .append('\n')
        }
        return sb.toString()
    }

    fun decode(raw: String?): List<TimerPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.lineSequence().filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty() || lines.first() != VERSION_HEADER) return emptyList()
        val result = mutableListOf<TimerPreset>()
        val seenIds = HashSet<String>()
        for (line in lines.drop(1)) {
            val parts = line.split('\t')
            if (parts.size < 9) continue
            val id = TabEscaping.unescape(parts[0]).takeIf { it.isNotBlank() } ?: continue
            if (!seenIds.add(id)) continue
            val name = TabEscaping.unescape(parts[1]).trim().takeIf { it.isNotEmpty() } ?: continue
            val focus = parts[2].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_FOCUS_MINUTES,
                TimerPresetValidator.MAX_FOCUS_MINUTES,
            ) ?: continue
            val shortBreak = parts[3].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_SHORT_BREAK_MINUTES,
                TimerPresetValidator.MAX_SHORT_BREAK_MINUTES,
            ) ?: continue
            val longBreak = parts[4].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_LONG_BREAK_MINUTES,
                TimerPresetValidator.MAX_LONG_BREAK_MINUTES,
            ) ?: continue
            val interval = parts[5].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_LONG_BREAK_INTERVAL,
                TimerPresetValidator.MAX_LONG_BREAK_INTERVAL,
            ) ?: continue
            val countdown = parts[6].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_COUNTDOWN_MINUTES,
                TimerPresetValidator.MAX_COUNTDOWN_MINUTES,
            ) ?: continue
            val autoBreak = parts[7] == "1"
            val autoFocus = parts[8] == "1"
            result += TimerPreset(
                id = id,
                name = name,
                config = TimerConfig(
                    focusMinutes = focus,
                    shortBreakMinutes = shortBreak,
                    longBreakMinutes = longBreak,
                    longBreakInterval = interval,
                    customCountdownMinutes = countdown,
                    autoStartBreak = autoBreak,
                    autoStartNextFocus = autoFocus,
                ),
            )
        }
        return result
    }
}

object PomodoroPresetCodec {
    private const val VERSION_HEADER = "pomo_v1"

    fun encode(presets: List<PomodoroPreset>): String {
        if (presets.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append(VERSION_HEADER).append('\n')
        presets.forEach { preset ->
            val t = preset.timing
            sb.append(TabEscaping.escape(preset.id)).append('\t')
                .append(TabEscaping.escape(preset.name)).append('\t')
                .append(t.focusMinutes).append('\t')
                .append(t.shortBreakMinutes).append('\t')
                .append(t.longBreakMinutes).append('\t')
                .append(t.longBreakInterval).append('\t')
                .append(TabEscaping.encodeOptionalBool(preset.legacyAutoStartBreak)).append('\t')
                .append(TabEscaping.encodeOptionalBool(preset.legacyAutoStartNextFocus))
                .append('\n')
        }
        return sb.toString()
    }

    fun decode(raw: String?): List<PomodoroPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.lineSequence().filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty() || lines.first() != VERSION_HEADER) return emptyList()
        val result = mutableListOf<PomodoroPreset>()
        val seenIds = HashSet<String>()
        for (line in lines.drop(1)) {
            val parts = line.split('\t')
            if (parts.size < 6) continue
            val id = TabEscaping.unescape(parts[0]).takeIf { it.isNotBlank() } ?: continue
            if (!seenIds.add(id)) continue
            val name = TabEscaping.unescape(parts[1]).trim().takeIf { it.isNotEmpty() } ?: continue
            val focus = parts[2].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_FOCUS_MINUTES,
                TimerPresetValidator.MAX_FOCUS_MINUTES,
            ) ?: continue
            val shortBreak = parts[3].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_SHORT_BREAK_MINUTES,
                TimerPresetValidator.MAX_SHORT_BREAK_MINUTES,
            ) ?: continue
            val longBreak = parts[4].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_LONG_BREAK_MINUTES,
                TimerPresetValidator.MAX_LONG_BREAK_MINUTES,
            ) ?: continue
            val interval = parts[5].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_LONG_BREAK_INTERVAL,
                TimerPresetValidator.MAX_LONG_BREAK_INTERVAL,
            ) ?: continue
            result += PomodoroPreset(
                id = id,
                name = name,
                timing = PomodoroTiming(
                    focusMinutes = focus,
                    shortBreakMinutes = shortBreak,
                    longBreakMinutes = longBreak,
                    longBreakInterval = interval,
                ),
                legacyAutoStartBreak = parts.getOrNull(6)?.let(TabEscaping::decodeOptionalBool),
                legacyAutoStartNextFocus = parts.getOrNull(7)?.let(TabEscaping::decodeOptionalBool),
            )
        }
        return result
    }
}

object CountdownPresetCodec {
    private const val VERSION_HEADER = "cd_v1"

    fun encode(presets: List<CountdownPreset>): String {
        if (presets.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append(VERSION_HEADER).append('\n')
        presets.forEach { preset ->
            sb.append(TabEscaping.escape(preset.id)).append('\t')
                .append(TabEscaping.escape(preset.name)).append('\t')
                .append(preset.minutes).append('\t')
                .append(TabEscaping.encodeOptionalBool(preset.legacyAutoStartBreak)).append('\t')
                .append(TabEscaping.encodeOptionalBool(preset.legacyAutoStartNextFocus))
                .append('\n')
        }
        return sb.toString()
    }

    fun decode(raw: String?): List<CountdownPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.lineSequence().filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty() || lines.first() != VERSION_HEADER) return emptyList()
        val result = mutableListOf<CountdownPreset>()
        val seenIds = HashSet<String>()
        for (line in lines.drop(1)) {
            val parts = line.split('\t')
            if (parts.size < 3) continue
            val id = TabEscaping.unescape(parts[0]).takeIf { it.isNotBlank() } ?: continue
            if (!seenIds.add(id)) continue
            val name = TabEscaping.unescape(parts[1]).trim().takeIf { it.isNotEmpty() } ?: continue
            val minutes = parts[2].toIntOrNull()?.coerceIn(
                TimerPresetValidator.MIN_COUNTDOWN_MINUTES,
                TimerPresetValidator.MAX_COUNTDOWN_MINUTES,
            ) ?: continue
            result += CountdownPreset(
                id = id,
                name = name,
                minutes = minutes,
                legacyAutoStartBreak = parts.getOrNull(3)?.let(TabEscaping::decodeOptionalBool),
                legacyAutoStartNextFocus = parts.getOrNull(4)?.let(TabEscaping::decodeOptionalBool),
            )
        }
        return result
    }
}

/**
 * Pure Kotlin resolver and one-time upgrade materializer that projects legacy mixed v1 presets
 * into independent Pomodoro and Countdown collections, preserving the old active selection in
 * both modes until each mode is modified individually.
 */
object PresetSplitResolver {

    data class MaterializedSplit(
        val pomodoroPresets: List<PomodoroPreset>,
        val activePomodoroPresetId: String?,
        val countdownPresets: List<CountdownPreset>,
        val activeCountdownPresetId: String?,
    )

    fun materializeFromLegacy(
        rawLegacyPresets: String?,
        rawLegacyActiveId: String?,
    ): MaterializedSplit {
        val legacy = TimerPresetCodec.decode(rawLegacyPresets)
        val activeId = rawLegacyActiveId?.takeIf { id -> legacy.any { it.id == id } }
        val pomo = legacy.map { p ->
            PomodoroPreset(
                id = p.id,
                name = p.name,
                timing = p.config.pomodoroTiming,
                legacyAutoStartBreak = p.config.autoStartBreak,
                legacyAutoStartNextFocus = p.config.autoStartNextFocus,
            )
        }
        val cd = legacy.map { p ->
            CountdownPreset(
                id = p.id,
                name = p.name,
                minutes = p.config.customCountdownMinutes,
                legacyAutoStartBreak = p.config.autoStartBreak,
                legacyAutoStartNextFocus = p.config.autoStartNextFocus,
            )
        }
        return MaterializedSplit(
            pomodoroPresets = pomo,
            activePomodoroPresetId = activeId,
            countdownPresets = cd,
            activeCountdownPresetId = activeId,
        )
    }

    fun resolve(
        baseConfig: TimerConfig,
        splitMigrated: Boolean,
        rawPomodoroPresets: String?,
        rawActivePomodoroId: String?,
        rawCountdownPresets: String?,
        rawActiveCountdownId: String?,
        rawLegacyPresets: String?,
        rawLegacyActiveId: String?,
        oneSessionOverride: OneSessionOverride?,
        globalAutoStartBreak: Boolean?,
        globalAutoStartNextFocus: Boolean?,
    ): TimerPreferencesSnapshot {
        val split = if (splitMigrated) {
            val pomo = PomodoroPresetCodec.decode(rawPomodoroPresets)
            val cd = CountdownPresetCodec.decode(rawCountdownPresets)
            MaterializedSplit(
                pomodoroPresets = pomo,
                activePomodoroPresetId = rawActivePomodoroId?.takeIf { id -> pomo.any { it.id == id } },
                countdownPresets = cd,
                activeCountdownPresetId = rawActiveCountdownId?.takeIf { id -> cd.any { it.id == id } },
            )
        } else {
            materializeFromLegacy(rawLegacyPresets, rawLegacyActiveId)
        }

        return TimerPreferencesSnapshot(
            baseConfig = baseConfig,
            pomodoroPresets = split.pomodoroPresets,
            activePomodoroPresetId = split.activePomodoroPresetId,
            countdownPresets = split.countdownPresets,
            activeCountdownPresetId = split.activeCountdownPresetId,
            oneSessionOverride = oneSessionOverride,
            globalAutoStartBreak = globalAutoStartBreak,
            globalAutoStartNextFocus = globalAutoStartNextFocus,
        )
    }
}

/**
 * Compact pure-Kotlin serializer for persisting an active [OneSessionOverride] in Preferences
 * DataStore so a started one-session Pomodoro focus preserves its matching immediate break across
 * background process death or reboot without requiring a Room schema migration.
 */
object OneSessionOverrideCodec {
    private const val DELIM = "|"

    fun encode(override: OneSessionOverride): String {
        val c = override.config
        return listOf(
            "v1",
            override.mode.name,
            override.stage.name,
            c.focusMinutes.toString(),
            c.shortBreakMinutes.toString(),
            c.longBreakMinutes.toString(),
            c.longBreakInterval.toString(),
            c.customCountdownMinutes.toString(),
            if (c.autoStartBreak) "1" else "0",
            if (c.autoStartNextFocus) "1" else "0",
        ).joinToString(DELIM)
    }

    fun decode(raw: String?): OneSessionOverride? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(DELIM)
        if (parts.size != 10 || parts[0] != "v1") return null
        val mode = runCatching { TimerMode.valueOf(parts[1]) }.getOrNull() ?: return null
        if (mode != TimerMode.POMODORO && mode != TimerMode.CUSTOM_COUNTDOWN) return null
        val stage = runCatching { OneSessionStage.valueOf(parts[2]) }.getOrNull() ?: return null

        val focus = parts[3].toIntOrNull()?.coerceIn(
            TimerPresetValidator.MIN_FOCUS_MINUTES,
            TimerPresetValidator.MAX_FOCUS_MINUTES,
        ) ?: return null
        val shortBreak = parts[4].toIntOrNull()?.coerceIn(
            TimerPresetValidator.MIN_SHORT_BREAK_MINUTES,
            TimerPresetValidator.MAX_SHORT_BREAK_MINUTES,
        ) ?: return null
        val longBreak = parts[5].toIntOrNull()?.coerceIn(
            TimerPresetValidator.MIN_LONG_BREAK_MINUTES,
            TimerPresetValidator.MAX_LONG_BREAK_MINUTES,
        ) ?: return null
        val interval = parts[6].toIntOrNull()?.coerceIn(
            TimerPresetValidator.MIN_LONG_BREAK_INTERVAL,
            TimerPresetValidator.MAX_LONG_BREAK_INTERVAL,
        ) ?: return null
        val countdown = parts[7].toIntOrNull()?.coerceIn(
            TimerPresetValidator.MIN_COUNTDOWN_MINUTES,
            TimerPresetValidator.MAX_COUNTDOWN_MINUTES,
        ) ?: return null
        val autoBreak = parts[8] == "1"
        val autoNextFocus = parts[9] == "1"

        return OneSessionOverride(
            mode = mode,
            stage = stage,
            config = TimerConfig(
                focusMinutes = focus,
                shortBreakMinutes = shortBreak,
                longBreakMinutes = longBreak,
                longBreakInterval = interval,
                customCountdownMinutes = countdown,
                autoStartBreak = autoBreak,
                autoStartNextFocus = autoNextFocus,
            ),
        )
    }
}
