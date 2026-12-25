package com.dianet.networkprint.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.dianet.core.db.PrintTemplateEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder

class PrintableCard(val username: String, val password: String, val posName: String?)

/** Computed card geometry (all in PDF points, 1pt = 1/72 inch). */
class CardLayout(val cardW: Float, val cardH: Float, val margin: Float, val hGap: Float, val vGap: Float)

object VoucherPdfGenerator {
    const val PAGE_W = 595   // A4
    const val PAGE_H = 842

    fun mmToPt(mm: Float): Float = mm * 72f / 25.4f

    fun layout(t: PrintTemplateEntity): CardLayout {
        val margin = mmToPt(t.outerMarginMm); val hg = mmToPt(t.horizontalGapMm); val vg = mmToPt(t.verticalGapMm)
        val w = (PAGE_W - 2 * margin - (t.columns - 1) * hg) / t.columns
        val h = (PAGE_H - 2 * margin - (t.rows - 1) * vg) / t.rows
        require(t.columns in 1..12 && t.rows in 1..40) { "عدد الأعمدة/الصفوف غير صالح" }
        require(w >= 20f && h >= 12f) { "حجم الكرت صغير جداً. قلّل الأعمدة/الصفوف أو الهوامش." }
        return CardLayout(w, h, margin, hg, vg)
    }

    fun cardsPerPage(t: PrintTemplateEntity) = t.columns * t.rows

    fun qrContent(t: PrintTemplateEntity, username: String): String = t.qrBaseUrl + URLEncoder.encode(username, "UTF-8")

    private fun matrix(content: String) = QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION_LEVEL to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8")
    )

    /** Number of QR modules per side (including the 1-module quiet zone) for a sample content. */
    fun qrModules(content: String): Int = try { matrix(content).width } catch (e: Exception) { 0 }

    /** Effective QR side in points after clamping to the card. */
    fun qrSizePt(t: PrintTemplateEntity, l: CardLayout): Float =
        mmToPt(t.qrSizeMm).coerceAtMost(minOf(l.cardW, l.cardH) * 0.95f).coerceAtLeast(mmToPt(4f))

    private fun parseColor(hex: String): Int = try { Color.parseColor(hex) } catch (e: Exception) { Color.BLACK }

    private fun drawFitted(c: Canvas, text: String, x: Float, baseline: Float, maxWidth: Float, size: Float, color: Int, bold: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        p.textSize = size
        val w = p.measureText(text)
        if (w > maxWidth && w > 0f) p.textSize = (size * maxWidth / w).coerceAtLeast(4f)
        c.drawText(text, x, baseline, p)
    }

    /** Draws ONE card at (x, y). Used by both the PDF and the on-screen preview, so they always match. */
    fun drawCard(c: Canvas, x: Float, y: Float, l: CardLayout, card: PrintableCard, t: PrintTemplateEntity, bg: Bitmap?) {
        val box = RectF(x, y, x + l.cardW, y + l.cardH)
        if (bg != null) {
            c.drawBitmap(bg, null, box, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val outline = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.3f; color = Color.LTGRAY }
        c.drawRect(box, outline)

        val color = parseColor(t.textColorHex)
        fun px(pct: Float) = x + l.cardW * pct / 100f
        fun py(pct: Float): Float { val hi = l.cardH - 1f; val lo = minOf(t.fontSizeSp, hi); return y + (l.cardH * pct / 100f).coerceIn(lo, hi) }
        val right = x + l.cardW - 2f

        val ux = px(t.userOffsetXPercent)
        drawFitted(c, card.username, ux, py(t.userOffsetYPercent), right - ux, t.fontSizeSp, color, true)
        if (t.showPassword) {
            val sx = px(t.passOffsetXPercent)
            drawFitted(c, card.password, sx, py(t.passOffsetYPercent), right - sx, t.fontSizeSp, color, false)
        }
        if (t.showPosName && !card.posName.isNullOrBlank()) {
            val sx = px(t.posOffsetXPercent)
            drawFitted(c, card.posName, sx, py(t.posOffsetYPercent), right - sx, t.fontSizeSp * 0.8f, color, false)
        }
        if (t.showQrCode) {
            val m = matrix(qrContent(t, card.username))
            val size = qrSizePt(t, l)
            val qx = (x + l.cardW * t.qrOffsetXPercent / 100f).coerceIn(x, x + l.cardW - size)
            val qy = (y + l.cardH * t.qrOffsetYPercent / 100f).coerceIn(y, y + l.cardH - size)
            c.drawRect(qx, qy, qx + size, qy + size, Paint().apply { this.color = Color.WHITE })
            val n = m.width
            val mod = size / n
            val path = Path()
            for (row in 0 until n) {
                var col = 0
                while (col < n) {
                    if (m.get(col, row)) {
                        val start = col
                        while (col < n && m.get(col, row)) col++
                        path.addRect(qx + start * mod, qy + row * mod, qx + col * mod, qy + (row + 1) * mod, Path.Direction.CW)
                    } else col++
                }
            }
            c.drawPath(path, Paint().apply { this.color = Color.BLACK; isAntiAlias = false })
        }
    }

    fun loadBackground(context: Context, uriText: String?): Bitmap? {
        if (uriText.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(uriText)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (e: Exception) { null }
    }

    /** Builds the PDF. BLOCKING: call from a background dispatcher. */
    fun generate(context: Context, cards: List<PrintableCard>, t: PrintTemplateEntity, outFile: File): File {
        require(cards.isNotEmpty()) { "لا توجد كروت للطباعة" }
        val l = layout(t)
        val bg = loadBackground(context, t.backgroundImageUri)
        val perPage = cardsPerPage(t)
        val doc = PdfDocument()
        try {
            var index = 0
            var pageNo = 0
            while (index < cards.size) {
                pageNo++
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                for (slot in 0 until perPage) {
                    if (index >= cards.size) break
                    val col = slot % t.columns
                    val row = slot / t.columns
                    val x = l.margin + col * (l.cardW + l.hGap)
                    val y = l.margin + row * (l.cardH + l.vGap)
                    drawCard(page.canvas, x, y, l, cards[index], t, bg)
                    index++
                }
                doc.finishPage(page)
            }
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { doc.writeTo(it) }
        } finally {
            doc.close()
            bg?.recycle()
        }
        return outFile
    }

    /** Renders one card to a bitmap for the on-screen preview (scale = pixels per point). */
    fun previewBitmap(context: Context, card: PrintableCard, t: PrintTemplateEntity, scale: Float = 4f): Bitmap {
        val l = layout(t)
        val bmp = Bitmap.createBitmap((l.cardW * scale).toInt().coerceAtLeast(1), (l.cardH * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.scale(scale, scale)
        val bg = loadBackground(context, t.backgroundImageUri)
        drawCard(c, 0f, 0f, l, card, t, bg)
        bg?.recycle()
        return bmp
    }
}
