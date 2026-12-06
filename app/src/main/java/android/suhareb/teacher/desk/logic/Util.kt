package android.suhareb.teacher.desk.logic

import java.text.Collator
import java.text.DateFormat
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val collator: Collator = Collator.getInstance()

/** Locale-aware sort like JavaScript's localeCompare. */
val LocaleComparator: Comparator<String> = Comparator { a, b -> collator.compare(a, b) }

/** localeCompare with {numeric: true}: "2" < "10". */
val NaturalComparator: Comparator<String> = Comparator { a, b ->
    val na = a.trim().toDoubleOrNull()
    val nb = b.trim().toDoubleOrNull()
    if (na != null && nb != null) na.compareTo(nb) else collator.compare(a, b)
}

fun List<String>.distinctNotBlank(): List<String> = filter { it.isNotBlank() }.distinct()

fun todayLocal(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun nowIso(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

/** Friendly local date for an ISO timestamp, or null if it can't be read. */
fun formatIsoDate(iso: String): String? {
    if (iso.isBlank()) return null
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val d = parser.parse(iso.take(19)) ?: return iso
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(d)
    } catch (e: Exception) {
        iso
    }
}

/** Shows 15 instead of 15.0 (like JavaScript number to string). */
fun fmtNum(d: Double): String =
    if (d.isFinite() && d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

fun fmt1(d: Double): String = String.format(Locale.US, "%.1f", d)

fun fmtMb(bytes: Long): String = String.format(Locale.US, "%.2f MB", bytes / 1024.0 / 1024.0)

fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return if (parts.size > 1) "${parts.first().first()}${parts.last().first()}".uppercase()
    else (parts.firstOrNull() ?: "?").take(2).uppercase()
}

/** Same rule the web app used for download file names. */
fun safeFilePart(value: String?): String {
    val n = Normalizer.normalize(value ?: "", Normalizer.Form.NFKD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
        .trim('_')
        .take(60)
    return n.ifEmpty { "Unknown" }
}

fun splitCsv(text: String): List<String> = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
