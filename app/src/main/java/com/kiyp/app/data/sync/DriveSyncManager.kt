package com.kiyp.app.data.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File
import com.google.api.client.http.FileContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.FileInputStream

object DriveSyncManager {
    
    private const val TAG = "DriveSyncManager"
    private const val FOLDER_NAME = "Kiyp Stickers"
    private const val MIME_TYPE_FOLDER = "application/vnd.google-apps.folder"
    private const val MIME_TYPE_PNG = "image/png"

    private val syncMutex = Mutex()

    suspend fun syncStickers(context: Context) = withContext(Dispatchers.IO) {
        if (!syncMutex.tryLock()) {
            Log.d(TAG, "Sync already in progress, skipping concurrent call.")
            return@withContext
        }
        
        try {
            val account = GoogleSignIn.getLastSignedInAccount(context)
            if (account == null) {
                Log.d(TAG, "No Google account signed in.")
                return@withContext
            }
            val credential = GoogleAccountCredential.usingOAuth2(context, listOf(DriveScopes.DRIVE_FILE))
            credential.selectedAccount = account.account ?: return@withContext

            val driveService = Drive.Builder(
                NetHttpTransport(),
                GsonFactory.getDefaultInstance(),
                credential
            ).setApplicationName("Kiyp App").build()

            Log.d(TAG, "Starting Google Drive sync...")

            // 1. Find or create main folder (removes duplicates if any exist)
            var folderId = getFolderId(driveService)
            if (folderId == null) {
                folderId = createFolder(driveService)
            }
            if (folderId == null) {
                Log.e(TAG, "Failed to resolve root folder ID.")
                return@withContext
            }

            Log.d(TAG, "Root Drive folder ID: $folderId")

            // 2. Upload local stickers not on Drive
            val localDir = java.io.File(context.filesDir, "stickers")
            if (!localDir.exists()) localDir.mkdirs()
            val localFiles = localDir.listFiles()?.filter { it.name.endsWith(".png") } ?: emptyList()

            // Fetch ALL files/folders in root drive folder with pagination
            val driveFiles = mutableListOf<File>()
            var pageToken: String? = null
            do {
                val query = "'$folderId' in parents and trashed = false"
                val result = driveService.files().list().setQ(query).setFields("nextPageToken, files(id, name, mimeType)").setPageToken(pageToken).execute()
                result.files?.let { driveFiles.addAll(it) }
                pageToken = result.nextPageToken
            } while (pageToken != null)

            Log.d(TAG, "Found ${driveFiles.size} total items in root Drive folder.")

            val driveFileNames = driveFiles.map { it.name }

            for (localFile in localFiles) {
                if (!driveFileNames.contains(localFile.name)) {
                    Log.d(TAG, "Uploading local sticker to Drive: ${localFile.name}")
                    val fileMetadata = File()
                    fileMetadata.name = localFile.name
                    fileMetadata.parents = listOf(folderId)
                    val mediaContent = FileContent(MIME_TYPE_PNG, localFile)
                    driveService.files().create(fileMetadata, mediaContent).setFields("id").execute()
                }
            }

            // 3. Download Drive stickers not present locally
            val localFileNames = localFiles.map { it.name }
            for (driveFile in driveFiles) {
                if (driveFile.name.endsWith(".png") && !localFileNames.contains(driveFile.name)) {
                    Log.d(TAG, "Downloading sticker from Drive: ${driveFile.name}")
                    val targetFile = java.io.File(localDir, driveFile.name)
                    val outputStream = FileOutputStream(targetFile)
                    driveService.files().get(driveFile.id).executeMediaAndDownloadTo(outputStream)
                    outputStream.close()
                }
            }
            
            // 4. Resolve single training_data folder from loaded driveFiles (auto-cleans duplicate folders!)
            val existingTdFolders = driveFiles.filter { it.name == "training_data" && (it.mimeType == MIME_TYPE_FOLDER || it.mimeType == null) }
            val trainingDataFolderId: String? = if (existingTdFolders.isNotEmpty()) {
                val primaryId = existingTdFolders[0].id
                if (existingTdFolders.size > 1) {
                    Log.w(TAG, "Found ${existingTdFolders.size} duplicate training_data folders! Cleaning up extra folders...")
                    for (i in 1 until existingTdFolders.size) {
                        try {
                            driveService.files().delete(existingTdFolders[i].id).execute()
                            Log.d(TAG, "Deleted extra duplicate training_data folder ID: ${existingTdFolders[i].id}")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to delete extra duplicate training_data folder: ${e.message}")
                        }
                    }
                }
                primaryId
            } else {
                Log.d(TAG, "Creating new training_data folder on Drive...")
                val fileMetadata = File().apply {
                    name = "training_data"
                    mimeType = MIME_TYPE_FOLDER
                    parents = listOf(folderId)
                }
                val newFolder = driveService.files().create(fileMetadata).setFields("id").execute()
                newFolder.id
            }

            Log.d(TAG, "Resolved training_data folder ID: $trainingDataFolderId")

            // Ensure pending NLP data is flushed to SQLite database file
            com.kiyp.app.data.nlp.AdaptiveNlpEngine.flush()
            
            // Local files
            val dbFile = context.getDatabasePath("kiyp_nlp.db")
            val settingsFile = java.io.File(context.filesDir, "datastore/kiyp_settings.preferences_pb")

            if (trainingDataFolderId != null) {
                val tdFiles = mutableListOf<File>()
                var tdPageToken: String? = null
                do {
                    val tdQuery = "'$trainingDataFolderId' in parents and trashed = false"
                    val tdResult = driveService.files().list().setQ(tdQuery).setFields("nextPageToken, files(id, name, mimeType)").setPageToken(tdPageToken).execute()
                    tdResult.files?.let { tdFiles.addAll(it) }
                    tdPageToken = tdResult.nextPageToken
                } while (tdPageToken != null)

                Log.d(TAG, "Found ${tdFiles.size} files inside training_data folder.")

                val driveDbFile = tdFiles.find { it.name == "kiyp_nlp.db" }
                val driveSettingsFile = tdFiles.find { it.name == "kiyp_settings.preferences_pb" }

                // Sync NLP Database (kiyp_nlp.db)
                val localBigramCount = com.kiyp.app.data.nlp.AdaptiveNlpEngine.getBigramCount()
                if (driveDbFile != null && (!dbFile.exists() || localBigramCount == 0)) {
                    Log.d(TAG, "Fresh device / reinstall detected: Downloading kiyp_nlp.db from Drive...")
                    dbFile.parentFile?.mkdirs()
                    val outputStream = FileOutputStream(dbFile)
                    driveService.files().get(driveDbFile.id).executeMediaAndDownloadTo(outputStream)
                    outputStream.close()
                    com.kiyp.app.data.nlp.AdaptiveNlpEngine.reload(context)
                } else if (dbFile.exists() && dbFile.length() > 0) {
                    val fileContent = FileContent("application/x-sqlite3", dbFile)
                    if (driveDbFile == null) {
                        Log.d(TAG, "Uploading initial kiyp_nlp.db to Drive...")
                        val fileMetadata = File().apply { name = "kiyp_nlp.db"; parents = listOf(trainingDataFolderId) }
                        driveService.files().create(fileMetadata, fileContent).execute()
                    } else {
                        Log.d(TAG, "Updating/Overwriting existing kiyp_nlp.db on Drive...")
                        driveService.files().update(driveDbFile.id, null, fileContent).execute()
                    }
                }

                // Sync Settings Preferences (kiyp_settings.preferences_pb)
                if (driveSettingsFile != null && (!settingsFile.exists() || settingsFile.length() == 0L)) {
                    Log.d(TAG, "Fresh device / reinstall detected: Downloading settings from Drive...")
                    settingsFile.parentFile?.mkdirs()
                    val outputStream = FileOutputStream(settingsFile)
                    driveService.files().get(driveSettingsFile.id).executeMediaAndDownloadTo(outputStream)
                    outputStream.close()
                } else if (settingsFile.exists() && settingsFile.length() > 0) {
                    val fileContent = FileContent("application/octet-stream", settingsFile)
                    if (driveSettingsFile == null) {
                        Log.d(TAG, "Uploading initial settings to Drive...")
                        val fileMetadata = File().apply { name = "kiyp_settings.preferences_pb"; parents = listOf(trainingDataFolderId) }
                        driveService.files().create(fileMetadata, fileContent).execute()
                    } else {
                        Log.d(TAG, "Updating/Overwriting existing settings on Drive...")
                        driveService.files().update(driveSettingsFile.id, null, fileContent).execute()
                    }
                }
            }
            Log.d(TAG, "Google Drive sync completed successfully.")
            
        } catch (e: Exception) {
            Log.e(TAG, "Sync error: ${e.message}", e)
        } finally {
            syncMutex.unlock()
        }
    }

    suspend fun deleteSticker(context: Context, fileName: String) = withContext(Dispatchers.IO) {
        val account = GoogleSignIn.getLastSignedInAccount(context) ?: return@withContext
        val credential = GoogleAccountCredential.usingOAuth2(context, listOf(DriveScopes.DRIVE_FILE))
        credential.selectedAccount = account.account ?: return@withContext

        val driveService = Drive.Builder(
            NetHttpTransport(),
            GsonFactory.getDefaultInstance(),
            credential
        ).setApplicationName("Kiyp App").build()

        try {
            Log.d(TAG, "Deleting sticker from Drive: $fileName")
            val folderId = getFolderId(driveService) ?: return@withContext
            val query = "'$folderId' in parents and name = '$fileName' and trashed = false"
            val result = driveService.files().list().setQ(query).setFields("files(id, name)").execute()
            result.files?.forEach { file ->
                driveService.files().delete(file.id).execute()
                Log.d(TAG, "Deleted sticker file ID: ${file.id} from Drive.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete sticker from Drive: ${e.message}", e)
        }
    }

    private fun getFolderId(driveService: Drive): String? {
        val query = "mimeType='$MIME_TYPE_FOLDER' and name='$FOLDER_NAME' and trashed = false"
        val result = driveService.files().list().setQ(query).setFields("files(id, name)").execute()
        val files = result.files ?: emptyList()
        if (files.isEmpty()) return null
        
        // Automatic cleanup: if multiple duplicate Kiyp Stickers folders exist, delete the extra ones!
        if (files.size > 1) {
            Log.w(TAG, "Found ${files.size} duplicate root folders! Cleaning up extra root folders...")
            for (i in 1 until files.size) {
                try {
                    driveService.files().delete(files[i].id).execute()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to delete extra root folder: ${e.message}")
                }
            }
        }
        return files[0].id
    }

    private fun createFolder(driveService: Drive): String? {
        val fileMetadata = File()
        fileMetadata.name = FOLDER_NAME
        fileMetadata.mimeType = MIME_TYPE_FOLDER
        val file = driveService.files().create(fileMetadata).setFields("id").execute()
        return file.id
    }
}
