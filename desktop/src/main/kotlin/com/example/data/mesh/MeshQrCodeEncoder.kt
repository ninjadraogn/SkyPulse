package com.example.data.mesh

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.awt.image.BufferedImage

/**
 * Zero-permission, offline QR code encoder powered by ZXing core for SkyPulse Desktop.
 * Renders compact `SKYPULSE2.` encrypted weather packets directly to a BufferedImage / ImageBitmap.
 */
object MeshQrCodeEncoder {
    fun encodeToBufferedImage(
        payload: String,
        sizePx: Int = 360,
        darkArgb: Int = 0xFF000000.toInt(),
        lightArgb: Int = 0xFFFFFFFF.toInt()
    ): BufferedImage? {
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
            val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    img.setRGB(x, y, if (matrix.get(x, y)) darkArgb else lightArgb)
                }
            }
            img
        }.getOrNull()
    }

    fun encodeToImageBitmap(payload: String, sizePx: Int = 360): ImageBitmap? =
        encodeToBufferedImage(payload, sizePx)?.toComposeImageBitmap()
}
