package ir.mostafavi.sewing.data

/** Safe parser for non-negative toman amounts entered with Persian, Arabic, or Latin digits. */
object MoneyInput {
    private val groupingSeparators = setOf(',', '،', '٬', '/', '.')

    /**
     * Returns null for malformed or overflowing values; blank input is treated as zero.
     * Slash, comma and dot are grouping marks (not decimal marks) because all app amounts
     * are integral toman values. Both 1,000,000 and the commonly entered 1000/000 are valid.
     */
    fun parseNonNegative(input: String): Long? {
        val normalized = normalizeDigits(input).trim()
        if (normalized.isBlank()) return 0L
        if (normalized.any { it !in '0'..'9' && it !in groupingSeparators }) return null

        val digits = if (normalized.all { it in '0'..'9' }) {
            normalized
        } else {
            val separator = normalized.firstOrNull { it in groupingSeparators } ?: return null
            if (normalized.any { it in groupingSeparators && it != separator }) return null
            val groups = normalized.split(separator)
            if (groups.size < 2 || groups.any { it.isEmpty() || it.any { ch -> ch !in '0'..'9' } }) return null
            // Permit a 4-digit leading group for entries such as 1000/000, then strict triples.
            if (groups.first().length !in 1..4 || groups.drop(1).any { it.length != 3 }) return null
            groups.joinToString("")
        }
        return digits.toLongOrNull()?.takeIf { it >= 0L }
    }

    /** Keeps only amount digits and supported grouping marks while typing. */
    fun filterInput(input: String): String = buildString(input.length) {
        input.forEach { ch ->
            val normalized = normalizeDigits(ch.toString())
            if (normalized.singleOrNull()?.let { it in '0'..'9' || it in groupingSeparators } == true) append(normalized)
        }
    }

    private fun normalizeDigits(value: String): String = value.map { ch ->
        when (ch) {
            in '\u06f0'..'\u06f9' -> ('0'.code + ch.code - '\u06f0'.code).toChar()
            in '\u0660'..'\u0669' -> ('0'.code + ch.code - '\u0660'.code).toChar()
            else -> ch
        }
    }.joinToString("")
}
