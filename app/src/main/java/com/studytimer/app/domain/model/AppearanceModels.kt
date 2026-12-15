// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.model

import com.studytimer.app.i18n.localized

enum class ThemeMode(
    private val english: String,
    private val chinese: String,
) {
    DARK("Dark", "深色"),
    LIGHT("Light", "浅色"),
    SYSTEM("System", "跟随系统");

    val label: String get() = localized(english, chinese)

    fun resolvesToDark(isSystemInDarkTheme: Boolean): Boolean = when (this) {
        DARK -> true
        LIGHT -> false
        SYSTEM -> isSystemInDarkTheme
    }

    companion object {
        fun fromStored(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AccentPalette(
    private val english: String,
    private val chinese: String,
) {
    AMBER("Amber", "琥珀黄"),
    TERRACOTTA("Terracotta", "赤陶橙"),
    SAGE("Sage", "鼠尾草绿"),
    EMERALD("Emerald", "翡翠绿"),
    INDIGO("Indigo", "靛蓝"),
    SLATE("Slate", "岩灰"),
    PLUM("Plum", "梅紫"),
    ROSE("Rose", "玫瑰粉");

    val label: String get() = localized(english, chinese)

    companion object {
        fun fromStored(raw: String?): AccentPalette =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AMBER
    }
}

enum class ClockFontStyle(
    private val english: String,
    private val chinese: String,
    private val englishSubtitle: String,
    private val chineseSubtitle: String,
) {
    EDITORIAL_SERIF("Editorial Serif", "典雅衬线", "Classic book numerals", "经典书刊数字"),
    PRECISION_MONO("Instrument Mono", "精密等宽", "Fixed-width chronometer", "等宽计时数字"),
    MODERN_SANS("Modern Sans", "现代无衬线", "Clean humanist digits", "清晰自然的数字"),
    SOFT_GEOMETRIC("Soft Geometric", "柔和几何", "Calm rounded display", "圆润柔和的字形"),
    BOOK_BOLD("Book Bold", "粗体衬线", "Heavy serif numerals", "厚重的衬线数字"),
    TALL_SANS("Tall Sans", "窄体无衬线", "Compact upright digits", "紧凑挺拔的数字"),
    TERMINAL("Terminal", "终端", "Distinct monospaced numerals", "易辨认的等宽数字"),
    HANDWRITTEN("Handwritten", "手写", "System script style", "系统手写体");

    val label: String get() = localized(english, chinese)
    val subtitle: String get() = localized(englishSubtitle, chineseSubtitle)

    companion object {
        fun fromStored(raw: String?): ClockFontStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EDITORIAL_SERIF
    }
}

enum class ClockBackgroundStyle(
    private val english: String,
    private val chinese: String,
) {
    WARM_INK("Warm Ink", "暖墨"),
    PURE_BLACK("Pure Black", "纯黑"),
    PURE_WHITE("Pure White", "纯白"),
    IVORY("Ivory", "象牙白"),
    DEEP_ESPRESSO("Espresso", "浓咖啡"),
    MIDNIGHT_STUDY("Midnight", "午夜蓝"),
    FOREST_ARCHIVE("Forest", "森林绿"),
    CUSTOM_PHOTO("Photo", "照片");

    val label: String get() = localized(english, chinese)

    companion object {
        fun fromStored(raw: String?): ClockBackgroundStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WARM_INK
    }
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.AMBER,
    val keepScreenOnWhileRunning: Boolean = false,
    val clockFontStyle: ClockFontStyle = ClockFontStyle.EDITORIAL_SERIF,
    val clockBackgroundStyle: ClockBackgroundStyle = ClockBackgroundStyle.WARM_INK,
    val hasCustomClockBackground: Boolean = false,
    val customClockBackgroundRevision: Long = 0L,
    val pipOnHomeFromFullScreenEnabled: Boolean = true,
    val startInFullScreenEnabled: Boolean = false,
    val quickPauseEnabled: Boolean = false,
    val showStudyStreak: Boolean = false,
    val animateClockBackground: Boolean = true,
    val clockBackgroundFraming: ClockBackgroundFraming = ClockBackgroundFraming(),
)

fun resolveEffectiveClockBackground(
    style: ClockBackgroundStyle,
    hasCustomPhoto: Boolean,
): ClockBackgroundStyle =
    if (style == ClockBackgroundStyle.CUSTOM_PHOTO && !hasCustomPhoto) {
        ClockBackgroundStyle.WARM_INK
    } else {
        style
    }

/**
 * Pure sizing rule ensuring both `00:00` (5 chars) and long hour durations (`12:34:56` / `120:00:00`)
 * remain single-line and legible across all 4 bundled font families and compact or standard widths.
 */
fun computeClockNumeralSizeSp(
    formattedTime: String,
    fontStyle: ClockFontStyle,
    isFullScreen: Boolean,
    isCompactWidth: Boolean,
): Int {
    val len = formattedTime.length
    val wideFaceAdjustment = when (fontStyle) {
        ClockFontStyle.PRECISION_MONO, ClockFontStyle.TERMINAL, ClockFontStyle.HANDWRITTEN -> -8
        ClockFontStyle.SOFT_GEOMETRIC -> -6
        ClockFontStyle.MODERN_SANS, ClockFontStyle.TALL_SANS -> -2
        ClockFontStyle.EDITORIAL_SERIF, ClockFontStyle.BOOK_BOLD -> 0
    }
    val base = if (isFullScreen) {
        when {
            len <= 5 -> 104
            len <= 7 -> 82
            len == 8 -> 72
            else -> 62
        }
    } else {
        when {
            len <= 5 -> 80
            len <= 7 -> 64
            len == 8 -> 58
            else -> 50
        }
    }
    val compactAdjustment = if (isCompactWidth) -8 else 0
    val minSp = if (isFullScreen) 44 else 42
    return (base + wideFaceAdjustment + compactAdjustment).coerceAtLeast(minSp)
}

/**
 * Pure decision rule for Activity `FLAG_KEEP_SCREEN_ON`.
 * Keeps the screen awake strictly while enabled, actively running, and foregrounded.
 */
fun shouldKeepScreenOn(
    keepScreenOnEnabled: Boolean,
    timerStatus: TimerStatus,
    isUiForegrounded: Boolean,
): Boolean = keepScreenOnEnabled && timerStatus == TimerStatus.RUNNING && isUiForegrounded

/**
 * Computes aspect-preserving target dimensions capped at [maxEdgePx] on the longest side.
 * Returns `null` when input dimensions are non-positive.
 */
fun computeScaledBitmapDimensions(
    rawWidth: Int,
    rawHeight: Int,
    maxEdgePx: Int = 1920,
): Pair<Int, Int>? {
    if (rawWidth <= 0 || rawHeight <= 0 || maxEdgePx <= 0) return null
    val longest = maxOf(rawWidth, rawHeight)
    if (longest <= maxEdgePx) return rawWidth to rawHeight
    val scale = maxEdgePx.toDouble() / longest.toDouble()
    val w = (rawWidth * scale).toInt().coerceAtLeast(1)
    val h = (rawHeight * scale).toInt().coerceAtLeast(1)
    return w to h
}

/**
 * Pure decision rule for native Android Picture-in-Picture when pressing Home from Full Screen.
 * Enters PiP strictly when enabled, supported by the device, currently viewing the full-screen
 * clock, and the timer is RUNNING or PAUSED (never while IDLE).
 */
fun shouldEnterPipOnUserLeave(
    pipEnabled: Boolean,
    isFullScreenClock: Boolean,
    timerStatus: TimerStatus,
    deviceSupportsPip: Boolean,
): Boolean =
    pipEnabled &&
        deviceSupportsPip &&
        isFullScreenClock &&
        (timerStatus == TimerStatus.RUNNING || timerStatus == TimerStatus.PAUSED)

/**
 * Pure decision rule for opt-in auto-entering the in-app Full-Screen Clock on explicit Start
 * across Focus, Pomodoro, and Countdown modes.
 */
fun shouldEnterFullScreenOnExplicitStart(startInFullScreenEnabled: Boolean): Boolean =
    startInFullScreenEnabled

data class FullScreenControlsLayout(
    val horizontalActionContent: Boolean,
    val showTopLabels: Boolean,
    val showBottomLabels: Boolean,
    val compactTopBackgroundLabel: Boolean,
)

/**
 * Pure responsive layout rule for full-screen top (Font / Background / Awake / Exit) and
 * bottom session action bars across narrow portrait phones, large font scales, and short landscape screens.
 */
fun resolveFullScreenControlsLayout(
    screenWidthDp: Int,
    screenHeightDp: Int,
    fontScale: Float,
): FullScreenControlsLayout {
    val safeFontScale = fontScale.coerceAtLeast(1f)
    val effectiveWidthDp = screenWidthDp / safeFontScale
    val shortScreen = screenHeightDp < 420
    val horizontal = shortScreen && screenWidthDp >= 480 && effectiveWidthDp >= 380f
    return FullScreenControlsLayout(
        horizontalActionContent = horizontal,
        showTopLabels = effectiveWidthDp >= 235f,
        showBottomLabels = effectiveWidthDp >= 210f,
        compactTopBackgroundLabel = effectiveWidthDp < 360f,
    )
}
