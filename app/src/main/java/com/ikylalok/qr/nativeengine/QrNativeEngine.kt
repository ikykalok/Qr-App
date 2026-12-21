package com.ikylalok.qr.nativeengine

import android.graphics.Bitmap
import com.ikylalok.qr.ui.studio.OutputFormat
import com.ikylalok.qr.ui.studio.ReadabilityReport
import com.ikylalok.qr.ui.studio.ReadabilityStatus
import com.ikylalok.qr.ui.studio.StudioState
import com.ikylalok.qr.ui.studio.SubjectShape
import java.io.File
import java.nio.ByteBuffer

data class QrMatrixInfo(
    val size: Int,
    val normalizedPayload: String,
)

object QrNativeEngine {
    init {
        System.loadLibrary("qr_native_engine")
    }

    private external fun nativeGetQrMatrixInfo(payload: String): String
    private external fun nativeSetSourceImage(rgbaBuffer: ByteBuffer, width: Int, height: Int): Boolean
    private external fun nativeClearSourceImage()
    private external fun nativeRenderQrPreview(
        payload: String,
        outBuffer: ByteBuffer,
        outSize: Int,
        floatParams: FloatArray,
        intParams: IntArray,
        hasImage: Boolean,
        drawOutline: Boolean,
        introTime: Float,
    ): Float

    private external fun nativeExportQrPng(
        payload: String,
        outPath: String,
        targetSize: Int,
        floatParams: FloatArray,
        intParams: IntArray,
        hasImage: Boolean,
    ): String

    private external fun nativeValidateQrReadability(
        payload: String,
        floatParams: FloatArray,
        intParams: IntArray,
        hasImage: Boolean,
        risk: Float,
    ): String

    private fun StudioState.toFloatArray(): FloatArray = floatArrayOf(
        zoom,
        posX,
        posY,
        brightness,
        contrast,
        saturation,
        opacity,
        subjectX,
        subjectY,
        subjectWidth,
        subjectHeight,
        softEdge,
        dotsOnSubject,
        dotsOnBackground,
        scanProtection,
    )

    private fun StudioState.toIntArray(): IntArray = intArrayOf(
        when (subjectShape) {
            SubjectShape.ELLIPSE -> 0
            SubjectShape.RECTANGLE -> 1
            SubjectShape.OFF -> 2
        },
        when (format) {
            OutputFormat.CARD -> 0
            OutputFormat.STAMP -> 1
        },
    )

    fun getMatrixInfo(payload: String): Result<QrMatrixInfo> {
        val raw = nativeGetQrMatrixInfo(payload)
        val parts = raw.split('\n', limit = 3)
        return if (parts.isNotEmpty() && parts[0] == "OK" && parts.size >= 3) {
            val size = parts[1].toIntOrNull() ?: return Result.failure(IllegalStateException("Invalid matrix size"))
            Result.success(QrMatrixInfo(size = size, normalizedPayload = parts[2]))
        } else {
            val msg = parts.getOrNull(1) ?: "Content is too long for QR code"
            Result.failure(IllegalArgumentException(msg))
        }
    }

    fun setSourceImageFromBitmap(bitmap: Bitmap): Boolean {
        val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        val w = argb.width
        val h = argb.height
        val buffer = ByteBuffer.allocateDirect(w * h * 4)
        argb.copyPixelsToBuffer(buffer)
        buffer.rewind()
        val ok = nativeSetSourceImage(buffer, w, h)
        if (argb !== bitmap) {
            argb.recycle()
        }
        return ok
    }

    fun clearSourceImage() {
        nativeClearSourceImage()
    }

    fun renderPreviewIntoBitmap(
        payload: String,
        reusableBuffer: ByteBuffer,
        targetBitmap: Bitmap,
        state: StudioState,
        hasImage: Boolean,
        drawOutline: Boolean,
        introTime: Float = -1f,
    ): Float {
        reusableBuffer.clear()
        val risk = nativeRenderQrPreview(
            payload = payload,
            outBuffer = reusableBuffer,
            outSize = targetBitmap.width,
            floatParams = state.toFloatArray(),
            intParams = state.toIntArray(),
            hasImage = hasImage,
            drawOutline = drawOutline,
            introTime = introTime,
        )
        if (risk >= 0f) {
            reusableBuffer.rewind()
            targetBitmap.copyPixelsFromBuffer(reusableBuffer)
        }
        return risk
    }

    fun exportPngToFile(
        payload: String,
        outFile: File,
        targetSize: Int,
        state: StudioState,
        hasImage: Boolean,
    ): Result<Unit> {
        val res = nativeExportQrPng(
            payload = payload,
            outPath = outFile.absolutePath,
            targetSize = targetSize,
            floatParams = state.toFloatArray(),
            intParams = state.toIntArray(),
            hasImage = hasImage,
        )
        return if (res == "OK") {
            Result.success(Unit)
        } else {
            val msg = res.substringAfter('\n', "Export failed")
            Result.failure(IllegalStateException(msg))
        }
    }

    fun validateReadability(
        payload: String,
        state: StudioState,
        hasImage: Boolean,
        risk: Float,
    ): ReadabilityReport {
        val raw = nativeValidateQrReadability(
            payload = payload,
            floatParams = state.toFloatArray(),
            intParams = state.toIntArray(),
            hasImage = hasImage,
            risk = risk,
        )
        val parts = raw.split('\n', limit = 3)
        val status = when (parts.getOrNull(0)) {
            "bad" -> ReadabilityStatus.BAD
            "warn" -> ReadabilityStatus.WARN
            else -> ReadabilityStatus.GOOD
        }
        return ReadabilityReport(
            status = status,
            label = parts.getOrNull(1) ?: "",
            detail = parts.getOrNull(2) ?: "",
        )
    }
}
