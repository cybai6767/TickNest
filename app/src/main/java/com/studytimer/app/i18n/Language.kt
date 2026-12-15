package com.studytimer.app.i18n

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.properties.ReadOnlyProperty

enum class Language(val tag: String, val nativeName: String) {
    ENGLISH("en", "English"),
    CHINESE("zh-Hans", "中文");

    companion object {
        @Volatile
        var current: Language = ENGLISH
            internal set

        fun from(locale: Locale): Language =
            if (locale.language == "zh") CHINESE else ENGLISH
    }
}

// Non-Android code also formats validation errors, notifications and chart labels.
// Resolve the language at use time so that cached enum instances never retain old labels.
fun localized(english: String, chinese: String): String =
    if (Language.current == Language.CHINESE) chinese else english

// Some platform and file-provider exceptions only have an English message.
// In that case callers supply a translated explanation of the failed operation.
fun Throwable.userMessageOrNull(): String? = localizedMessage?.takeIf { message ->
    message.isNotBlank() && (Language.current == Language.ENGLISH || message.any { it in '一'..'鿿' })
}

// A chart can contain hundreds of labels. Compile each pattern just once.
fun dateFormatForLanguage(english: String, chinese: String): ReadOnlyProperty<Any?, DateTimeFormatter> {
    val en = DateTimeFormatter.ofPattern(english, Locale.US)
    val zh = DateTimeFormatter.ofPattern(chinese, Locale.SIMPLIFIED_CHINESE)
    return ReadOnlyProperty { _, _ -> if (Language.current == Language.CHINESE) zh else en }
}

fun localizedDateFormat(english: String, chinese: String): DateTimeFormatter =
    if (Language.current == Language.CHINESE) {
        DateTimeFormatter.ofPattern(chinese, Locale.SIMPLIFIED_CHINESE)
    } else {
        DateTimeFormatter.ofPattern(english, Locale.US)
    }
