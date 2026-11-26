package com.kiyp.app.data.sticker

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions

object StickerEngine {

    fun removeBackground(bitmap: Bitmap, callback: (Bitmap?) -> Unit) {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
            
        val segmenter = SubjectSegmentation.getClient(options)
        val image = InputImage.fromBitmap(bitmap, 0)
        
        segmenter.process(image)
            .addOnSuccessListener { result ->
                callback(result.foregroundBitmap)
            }
            .addOnFailureListener {
                callback(null)
            }
    }

    fun generateTags(bitmap: Bitmap, callback: (List<String>) -> Unit) {
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        
        labeler.process(image)
            .addOnSuccessListener { labels ->
                val tags = labels.map { it.text }
                callback(tags)
            }
            .addOnFailureListener {
                callback(emptyList())
            }
    }
}
