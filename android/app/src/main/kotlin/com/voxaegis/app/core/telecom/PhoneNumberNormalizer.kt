package com.voxaegis.app.core.telecom

/**
 * Normalizes phone numbers so formatted local numbers (e.g. "098765-43210")
 * and E.164 international numbers ("+91 98765 43210") match reliably.
 */
object PhoneNumberNormalizer {

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun numbersMatch(a: String?, b: String?): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        return na.isNotEmpty() && na == nb
    }
}
