package com.example.qr

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.VehicleEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object QrCodeGenerator {

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 600,
        foregroundColor: Int = Color.parseColor("#111827"),
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        val trimmed = content.trim()
        if (trimmed.isEmpty() || sizePx <= 0) return null

        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val bitMatrix = QRCodeWriter().encode(
                trimmed,
                BarcodeFormat.QR_CODE,
                sizePx,
                sizePx,
                hints
            )
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun generatePrintableCardBitmap(vehicle: VehicleEntity): Bitmap? {
        val qrValue = vehicle.qrCode.ifBlank { "WIT-${vehicle.registrationNumber}" }
        val qrPayload = VehicleDeepLink.buildUri(qrValue).ifEmpty { qrValue }
        val qrBitmap = generateQrBitmap(qrPayload, sizePx = 680) ?: return null

        val cardWidth = 960
        val cardHeight = 1240
        val bitmap = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Card background
        canvas.drawColor(Color.WHITE)

        // Outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(24f, 24f, cardWidth - 24f, cardHeight - 24f), 36f, 36f, borderPaint)

        // Navy header strip
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#15273B")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(24f, 24f, cardWidth - 24f, 154f), 36f, 36f, headerPaint)
        canvas.drawRect(24f, 110f, cardWidth - 24f, 154f, headerPaint)

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("WAIVER IT  ·  VEHICLE QR", cardWidth / 2f, 104f, headerTextPaint)

        // Draw QR bitmap centered
        val qrLeft = (cardWidth - qrBitmap.width) / 2f
        val qrTop = 200f
        canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)

        // Registration Plate Label
        val regPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 64f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(vehicle.registrationNumber, cardWidth / 2f, 975f, regPaint)

        // Vehicle Year / Make / Model
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "${vehicle.year} ${vehicle.make} ${vehicle.model}",
            cardWidth / 2f,
            1042f,
            subtitlePaint
        )

        // QR Code identifier footer (ellipsized safely if a long external URL sticker is assigned)
        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val footerText = ellipsizeToWidth("QR: $qrValue", codePaint, cardWidth - 112f)
        canvas.drawText(footerText, cardWidth / 2f, 1106f, codePaint)

        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Scan with phone camera or Waiver It", cardWidth / 2f, 1166f, hintPaint)

        qrBitmap.recycle()
        return bitmap
    }

    suspend fun shareVehicleQrCard(context: Context, vehicle: VehicleEntity): Boolean {
        val imageFile = withContext(Dispatchers.IO) {
            val cardBitmap = generatePrintableCardBitmap(vehicle) ?: return@withContext null
            try {
                val qrDir = File(context.cacheDir, "qr_codes").apply { mkdirs() }
                val safeReg = vehicle.registrationNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val file = File(qrDir, "waiver_it_qr_$safeReg.png")
                FileOutputStream(file).use { out ->
                    cardBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                file
            } catch (_: Exception) {
                null
            } finally {
                cardBitmap.recycle()
            }
        } ?: return false

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                context.getString(R.string.share_qr_subject, vehicle.registrationNumber)
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(
            shareIntent,
            context.getString(R.string.share_qr_chooser_title)
        )
        context.startActivity(chooser)
        return true
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidthPx: Float): String {
        if (paint.measureText(text) <= maxWidthPx) return text
        val ellipsis = "…"
        val count = paint.breakText(text, true, (maxWidthPx - paint.measureText(ellipsis)).coerceAtLeast(0f), null)
        return if (count <= 0) ellipsis else text.substring(0, count).trimEnd() + ellipsis
    }
}
