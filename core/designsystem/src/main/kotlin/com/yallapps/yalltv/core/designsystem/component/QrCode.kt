package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.yallapps.yalltv.core.designsystem.theme.YallShapes

/**
 * Black-on-white QR code (readable by any phone camera). Encoding happens on device; nothing is
 * sent anywhere. Renders nothing if [content] cannot be encoded.
 */
@Composable
fun QrCode(content: String, contentDescription: String, modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val matrix = remember(content) { encodeQr(content) } ?: return
    Canvas(
        modifier
            .size(size)
            .background(Color.White, YallShapes.medium)
            .padding(12.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        val cell = this.size.width / matrix.width
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix[x, y]) drawRect(Color.Black, topLeft = Offset(x * cell, y * cell), size = Size(cell, cell))
            }
        }
    }
}

internal fun encodeQr(content: String): BitMatrix? = try {
    QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
} catch (e: WriterException) {
    null
} catch (e: IllegalArgumentException) {
    null
}
