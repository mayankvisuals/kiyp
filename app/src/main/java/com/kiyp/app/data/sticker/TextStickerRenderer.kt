package com.kiyp.app.data.sticker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.view.inputmethod.EditorInfoCompat
import java.io.File
import java.io.FileOutputStream

enum class TextMediaDeliveryMode {
    TRANSPARENT_STICKER,
    WHITE_CARD_IMAGE
}

/**
 * Generates chat-ready text stickers (transparent WebP for WhatsApp/Telegram)
 * and high-contrast image cards (white background + black text PNG for Instagram).
 */
object TextStickerRenderer {

    private const val STICKER_SIZE_PX = 512
    private const val CARD_SIZE_PX = 640
    private const val MAX_CACHED_GENERATED_FILES = 15

    fun resolveDeliveryMode(
        packageName: String?,
        supportedMimeTypes: Array<String>? = null
    ): TextMediaDeliveryMode {
        val pkg = packageName.orEmpty().lowercase()
        if (pkg.contains("instagram")) {
            return TextMediaDeliveryMode.WHITE_CARD_IMAGE
        }
        if (pkg.contains("whatsapp") ||
            pkg.contains("telegram") ||
            pkg.contains("nekogram")
        ) {
            return TextMediaDeliveryMode.TRANSPARENT_STICKER
        }

        if (!supportedMimeTypes.isNullOrEmpty()) {
            val supportsWebp = supportedMimeTypes.any {
                it.equals("image/webp", ignoreCase = true)
            }
            if (supportsWebp) {
                return TextMediaDeliveryMode.TRANSPARENT_STICKER
            }
            return TextMediaDeliveryMode.WHITE_CARD_IMAGE
        }

        return TextMediaDeliveryMode.TRANSPARENT_STICKER
    }

    fun isInstagramPackage(packageName: String?): Boolean {
        return packageName.orEmpty().lowercase().contains("instagram")
    }

    fun renderBitmap(
        rawText: String,
        mode: TextMediaDeliveryMode,
        isWhatsApp: Boolean = false
    ): Bitmap? {
        val text = rawText.trim()
        if (text.isEmpty()) return null

        val canvasSize = if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) {
            STICKER_SIZE_PX
        } else {
            CARD_SIZE_PX
        }

        val outerPadding = when {
            mode == TextMediaDeliveryMode.WHITE_CARD_IMAGE -> 64
            isWhatsApp -> 44
            else -> 36
        }

        val maxBoxWidth = (canvasSize - outerPadding * 2).coerceAtLeast(100)
        val maxBoxHeight = (canvasSize - outerPadding * 2).coerceAtLeast(100)

        val typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.typeface = typeface
            color = if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) Color.WHITE else Color.BLACK
        }

        val minSize = 20f
        val maxSize = if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) 128f else 108f
        val tokens = text.split(Regex("\\s+")).filter { it.isNotEmpty() }

        var low = minSize
        var high = maxSize
        var bestSize = minSize

        // Binary search the largest font size that fits comfortably without mid-word breaks
        repeat(16) {
            val mid = (low + high) * 0.5f
            val strokePad = if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) (mid * 0.30f).toInt() else 0
            val availW = (maxBoxWidth - strokePad).coerceAtLeast(60)
            val availH = (maxBoxHeight - strokePad).coerceAtLeast(60)

            textPaint.textSize = mid
            val widestToken = tokens.maxOfOrNull { textPaint.measureText(it) } ?: 0f
            if (widestToken > availW) {
                high = mid
            } else {
                val layout = buildStaticLayout(text, textPaint, availW)
                if (layout.height <= availH) {
                    bestSize = mid
                    low = mid
                } else {
                    high = mid
                }
            }
        }

        val strokePad = if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) (bestSize * 0.30f).toInt() else 0
        val finalAvailW = (maxBoxWidth - strokePad).coerceAtLeast(60)

        val bitmap = Bitmap.createBitmap(canvasSize, canvasSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        } else {
            canvas.drawColor(Color.WHITE)
        }

        textPaint.textSize = bestSize
        val fillLayout = buildStaticLayout(text, textPaint, finalAvailW)
        val offsetX = (canvasSize - finalAvailW) * 0.5f
        val offsetY = (canvasSize - fillLayout.height) * 0.5f

        canvas.save()
        canvas.translate(offsetX, offsetY)

        if (mode == TextMediaDeliveryMode.TRANSPARENT_STICKER) {
            // Crisp dark outline + subtle shadow keeps white sticker text legible on light & dark wallpapers
            val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                this.typeface = typeface
                textSize = bestSize
                style = Paint.Style.STROKE
                strokeWidth = (bestSize * 0.14f).coerceIn(4f, 16f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(235, 18, 18, 24)
                setShadowLayer((bestSize * 0.08f).coerceIn(2f, 8f), 0f, 3f, Color.argb(120, 0, 0, 0))
            }
            val strokeLayout = buildStaticLayout(text, strokePaint, finalAvailW)
            strokeLayout.draw(canvas)
        }

        fillLayout.draw(canvas)
        canvas.restore()

        return bitmap
    }

    fun renderToFile(
        context: Context,
        rawText: String,
        mode: TextMediaDeliveryMode,
        isWhatsApp: Boolean = false
    ): File? {
        val bitmap = renderBitmap(rawText, mode, isWhatsApp) ?: return null
        return try {
            val imagesDir = File(context.cacheDir, "images")
            if (!imagesDir.exists()) imagesDir.mkdirs()
            pruneOldGeneratedFiles(imagesDir)

            val isPng = mode == TextMediaDeliveryMode.WHITE_CARD_IMAGE
            val prefix = if (isPng) "quick_img_" else "quick_sticker_"
            val ext = if (isPng) "png" else "webp"
            val outFile = File(imagesDir, "$prefix${System.currentTimeMillis()}.$ext")

            FileOutputStream(outFile).use { out ->
                if (isPng) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, out)
                    } else {
                        @Suppress("DEPRECATION")
                        bitmap.compress(Bitmap.CompressFormat.WEBP, 100, out)
                    }
                }
            }
            outFile
        } catch (e: Exception) {
            android.util.Log.e("TextStickerRenderer", "Failed to save rendered sticker/image", e)
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .build()
    }

    private fun pruneOldGeneratedFiles(dir: File) {
        val files = dir.listFiles { _, name ->
            name.startsWith("quick_sticker_") || name.startsWith("quick_img_")
        } ?: return
        if (files.size <= MAX_CACHED_GENERATED_FILES) return
        files.sortBy { it.lastModified() }
        val deleteCount = files.size - MAX_CACHED_GENERATED_FILES
        for (i in 0 until deleteCount) {
            files[i].delete()
        }
    }

    fun supportsQuickMedia(editorInfo: android.view.inputmethod.EditorInfo?): Boolean {
        if (editorInfo == null) return false
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(editorInfo)
        if (mimeTypes.isEmpty()) return true
        return mimeTypes.any {
            it.equals("image/webp", ignoreCase = true) ||
                it.equals("image/png", ignoreCase = true) ||
                it.equals("image/jpeg", ignoreCase = true) ||
                it.equals("image/*", ignoreCase = true)
        }
    }
}
