package com.uerjmail.data.offline

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal object ReceivedEmailDate {
    private val portuguese = Locale.forLanguageTag("pt-BR")
    private val machineFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "d MMM yyyy HH:mm:ss Z"
    )
    // SOGo renders message dates using the long date format and time format
    // configured in the account, followed by the time zone abbreviation.
    private val localDateFormats = listOf(
        "EEEE, MMMM d, yyyy",
        "MMMM d, yyyy",
        "EEEE, d MMMM, yyyy",
        "d MMMM, yyyy",
        "EEEE, d 'de' MMMM 'de' yyyy",
        "d 'de' MMMM 'de' yyyy",
        "EEEE, d MMMM yyyy",
        "d MMMM yyyy",
        "d/M/yyyy",
        "d-M-yyyy",
        "yyyy-MM-dd"
    )
    private val localTimeFormats = listOf("H:mm:ss", "H:mm", "h:mm:ss a", "h:mm a")
    private val spaces = Regex("[\\s\\p{Z}]+")
    private val numericTimeZone = Regex("(?<= )(?:(?:GMT|UTC))?([+-]\\d{2})(?::?(\\d{2}))?$", RegexOption.IGNORE_CASE)
    private val brazilianTimeZone = Regex("(?<= )(?:BRT|BRST)$", RegexOption.IGNORE_CASE)
    private val ambiguousShortNumber = Regex("^\\d{1,9}$")
    private val mailTimeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    private val shortPortugueseMonths = mapOf(
        "jan" to "01", "fev" to "02", "mar" to "03", "abr" to "04",
        "mai" to "05", "jun" to "06", "jul" to "07", "ago" to "08",
        "set" to "09", "out" to "10", "nov" to "11", "dez" to "12"
    )
    private val shortPortugueseDate = Regex("""^(\d{1,2})[-/ ]([\p{L}.]+)[-/ ](\d{2}|\d{4})$""")
    private val timeOnly = Regex("""^([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?$""")

    fun oldestAllowedReceivedAtMillis(): Long = startOfDay(-30)

    fun parse(value: String?): Long? {
        val text = value?.replace(spaces, " ")?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (text.equals("hoje", ignoreCase = true)) return startOfDay(0)
        if (text.equals("ontem", ignoreCase = true)) return startOfDay(-1)
        parseTimeOnly(text)?.let { return it }
        // Numeric server fields may use seconds or milliseconds. Do not interpret
        // a short display number as a Unix timestamp.
        if (!ambiguousShortNumber.matches(text)) {
            text.toLongOrNull()?.takeIf { it in 1_000_000_000L..9_999_999_999_999L }?.let { raw ->
                return if (raw < 10_000_000_000L) raw * 1_000L else raw
            }
        }

        val zonedText = text
            .replace(brazilianTimeZone) { if (it.value.equals("BRT", ignoreCase = true)) "-0300" else "-0200" }
            .replace(numericTimeZone) { it.groupValues[1] + it.groupValues[2].ifBlank { "00" } }

        machineFormats.forEach { pattern ->
            parseWith(zonedText, pattern, Locale.US)?.let { return it }
        }
        parsePortugueseShortDate(zonedText)?.let { return it }
        for (date in localDateFormats) {
            for (locale in listOf(portuguese, Locale.US)) {
                parseWith(zonedText, date, locale, mailTimeZone)?.let { return it }
            }
            for (time in localTimeFormats) {
                for (locale in listOf(portuguese, Locale.US)) {
                    parseWith(zonedText, "$date $time z", locale)?.let { return it }
                    parseWith(zonedText, "$date $time Z", locale)?.let { return it }
                }
            }
        }
        return null
    }

    private fun parsePortugueseShortDate(text: String): Long? {
        val match = shortPortugueseDate.matchEntire(text) ?: return null
        val month = match.groupValues[2].trimEnd('.').lowercase(portuguese).take(3)
        val monthNumber = shortPortugueseMonths[month] ?: return null
        return parseWith(
            "${match.groupValues[1]}-$monthNumber-${match.groupValues[3]}",
            "d-MM-yy",
            Locale.ROOT,
            mailTimeZone
        )
    }

    private fun startOfDay(dayOffset: Int): Long = Calendar.getInstance(mailTimeZone).apply {
        add(Calendar.DAY_OF_YEAR, dayOffset)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun parseTimeOnly(text: String): Long? {
        val match = timeOnly.matchEntire(text) ?: return null
        return Calendar.getInstance(mailTimeZone).apply {
            set(Calendar.HOUR_OF_DAY, match.groupValues[1].toInt())
            set(Calendar.MINUTE, match.groupValues[2].toInt())
            set(Calendar.SECOND, match.groupValues[3].ifBlank { "0" }.toInt())
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun parseWith(
        text: String,
        pattern: String,
        locale: Locale,
        timeZone: TimeZone = TimeZone.getTimeZone("UTC")
    ): Long? {
        val formatter = SimpleDateFormat(pattern, locale).apply {
            isLenient = false
            this.timeZone = timeZone
        }
        val position = ParsePosition(0)
        return formatter.parse(text, position)?.takeIf { position.index == text.length }?.time
    }
}
