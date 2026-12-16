package com.example.homevault.scan

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Raw output of reading one photo: text lines in reading order, plus any barcodes / QR codes. */
data class ScanResult(val lines: List<String>, val barcodes: List<String>)

/** On-device OCR and barcode reading (ML Kit). Nothing leaves the phone. */
object Scanner {
    suspend fun read(context: Context, uri: Uri): ScanResult {
        // Decoding a full-size camera photo is slow: keep it off the main thread.
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        val textClient = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val barcodeClient = BarcodeScanning.getClient()
        try {
            val text = textClient.process(image).await()
            val codes = runCatching { barcodeClient.process(image).await() }.getOrDefault(emptyList())
            return ScanResult(
                lines = text.textBlocks.flatMap { b -> b.lines.map { it.text.trim() } }.filter { it.isNotBlank() },
                barcodes = codes.mapNotNull { it.rawValue?.trim() }.filter { it.isNotBlank() }.distinct(),
            )
        } finally {
            textClient.close()
            barcodeClient.close()
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}

// ---- Label (serial / model) parsing ---------------------------------------------------------

enum class Hint(val label: String) { BARCODE("Barcode"), SERIAL("Labelled serial"), MODEL("Labelled model"), CODE("Looks like a code") }

data class Candidate(val value: String, val hint: Hint)

private val serialLabel = Regex("""(?i)\b(?:s\s*/\s*n|serial(?:\s*(?:no|number|#))?|sr\.?\s*no)\b\.?\s*[:#.\-]?\s*([A-Z0-9][A-Z0-9\-/]{3,})""")
private val modelLabel = Regex("""(?i)\b(?:model(?:\s*(?:no|number|name|#))?|m/n)\b\.?\s*[:#.\-]?\s*([A-Z0-9][A-Z0-9\-/.]{2,})""")
private val codeLike = Regex("""^[A-Z0-9][A-Z0-9\-/]{5,24}$""")

/** Values on a product sticker that could be a serial or model number, most likely first. */
fun ScanResult.labelCandidates(): List<Candidate> {
    val out = LinkedHashMap<String, Candidate>()
    fun add(v: String, h: Hint) { if (v !in out) out[v] = Candidate(v, h) }

    barcodes.forEach { add(it, Hint.BARCODE) }
    lines.forEach { line -> serialLabel.find(line)?.let { add(it.groupValues[1].uppercase(), Hint.SERIAL) } }
    lines.forEach { line -> modelLabel.find(line)?.let { add(it.groupValues[1].uppercase(), Hint.MODEL) } }
    lines.flatMap { it.split(' ', ':') }
        .map { it.trim().trimEnd('.', ',') }
        .filter { codeLike.matches(it) && it.any(Char::isDigit) && it.any(Char::isLetter) }
        .forEach { add(it, Hint.CODE) }
    return out.values.toList()
}

// ---- Invoice parsing -------------------------------------------------------------------------

data class InvoiceGuess(val date: LocalDate?, val total: Double?, val seller: String?)

private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
private val numericDate = Regex("""\b(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})\b""")
private val namedDate = Regex("""(?i)\b(\d{1,2})[\s\-]*(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[\s\-,]*(\d{2,4})\b""")
private val isoDate = Regex("""\b(20\d{2})-(\d{2})-(\d{2})\b""")
private val amount = Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+\.\d{2}|\d{3,})""", RegexOption.IGNORE_CASE)
private val totalWords = Regex("""(?i)\b(grand\s*total|net\s*amount|total\s*amount|amount\s*payable|invoice\s*total|total)\b""")

/** Best guesses for purchase date, bill total and seller from an invoice photo (Indian date order). */
fun ScanResult.invoiceGuess(): InvoiceGuess {
    val today = LocalDate.now()
    fun year(y: String) = y.toInt().let { if (it < 100) 2000 + it else it }
    fun safe(y: Int, m: Int, d: Int) = runCatching { LocalDate.of(y, m, d) }.getOrNull()

    val date = lines.asSequence().flatMap { line ->
        isoDate.findAll(line).map { safe(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) } +
            namedDate.findAll(line).map {
                safe(year(it.groupValues[3]), months.indexOf(it.groupValues[2].lowercase()) + 1, it.groupValues[1].toInt())
            } +
            numericDate.findAll(line).map { safe(year(it.groupValues[3]), it.groupValues[2].toInt(), it.groupValues[1].toInt()) }
    }.filterNotNull().firstOrNull { !it.isAfter(today) && it.year >= 1990 }

    fun numbersIn(line: String) = amount.findAll(line)
        .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
        .filter { it in 1.0..1e8 }
        .toList()

    // A "Total" amount is often on the line after its label, so look one line ahead too.
    val totals = lines.indices.filter { totalWords.containsMatchIn(lines[it]) && !lines[it].contains("sub", true) }
        .flatMap { i -> numbersIn(lines[i]).ifEmpty { lines.getOrNull(i + 1)?.let(::numbersIn).orEmpty() } }
    val total = totals.maxOrNull()

    val seller = lines.take(4).firstOrNull { l ->
        l.length in 4..40 && l.count(Char::isLetter) >= l.length / 2 &&
            !l.contains("invoice", true) && !l.contains("bill", true) && !l.contains("receipt", true)
    }
    return InvoiceGuess(date, total, seller)
}
