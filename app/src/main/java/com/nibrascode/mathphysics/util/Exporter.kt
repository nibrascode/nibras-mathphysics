package com.nibrascode.mathphysics.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.export.ExportDoc
import com.nibrascode.mathphysics.engine.export.ExportFormat
import com.nibrascode.mathphysics.engine.export.ExportTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Renders an [ExportDoc] as a PNG card or an A4 PDF in a light or dark palette with Android's own Canvas,
 * StaticLayout and PdfDocument (no third-party library), and hands it to the share sheet through the FileProvider.
 */
object Exporter {
    private class Block(val text: String, val paint: TextPaint, val math: Boolean, val gapBefore: Float)

    private fun blocks(ctx: Context, doc: ExportDoc, t: ExportTheme, scale: Float): List<Block> {
        fun p(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * scale; this.color = color
            typeface = if (mono) Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL) else Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val out = ArrayList<Block>()
        out += Block(doc.title, p(20f, t.title, bold = true), false, 0f)
        if (doc.subtitle.isNotBlank()) out += Block(doc.subtitle, p(11f, t.muted), false, 2f)
        if (doc.input.isNotBlank()) {
            out += Block(ctx.getString(R.string.label_input), p(10.5f, t.muted, bold = true), false, 12f)
            out += Block(doc.input, p(13f, t.math, mono = true), true, 2f)
        }
        if (doc.result.isNotBlank()) {
            out += Block(ctx.getString(R.string.label_result), p(10.5f, t.muted, bold = true), false, 12f)
            out += Block(doc.result, p(16f, t.accent, bold = true, mono = true), true, 2f)
        }
        if (doc.steps.isNotEmpty()) {
            out += Block(ctx.getString(R.string.label_steps), p(10.5f, t.muted, bold = true), false, 14f)
            doc.steps.forEachIndexed { i, (text, math) ->
                if (text.isNotBlank()) out += Block("${i + 1}. $text", p(11.5f, t.text), false, 6f)
                if (math.isNotBlank()) out += Block(math, p(11.5f, t.math, mono = true), true, 2f)
            }
        }
        return out
    }

    private fun layout(b: Block, width: Int, rtl: Boolean): StaticLayout {
        // mathematics always reads left-to-right; prose follows the language
        val align = if (rtl && !b.math) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        return StaticLayout.Builder.obtain(b.text, 0, b.text.length, b.paint, width).setAlignment(align).setLineSpacing(0f, 1.12f).build()
    }

    private fun footer(ctx: Context) = ctx.getString(R.string.pdf_footer) + "  ·  " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())

    /** A 1080-px-wide card, as tall as its content (capped so very long solutions stay shareable). */
    fun renderPng(ctx: Context, doc: ExportDoc, theme: ExportTheme): Bitmap {
        val rtl = ctx.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val w = 1080; val scale = 2.6f; val outer = 48f; val pad = 56f
        val inner = (w - 2 * outer - 2 * pad).toInt()
        val ls = blocks(ctx, doc, theme, scale).map { it to layout(it, inner, rtl) }
        val foot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f * scale; color = theme.muted }
        val content = ls.sumOf { (b, l) -> (l.height + b.gapBefore * scale).toDouble() }.toFloat()
        val h = (outer * 2 + pad * 2 + content + 40f * scale).coerceAtMost(8000f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(theme.background)
        val card = RectF(outer, outer, w - outer, h - outer)
        c.drawRoundRect(card, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.card })
        c.drawRoundRect(card, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.rule; style = Paint.Style.STROKE; strokeWidth = 2f })
        // accent bar along the top of the card
        c.drawRoundRect(RectF(outer, outer, w - outer, outer + 14f), 7f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent })
        var y = outer + pad
        for ((b, l) in ls) {
            y += b.gapBefore * scale
            if (y + l.height > h - outer - pad - 30f * scale) break
            c.save(); c.translate(outer + pad, y); l.draw(c); c.restore()
            y += l.height
        }
        c.drawLine(outer + pad, h - outer - pad - 18f * scale, w - outer - pad, h - outer - pad - 18f * scale, Paint().apply { color = theme.rule; strokeWidth = 2f })
        c.drawText(footer(ctx), outer + pad, h - outer - pad, foot)
        return bmp
    }

    /** A4 pages (595 × 842 pt) in the same palette; long solutions continue on further pages. */
    fun renderPdf(ctx: Context, doc: ExportDoc, theme: ExportTheme): PdfDocument {
        val rtl = ctx.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val pw = 595; val ph = 842; val m = 48
        val pdf = PdfDocument()
        val foot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = theme.muted }
        var n = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, n).create())
        fun begin() { page.canvas.drawColor(theme.background); page.canvas.drawRect(0f, 0f, pw.toFloat(), 6f, Paint().apply { color = theme.accent }) }
        fun end() { page.canvas.drawText(footer(ctx) + "  ·  $n", m.toFloat(), (ph - 24).toFloat(), foot); pdf.finishPage(page) }
        begin()
        var y = m.toFloat()
        for (b in blocks(ctx, doc, theme, 1f)) {
            val l = layout(b, pw - 2 * m, rtl)
            y += b.gapBefore
            if (y + l.height > ph - m) { end(); n++; page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, n).create()); begin(); y = m.toFloat() }
            page.canvas.save(); page.canvas.translate(m.toFloat(), y); l.draw(page.canvas); page.canvas.restore()
            y += l.height
        }
        end()
        return pdf
    }

    fun write(ctx: Context, doc: ExportDoc, format: ExportFormat, theme: ExportTheme): File {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        // exports are only kept for sharing; anything older than a day is removed
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val f = File(dir, doc.fileStem(System.currentTimeMillis()) + "." + format.ext)
        when (format) {
            ExportFormat.PNG -> { val b = renderPng(ctx, doc, theme); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
            ExportFormat.PDF -> { val d = renderPdf(ctx, doc, theme); f.outputStream().use { d.writeTo(it) }; d.close() }
        }
        return f
    }

    suspend fun share(ctx: Context, doc: ExportDoc, format: ExportFormat, theme: ExportTheme) {
        val file = withContext(Dispatchers.Default) { write(ctx, doc, format, theme) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_SEND).setType(format.mime).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, doc.title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = android.content.ClipData.newRawUri(doc.title, uri)
        ctx.startActivity(Intent.createChooser(i, null))
    }
}
