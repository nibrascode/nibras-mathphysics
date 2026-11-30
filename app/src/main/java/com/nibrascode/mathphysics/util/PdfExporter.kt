package com.nibrascode.mathphysics.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.Step
import com.nibrascode.mathphysics.ui.common.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Builds an A4 PDF with Android's PdfDocument (no third-party library) and opens the share sheet. */
object PdfExporter {
    private const val W = 595; private const val H = 842; private const val M = 48

    suspend fun exportAndShare(ctx: Context, title: String, input: String, result: String, steps: List<Step>) {
        val file = withContext(Dispatchers.Default) { write(ctx, title, input, result, steps) }
        Toast.makeText(ctx, R.string.pdf_saved, Toast.LENGTH_SHORT).show()
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, null))
    }

    fun write(ctx: Context, title: String, input: String, result: String, steps: List<Step>): File {
        val doc = PdfDocument()
        val rtl = ctx.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val blocks = ArrayList<Pair<String, TextPaint>>()
        fun paint(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; isFakeBoldText = bold
            if (mono) typeface = android.graphics.Typeface.MONOSPACE
        }
        blocks += title to paint(20f, Color.rgb(31, 60, 136), bold = true)
        blocks += DateFormat.getDateTimeInstance().format(Date()) to paint(9f, Color.GRAY)
        blocks += ctx.getString(R.string.label_input) to paint(12f, Color.DKGRAY, bold = true)
        blocks += input to paint(12f, Color.BLACK, mono = true)
        blocks += ctx.getString(R.string.label_result) to paint(12f, Color.DKGRAY, bold = true)
        blocks += result to paint(13f, Color.BLACK, bold = true, mono = true)
        if (steps.isNotEmpty()) {
            blocks += ctx.getString(R.string.label_steps) to paint(12f, Color.DKGRAY, bold = true)
            steps.forEachIndexed { i, s ->
                blocks += "${i + 1}. ${Txt.step(ctx, s)}" to paint(11f, Color.BLACK)
                if (s.math.isNotBlank()) blocks += s.math to paint(10.5f, Color.rgb(60, 60, 60), mono = true)
            }
        }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var y = M.toFloat()
        val footer = paint(8f, Color.GRAY)
        fun finish() { page.canvas.drawText(ctx.getString(R.string.pdf_footer) + "  ·  $pageNo", M.toFloat(), (H - 24).toFloat(), footer); doc.finishPage(page) }
        for ((text, p) in blocks) {
            val mathBlock = p.typeface == android.graphics.Typeface.MONOSPACE
            val align = if (rtl && !mathBlock) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, W - 2 * M).setAlignment(align).build()
            if (y + layout.height > H - M) { finish(); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); y = M.toFloat() }
            page.canvas.save(); page.canvas.translate(M.toFloat(), y); layout.draw(page.canvas); page.canvas.restore()
            y += layout.height + 6
        }
        finish()
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val f = File(dir, "nibras-" + System.currentTimeMillis() + ".pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }
}
