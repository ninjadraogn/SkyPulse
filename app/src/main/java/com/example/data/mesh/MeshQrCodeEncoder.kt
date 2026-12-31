package com.example.data.mesh

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Zero-permission, offline QR code encoder powered by ZXing core.
 * Renders compact `SKYPULSE2.` encrypted weather packets or anonymized sharing hints
 * directly to a high-contrast Bitmap with no camera, network, or cloud dependency.
 */
object MeshQrCodeEncoder {
    fun encodeToBitmap(
        payload: String,
        sizePx: Int = 512,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE
    ): Bitmap? {
        val clean = payload.trim()
        if (clean.isEmpty() || clean.length > 1800) return null
        val safeSize = sizePx.coerceIn(192, 1024)
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(
                clean,
                BarcodeFormat.QR_CODE,
                safeSize,
                safeSize,
                hints
            )
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
                }
            }
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }
}
