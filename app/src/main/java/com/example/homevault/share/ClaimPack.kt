package com.example.homevault.share

import com.example.homevault.util.AppConfig
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.homevault.data.Amc
import com.example.homevault.data.Item
import com.example.homevault.data.ItemDocument
import com.example.homevault.data.ServiceRecord
import com.example.homevault.data.fields
import com.example.homevault.util.asDate
import com.example.homevault.util.daysFromToday
import com.example.homevault.util.money
import com.example.homevault.util.todayMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Builds one PDF with what a service centre or insurer asks for: the item's details, its current
 * AMC, optionally its service history, then the chosen documents, one per page. Made on the phone
 * into a private cache folder; it only leaves when the user shares it.
 */
object ClaimPack {
    /** Pages taken from any one PDF document, so a long manual can't swamp the pack. */

    suspend fun build(
        context: Context,
        item: Item,
        documents: List<ItemDocument>,
        amcs: List<Amc>,
        services: List<ServiceRecord>,
        includeHistory: Boolean,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val safeName = item.name.replace(Regex("""[^\p{L}\p{N} ._-]"""), "_").trim().ifEmpty { "Item" }.take(60)
        val out = File(dir, "$safeName - claim pack.pdf")
        val pdf = PdfDocument()
        try {
            val w = PageWriter(pdf)
            summary(w, item, documents, amcs, services, includeHistory)
            documents.forEach { attach(w, it) }
            w.finish()
            out.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        out
    }

    private fun summary(
        w: PageWriter,
        item: Item,
        documents: List<ItemDocument>,
        amcs: List<Amc>,
        services: List<ServiceRecord>,
        includeHistory: Boolean,
    ) {
        val f = item.category.fields
        w.text(item.name, w.title)
        w.text("${item.category.label} · prepared ${todayMillis().asDate()}", w.muted, after = 18f)

        w.heading("Details")
        if (item.brand.isNotBlank()) w.row(f.brand, item.brand)
        if (item.model.isNotBlank()) w.row(f.model ?: "Model", item.model)
        if (item.serialNumber.isNotBlank()) w.row(f.serial, item.serialNumber)
        if (item.location.isNotBlank()) w.row(f.location ?: "Location", item.location)
        item.purchaseDate?.let { w.row(f.purchaseDate, it.asDate()) }
        item.price?.let { w.row(f.price, it.money()) }
        item.coverAmount?.let { w.row(f.coverAmount ?: "Cover", it.money()) }
        if (item.seller.isNotBlank()) w.row(f.seller ?: "Bought from", item.seller)
        item.warrantyUntil?.let {
            val state = if (it.daysFromToday() >= 0) "valid" else "ended"
            w.row(f.expiry, "${it.asDate()} ($state)")
        }

        amcs.maxByOrNull { it.endDate }?.let { amc ->
            w.heading("Maintenance contract")
            w.row("Provider", amc.provider)
            if (amc.contractNumber.isNotBlank()) w.row("Contract number", amc.contractNumber)
            w.row("Period", "${amc.startDate.asDate()} – ${amc.endDate.asDate()}")
            if (amc.phone.isNotBlank()) w.row("Phone", amc.phone)
            amc.visitsIncluded?.let { w.row("Visits included", it.toString()) }
        }

        if (includeHistory && services.isNotEmpty()) {
            w.heading("Service history")
            services.sortedByDescending { it.date }.forEach { s ->
                val extra = listOfNotNull(
                    s.odometerKm?.let { "%,d km".format(it) },
                    s.provider.takeIf { it.isNotBlank() },
                    if (s.coveredByAmc) "free / under cover" else s.cost?.money(),
                ).joinToString(" · ")
                w.row(s.date.asDate(), if (extra.isEmpty()) s.description else "${s.description}\n$extra")
            }
        }

        if (documents.isNotEmpty()) {
            w.heading("Attached")
            documents.forEachIndexed { i, d -> w.row("${i + 1}.", "${d.type.label}: ${d.title}") }
        }
    }

    private fun attach(w: PageWriter, doc: ItemDocument) {
        val caption = "${doc.type.label}: ${doc.title}"
        val file = File(doc.filePath)
        when {
            doc.mimeType.startsWith("image/") -> {
                val bmp = loadImage(file)
                if (bmp == null) w.note(caption, "This image couldn't be read. Share it separately.")
                else try { w.imagePage(bmp, caption) } finally { bmp.recycle() }
            }
            doc.mimeType == "application/pdf" -> attachPdf(w, file, caption)
            else -> w.note(caption, "This file type can't be put in a PDF. Share it separately.")
        }
    }

    private fun attachPdf(w: PageWriter, file: File, caption: String) {
        val renderer = try {
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
        } catch (e: Exception) {
            // Password-protected or damaged.
            w.note(caption, "This PDF couldn't be opened (it may be password-protected). Share it separately.")
            return
        }
        renderer.use { r ->
            val count = minOf(r.pageCount, AppConfig.SHARE_PDF_MAX_PAGES)
            for (i in 0 until count) {
                r.openPage(i).use { page ->
                    // About 150 dpi across an A4 width: sharp enough to read, small enough to send.
                    val scale = 1240f / maxOf(page.width, 1)
                    val bmp = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    try {
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val label = if (r.pageCount > 1) "$caption (page ${i + 1} of ${r.pageCount})" else caption
                        w.imagePage(bmp, label)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            if (r.pageCount > count) w.note(caption, "Only the first $count of ${r.pageCount} pages are included.")
        }
    }

    /** Decodes a photo at a sensible size, turned the right way up. */
    private fun loadImage(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val degrees = runCatching {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (degrees == 0f) return bmp
        val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
        if (turned !== bmp) bmp.recycle()
        return turned
    }
}

/** Lays text and images onto A4 pages (in PDF points, 72 per inch). */
private class PageWriter(private val pdf: PdfDocument) {
    private val pageW = 595
    private val pageH = 842
    private val margin = 48f
    private val contentW get() = pageW - 2 * margin

    val title = paint(20f, bold = true)
    val muted = paint(10f, color = 0xFF666666.toInt())
    private val h2 = paint(13f, bold = true)
    private val body = paint(10.5f)
    private val label = paint(10.5f, color = 0xFF555555.toInt())

    private var page: PdfDocument.Page? = null
    private var number = 0
    private var y = 0f

    private fun paint(size: Float, bold: Boolean = false, color: Int = 0xFF1A1A1A.toInt()) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun newPage() {
        finish()
        number++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, number).create())
        y = margin
    }

    /** Starts a new page unless [height] more fits on this one. */
    private fun ensure(height: Float) {
        if (page == null || y + height > pageH - margin) newPage()
    }

    fun finish() {
        page?.let { pdf.finishPage(it) }
        page = null
    }

    private fun layout(text: String, paint: TextPaint, width: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()

    fun text(text: String, paint: TextPaint, after: Float = 6f) {
        val l = layout(text, paint, contentW)
        ensure(l.height.toFloat())
        draw(l, margin)
        y += l.height + after
    }

    fun heading(text: String) {
        // Keep a heading with at least its first row.
        ensure(h2.textSize + 40f)
        y += 10f
        text(text, h2, after = 8f)
    }

    fun row(name: String, value: String) {
        val labelW = 150f
        val l = layout(name, label, labelW - 10f)
        val v = layout(value, body, contentW - labelW)
        val h = maxOf(l.height, v.height).toFloat()
        ensure(h)
        draw(l, margin)
        draw(v, margin + labelW)
        y += h + 6f
    }

    /** A captioned page explaining why a document isn't shown. */
    fun note(caption: String, message: String) {
        newPage()
        text(caption, h2)
        text(message, body)
    }

    /** A page of its own: the caption at the top, the image scaled to fill the rest. */
    fun imagePage(bmp: Bitmap, caption: String) {
        newPage()
        text(caption, h2, after = 10f)
        val availH = pageH - margin - y
        val scale = minOf(contentW / bmp.width, availH / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val left = margin + (contentW - w) / 2
        page!!.canvas.drawBitmap(bmp, null, RectF(left, y, left + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
        y += h
    }

    private fun draw(l: StaticLayout, x: Float) {
        val c = page!!.canvas
        c.save()
        c.translate(x, y)
        l.draw(c)
        c.restore()
    }
}
