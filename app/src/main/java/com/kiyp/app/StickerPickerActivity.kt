package com.kiyp.app

import android.app.Activity
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.kiyp.app.data.sticker.StickerEngine
import com.yalantis.ucrop.UCrop
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class StickerPickerActivity : ComponentActivity() {

    private var finalStickerUri: Uri? by mutableStateOf(null)
    private var originalImageUri: Uri? by mutableStateOf(null)
    private var isProcessing by mutableStateOf(false)
    private var isPreviewing by mutableStateOf(false)
    private var processedBitmap: android.graphics.Bitmap? by mutableStateOf(null)

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            originalImageUri = uri
            startCrop(uri)
        } else {
            finish()
        }
    }

    private val cropLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val resultUri = UCrop.getOutput(result.data!!)
            if (resultUri != null) {
                finalStickerUri = resultUri
                isPreviewing = true
            } else {
                finish()
            }
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Use normal theme for the UI part
        setTheme(android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        
        if (savedInstanceState == null) {
            pickImageLauncher.launch("image/*")
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black.copy(alpha = 0.9f)
                ) {
                    if (isPreviewing && finalStickerUri != null) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(Color.DarkGray, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isProcessing) {
                                    CircularProgressIndicator(color = Color.White)
                                } else if (processedBitmap != null) {
                                    Image(
                                        bitmap = processedBitmap!!.asImageBitmap(),
                                        contentDescription = "Cutout Preview",
                                        modifier = Modifier.fillMaxSize().padding(16.dp)
                                    )
                                } else {
                                    // Original cropped image
                                    val originalBmp = MediaStore.Images.Media.getBitmap(contentResolver, finalStickerUri)
                                    Image(
                                        bitmap = originalBmp.asImageBitmap(),
                                        contentDescription = "Original Cropped",
                                        modifier = Modifier.fillMaxSize().padding(16.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                if (processedBitmap != null) {
                                    Button(
                                        onClick = {
                                            processedBitmap = null
                                            originalImageUri?.let { startCrop(it) }
                                        },
                                        enabled = !isProcessing
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Retry")
                                    }
                                } else {
                                    Button(
                                        onClick = { removeBackground(finalStickerUri!!) },
                                        enabled = !isProcessing
                                    ) {
                                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Cut Out")
                                    }
                                }

                                Button(
                                    onClick = { saveAndFinish() },
                                    enabled = !isProcessing,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Save Sticker")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startCrop(uri: Uri) {
        val destinationUri = Uri.fromFile(File(cacheDir, "cropped_${System.currentTimeMillis()}.jpg"))
        val intent = UCrop.of(uri, destinationUri)
            .withAspectRatio(1f, 1f)
            .withMaxResultSize(1000, 1000)
            .getIntent(this)
        cropLauncher.launch(intent)
    }

    private fun removeBackground(uri: Uri) {
        isProcessing = true
        try {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                MediaStore.Images.Media.getBitmap(contentResolver, uri)
            }

            StickerEngine.removeBackground(bitmap) { foregroundBitmap ->
                isProcessing = false
                if (foregroundBitmap != null) {
                    processedBitmap = foregroundBitmap
                } else {
                    Toast.makeText(this, "Failed to remove background", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            isProcessing = false
            Toast.makeText(this, "Error processing image", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveAndFinish() {
        val bitmapToSave = processedBitmap ?: MediaStore.Images.Media.getBitmap(contentResolver, finalStickerUri)
        
        // Save to permanent stickers dir
        val stickersDir = File(filesDir, "stickers")
        if (!stickersDir.exists()) stickersDir.mkdirs()
        
        val file = File(stickersDir, "sticker_${System.currentTimeMillis()}.png")
        val fos = FileOutputStream(file)
        bitmapToSave.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos)
        fos.close()

        // Sync to Drive
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            com.kiyp.app.data.sync.DriveSyncManager.syncStickers(this@StickerPickerActivity)
        }
        
        Toast.makeText(this, "Sticker Saved!", Toast.LENGTH_SHORT).show()
        finish()
    }
}
