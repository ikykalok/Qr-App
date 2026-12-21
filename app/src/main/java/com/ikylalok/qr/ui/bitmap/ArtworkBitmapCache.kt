package com.ikylalok.qr.ui.bitmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.exifinterface.media.ExifInterface
import com.ikylalok.qr.data.ArtworkItem
import com.ikylalok.qr.data.ArtworksCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

object ArtworkBitmapCache {
    // Cache all 222 280x280 thumbnails (~310KB raw each -> ~69MB max, or keep 222 cleanly via soft/LRU ~80MB)
    private val thumbCache = object : LruCache<Int, ImageBitmap>(222) {
        override fun sizeOf(key: Int, value: ImageBitmap): Int = 1
    }

    private val galleryCache = object : LruCache<Int, ImageBitmap>(12) {
        override fun sizeOf(key: Int, value: ImageBitmap): Int = 1
    }

    fun getThumbImmediate(artworkId: Int): ImageBitmap? = thumbCache.get(artworkId)

    suspend fun loadThumb(context: Context, artwork: ArtworkItem): ImageBitmap? {
        thumbCache.get(artwork.id)?.let { return it }
        return withContext(Dispatchers.IO) {
            thumbCache.get(artwork.id)?.let { return@withContext it }
            val bmp = decodeAssetBitmap(context, artwork.thumbAssetPath) ?: return@withContext null
            val rounded = createRoundedThumb(bmp, cornerFraction = 0.075f)
            val img = rounded.asImageBitmap()
            thumbCache.put(artwork.id, img)
            img
        }
    }

    suspend fun loadGallery(context: Context, artwork: ArtworkItem): ImageBitmap? {
        galleryCache.get(artwork.id)?.let { return it }
        return withContext(Dispatchers.IO) {
            galleryCache.get(artwork.id)?.let { return@withContext it }
            val bmp = decodeAssetBitmap(context, artwork.galleryAssetPath) ?: return@withContext null
            val img = bmp.asImageBitmap()
            galleryCache.put(artwork.id, img)
            img
        }
    }

    suspend fun preloadGalleryNeighbors(context: Context, activeIndex: Int) {
        val total = ArtworksCatalog.artworks.size
        val offsets = intArrayOf(-1, 1, 2)
        withContext(Dispatchers.IO) {
            for (off in offsets) {
                val idx = ((activeIndex + off) % total + total) % total
                val art = ArtworksCatalog.artworks[idx]
                if (galleryCache.get(art.id) == null) {
                    decodeAssetBitmap(context, art.galleryAssetPath)?.let { bmp ->
                        galleryCache.put(art.id, bmp.asImageBitmap())
                    }
                }
            }
        }
    }

    suspend fun loadRawArtworkBitmap(context: Context, artwork: ArtworkItem): Bitmap? =
        withContext(Dispatchers.IO) {
            decodeAssetBitmap(context, artwork.rawAssetPath)
        }

    suspend fun loadUserPhotoBitmap(context: Context, uri: Uri, maxDim: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return@withContext null

            var sampleSize = 1
            while (rawW / sampleSize > maxDim * 2 || rawH / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val rotationDeg = try {
                resolver.openInputStream(uri)?.use { exifStream ->
                    val exif = ExifInterface(exifStream)
                    when (exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            } catch (_: Exception) {
                0f
            }

            val scale = minOf(1f, maxDim.toFloat() / max(decoded.width, decoded.height))
            if (rotationDeg == 0f && scale >= 0.999f && decoded.config == Bitmap.Config.ARGB_8888) {
                return@withContext decoded
            }

            val matrix = Matrix().apply {
                if (scale < 0.999f) postScale(scale, scale)
                if (rotationDeg != 0f) postRotate(rotationDeg)
            }
            val transformed = Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                matrix,
                true,
            )
            if (transformed !== decoded) {
                decoded.recycle()
            }
            if (transformed.config == Bitmap.Config.ARGB_8888) {
                transformed
            } else {
                transformed.copy(Bitmap.Config.ARGB_8888, false).also { transformed.recycle() }
            }
        }

    private fun createRoundedThumb(src: Bitmap, cornerFraction: Float): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = minOf(w, h) * cornerFraction
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        src.recycle()
        return out
    }

    private fun decodeAssetBitmap(context: Context, assetPath: String): Bitmap? {
        return try {
            context.assets.open(assetPath).use { input ->
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeStream(input, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }
}
