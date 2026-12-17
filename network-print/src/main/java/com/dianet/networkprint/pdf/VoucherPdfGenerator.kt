package com.dianet.networkprint.pdf

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.dianet.core.db.PrintTemplateEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

data class PrintableVoucher(
    val username: String,
    val password: String,
    val profileName: String,
    val posName: String?
)

object VoucherPdfGenerator {
    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val MM_TO_PT = 2.83465f

    fun generateDefaultPdfName(profile: String, count: Int, prefix: String?, dateStr: String): String {
        val cleanProfile = profile.trim()
        val profileTag = if (cleanProfile.lastOrNull()?.isLetter() == true) cleanProfile else "${cleanProfile}R"
        val prefixTag = if (prefix.isNullOrBlank()) "N" else prefix.trim()
        return "${profileTag}_${count}_${prefixTag}_${dateStr}.pdf"
    }

    fun buildPdfFile(
        context: Context,
        fileName: String,
        template: PrintTemplateEntity,
        vouchers: List<PrintableVoucher>,
        allowPosOnCard: Boolean
    ): File {
        val dir = File(context.filesDir, "vouchers_pdf").apply { mkdirs() }
        val safeName = if (fileName.endsWith(".pdf", true)) fileName else "$fileName.pdf"
        val outFile = File(dir, safeName)

        val bgBitmap: Bitmap? = template.backgroundImageUri?.let { uriStr ->
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }

        val doc = PdfDocument()
        val cols = template.columns.coerceAtLeast(1)
        val rows = template.rows.coerceAtLeast(1)
        val perPage = cols * rows

        val outerPt = template.outerMarginMm * MM_TO_PT
        val gapXPt = template.horizontalGapMm * MM_TO_PT
        val gapYPt = template.verticalGapMm * MM_TO_PT

        val usableW = A4_WIDTH_PT - (outerPt * 2f) - (gapXPt * (cols - 1))
        val usableH = A4_HEIGHT_PT - (outerPt * 2f) - (gapYPt * (rows - 1))
        val cardW = (usableW / cols).coerceAtLeast(20f)
        val cardH = (usableH / rows).coerceAtLeast(14f)

        val borderPaint = Paint().apply {
            color = Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = runCatching { Color.parseColor(template.textColorHex) }.getOrElse { Color.BLACK }
            textSize = template.fontSizeSp
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPaint.color
            textSize = (template.fontSizeSp * 0.72f).coerceAtLeast(6f)
        }

        val pages = vouchers.chunked(perPage).ifEmpty { listOf(emptyList()) }
        pages.forEachIndexed { pageIndex, pageItems ->
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageIndex + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            // ط·ط¨ظ‚ط© ط§ظ„ط®ظ„ظپظٹط© ط£ظˆظ„ط§ظ‹ ظ…ط¹ط²ظˆظ„ط© طھظ…ط§ظ…ط§ظ‹ ط¹ظ† ط·ط¨ظ‚ط© ط§ظ„ظ†طµظˆطµ
            pageItems.forEachIndexed { idx, _ ->
                val r = idx / cols
                val c = idx % cols
                val left = outerPt + c * (cardW + gapXPt)
                val top = outerPt + r * (cardH + gapYPt)
                val rect = RectF(left, top, left + cardW, top + cardH)
                if (bgBitmap != null) canvas.drawBitmap(bgBitmap, null, rect, null)
                else canvas.drawRect(rect, borderPaint)
            }

            // ط·ط¨ظ‚ط© ط§ظ„ظ†طµظˆطµ ظˆ QR Code
            pageItems.forEachIndexed { idx, v ->
                val r = idx / cols
                val c = idx % cols
                val left = outerPt + c * (cardW + gapXPt)
                val top = outerPt + r * (cardH + gapYPt)

                val ux = left + cardW * (template.userOffsetXPercent / 100f)
                val uy = top + cardH * (template.userOffsetYPercent / 100f)
                canvas.drawText(v.username, ux, uy, textPaint)

                if (template.showPassword) {
                    val px = left + cardW * (template.passOffsetXPercent / 100f)
                    val py = top + cardH * (template.passOffsetYPercent / 100f)
                    canvas.drawText(v.password, px, py, subPaint)
                }

                if (allowPosOnCard && template.showPosName && !v.posName.isNullOrBlank()) {
                    val sx = left + cardW * (template.posOffsetXPercent / 100f)
                    val sy = top + cardH * (template.posOffsetYPercent / 100f)
                    canvas.drawText(v.posName, sx, sy, subPaint)
                }

                if (template.showQrCode) {
                    val qrSize = (minOf(cardW, cardH) * 0.36f).toInt().coerceIn(18, 72)
                    val qx = left + cardW * (template.qrOffsetXPercent / 100f)
                    val qy = top + cardH * (template.qrOffsetYPercent / 100f)
                    val qrBmp = createQrBitmap("${template.qrBaseUrl}${v.username}", qrSize)
                    canvas.drawBitmap(qrBmp, qx, qy, null)
                }
            }
            doc.finishPage(page)
        }

        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    private fun createQrBitmap(content: String, sizePx: Int): Bitmap {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }
}