package com.kiyp.app

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.kiyp.app.data.sticker.TextMediaDeliveryMode
import com.kiyp.app.data.sticker.TextStickerRenderer
import java.io.File
import java.io.FileOutputStream
import java.net.URL

object CommitContentHelper {

    suspend fun commitSticker(
        context: Context,
        inputConnection: InputConnection?,
        editorInfo: EditorInfo?,
        stickerUriOrUrl: String
    ): Boolean {
        if (inputConnection == null || editorInfo == null) return false

        val packageName = editorInfo.packageName ?: ""
        val isInstagram = packageName.contains("instagram")
        val isWhatsApp = packageName.contains("whatsapp")

        // 1. Target app specific sticker conversion:
        // Instagram & Telegram use margin = 0 to avoid extra artificial borders around images.
        // WhatsApp requires margin = 16 for alpha transparency detection on full-frame images.
        val margin = if (isWhatsApp) 16 else 0
        val imageFile = convertTo512Sticker(context, stickerUriOrUrl, isInstagram, margin) ?: return false

        // 2. Get Content URI via FileProvider
        val contentUri: Uri = try {
            FileProvider.getUriForFile(context, "com.kiyp.app.fileprovider", imageFile)
        } catch (e: Exception) {
            return false
        }

        // 3. Log target app & supported MIME types
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(editorInfo)
        android.util.Log.d("CommitContentHelper", "Target app: $packageName, supported MIME types: ${mimeTypes.joinToString()}")

        // 4. Target app package-specific MIME type selection
        val mimeArray = when {
            isInstagram -> arrayOf("image/png")
            isWhatsApp -> arrayOf("image/webp", "image/png")
            else -> arrayOf("image/webp")
        }

        val description = ClipDescription("sticker", mimeArray)
        val inputContentInfo = InputContentInfoCompat(contentUri, description, null)

        var flags = 0
        if (Build.VERSION.SDK_INT >= 25) {
            flags = flags or InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
        }

        val opts = android.os.Bundle().apply {
            putBoolean("is_sticker", true)
            putBoolean("sticker", true)
            putString("android.intent.extra.TEXT", "sticker")
            putBoolean("com.google.android.inputmethod.latin.EXTRA_IS_STICKER", true)
            putString("com.instagram.extra.STICKER", "true")
            putString("type", "sticker")
        }

        return try {
            InputConnectionCompat.commitContent(
                inputConnection,
                editorInfo,
                inputContentInfo,
                flags,
                opts
            )
        } catch (e: Exception) {
            android.util.Log.e("CommitContentHelper", "Error committing sticker to $packageName", e)
            false
        }
    }

    private suspend fun convertTo512Sticker(
        context: Context,
        input: String,
        usePng: Boolean,
        margin: Int
    ): File? = withContext(Dispatchers.IO) {
        try {
            val imagesDir = File(context.cacheDir, "images")
            if (!imagesDir.exists()) imagesDir.mkdirs()
            val ext = if (usePng) "png" else "webp"
            val imageFile = File(imagesDir, "sticker_${System.currentTimeMillis()}.$ext")

            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val originalBitmap: Bitmap? = if (input.startsWith("http://") || input.startsWith("https://")) {
                val url = URL(input)
                url.openStream().use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }
            } else {
                val uri = Uri.parse(input)
                if (uri.scheme == "content") {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                } else {
                    val path = uri.path ?: input
                    val file = File(path)
                    if (file.exists()) {
                        BitmapFactory.decodeFile(file.absolutePath, options)
                    } else null
                }
            }

            if (originalBitmap == null) return@withContext null

            // Scale & center inside a 512x512 transparent canvas
            val targetSize = 512
            val maxImageSize = targetSize - (margin * 2)

            val stickerBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(stickerBitmap)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

            val srcWidth = originalBitmap.width
            val srcHeight = originalBitmap.height
            val scale = Math.min(maxImageSize.toFloat() / srcWidth, maxImageSize.toFloat() / srcHeight)

            val destWidth = (srcWidth * scale).toInt()
            val destHeight = (srcHeight * scale).toInt()
            val left = (targetSize - destWidth) / 2
            val top = (targetSize - destHeight) / 2

            val destRect = Rect(left, top, left + destWidth, top + destHeight)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(originalBitmap, null, destRect, paint)

            FileOutputStream(imageFile).use { out ->
                if (usePng) {
                    stickerBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        stickerBitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, out)
                    } else {
                        @Suppress("DEPRECATION")
                        bitmapCompressWebp(stickerBitmap, out)
                    }
                }
            }

            if (originalBitmap != stickerBitmap) {
                originalBitmap.recycle()
            }
            stickerBitmap.recycle()

            imageFile
        } catch (e: Exception) {
            android.util.Log.e("CommitContentHelper", "Error converting to 512x512 sticker", e)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun bitmapCompressWebp(bitmap: Bitmap, out: FileOutputStream) {
        bitmap.compress(Bitmap.CompressFormat.WEBP, 100, out)
    }

    private fun copyStickerToClipboard(context: Context, uri: Uri, isInstagram: Boolean = false) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newUri(context.contentResolver, "sticker", uri)
            cm.setPrimaryClip(clip)
            val msg = if (isInstagram) "Sticker copied for Instagram - tap Paste" else "Sticker copied to clipboard - tap Paste"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "App does not support direct sticker paste", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun commitImage(
        context: Context,
        inputConnection: InputConnection?,
        editorInfo: EditorInfo?,
        imageUrl: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val imagesDir = File(context.cacheDir, "images")
            if (!imagesDir.exists()) imagesDir.mkdirs()
            val file = File(imagesDir, "img_${System.currentTimeMillis()}.png")

            val url = URL(imageUrl)
            url.openStream().use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }

            val contentUri = FileProvider.getUriForFile(context, "com.kiyp.app.fileprovider", file)
            withContext(Dispatchers.Main) {
                commitLocalImage(context, inputConnection, editorInfo, contentUri)
            }
        } catch (e: Exception) {
            android.util.Log.e("CommitContentHelper", "Error committing image", e)
            false
        }
    }

    fun commitLocalImage(
        context: Context,
        inputConnection: InputConnection?,
        editorInfo: EditorInfo?,
        imageUri: Uri
    ): Boolean {
        if (inputConnection == null || editorInfo == null) return false

        // Check supported MIME types in target app editor
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(editorInfo)
        var supported = mimeTypes.isEmpty()
        for (mimeType in mimeTypes) {
            if (ClipDescription.compareMimeTypes(mimeType, "image/png") || 
                ClipDescription.compareMimeTypes(mimeType, "image/*") ||
                ClipDescription.compareMimeTypes(mimeType, "image/jpeg") ||
                ClipDescription.compareMimeTypes(mimeType, "image/webp")) {
                supported = true
                break
            }
        }

        if (!supported) {
            Toast.makeText(context, "App does not support sending images here", Toast.LENGTH_SHORT).show()
            return false
        }

        // Resolve content URI
        val targetUri: Uri = if (imageUri.scheme == "content") {
            imageUri
        } else {
            val path = imageUri.path ?: return false
            val file = File(path)
            if (!file.exists()) {
                Toast.makeText(context, "Image file not found", Toast.LENGTH_SHORT).show()
                return false
            }
            try {
                FileProvider.getUriForFile(context, "com.kiyp.app.fileprovider", file)
            } catch (e: Exception) {
                imageUri
            }
        }

        val resolvedMime = try {
            context.contentResolver.getType(targetUri) ?: "image/png"
        } catch (e: Exception) {
            "image/png"
        }

        val inputContentInfo = InputContentInfoCompat(
            targetUri,
            ClipDescription("Kiyp Image", arrayOf(resolvedMime, "image/png", "image/jpeg")),
            null
        )

        var flags = 0
        if (Build.VERSION.SDK_INT >= 25) {
            flags = flags or InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
        }

        val success = InputConnectionCompat.commitContent(
            inputConnection,
            editorInfo,
            inputContentInfo,
            flags,
            null
        )
        
        if (!success) {
            Toast.makeText(context, "App does not support pasting images directly", Toast.LENGTH_SHORT).show()
        }
        
        return success
    }

    suspend fun commitTextAsMedia(
        context: Context,
        inputConnection: InputConnection?,
        editorInfo: EditorInfo?,
        text: String
    ): Boolean {
        if (inputConnection == null || editorInfo == null) return false
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false

        val packageName = editorInfo.packageName ?: ""
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(editorInfo)
        val mode = TextStickerRenderer.resolveDeliveryMode(packageName, mimeTypes)
        val isWhatsApp = packageName.contains("whatsapp", ignoreCase = true)

        val file = withContext(Dispatchers.IO) {
            TextStickerRenderer.renderToFile(context, trimmed, mode, isWhatsApp)
        } ?: return false

        val contentUri = try {
            FileProvider.getUriForFile(context, "com.kiyp.app.fileprovider", file)
        } catch (e: Exception) {
            android.util.Log.e("CommitContentHelper", "Failed to get FileProvider URI", e)
            return false
        }

        if (mode == TextMediaDeliveryMode.WHITE_CARD_IMAGE) {
            return commitLocalImage(context, inputConnection, editorInfo, contentUri)
        }

        val mimeArray = if (isWhatsApp) {
            arrayOf("image/webp", "image/png")
        } else {
            arrayOf("image/webp")
        }

        val description = ClipDescription("sticker", mimeArray)
        val inputContentInfo = InputContentInfoCompat(contentUri, description, null)

        var flags = 0
        if (Build.VERSION.SDK_INT >= 25) {
            flags = flags or InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
        }

        val opts = android.os.Bundle().apply {
            putBoolean("is_sticker", true)
            putBoolean("sticker", true)
            putString("android.intent.extra.TEXT", "sticker")
            putBoolean("com.google.android.inputmethod.latin.EXTRA_IS_STICKER", true)
            putString("type", "sticker")
        }

        val committed = try {
            InputConnectionCompat.commitContent(
                inputConnection,
                editorInfo,
                inputContentInfo,
                flags,
                opts
            )
        } catch (e: Exception) {
            android.util.Log.e("CommitContentHelper", "Error committing quick text sticker to $packageName", e)
            false
        }

        if (!committed) {
            Toast.makeText(context, "App does not support sticker paste here", Toast.LENGTH_SHORT).show()
        }
        return committed
    }
}
