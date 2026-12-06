package com.bijoy.digime.ai

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.bijoy.digime.data.local.PreferencesRepository
import com.bijoy.digime.domain.model.CatalogModel
import com.bijoy.digime.domain.model.InstalledModel
import com.bijoy.digime.domain.model.ModelFamily
import com.bijoy.digime.logging.DigiMeLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

sealed interface ModelTransferState {
    data object Idle : ModelTransferState

    data class Importing(
        val fileName: String,
        val bytesCopied: Long,
        val totalBytes: Long
    ) : ModelTransferState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class Downloading(
        val fileName: String,
        val url: String,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ModelTransferState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class Completed(
        val fileName: String,
        val message: String
    ) : ModelTransferState

    data class Failed(val message: String) : ModelTransferState
}

/**
 * Manages local .litertlm model files inside [Context.getFilesDir]/models/.
 */
class ModelManager(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    private val llmEngine: LocalLlmEngine,
    private val logger: DigiMeLogger
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val modelsDir: File = File(appContext.filesDir, MODELS_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    val catalogModels: List<CatalogModel> = OfflineModelCatalog.MODELS

    private val _installedModels = MutableStateFlow<List<InstalledModel>>(emptyList())
    val installedModels: StateFlow<List<InstalledModel>> = _installedModels.asStateFlow()

    private val _transferState = MutableStateFlow<ModelTransferState>(ModelTransferState.Idle)
    val transferState: StateFlow<ModelTransferState> = _transferState.asStateFlow()

    private var activeTransferJob: Job? = null

    init {
        scope.launch {
            refreshInstalledModels()
        }
    }

    fun refreshInstalledModels() {
        val files = modelsDir.listFiles { file ->
            file.isFile && file.name.endsWith(LITERTLM_EXT, ignoreCase = true)
        }.orEmpty()

        val models = files
            .sortedByDescending { it.lastModified() }
            .map { file ->
                InstalledModel(
                    fileName = file.name,
                    absolutePath = file.absolutePath,
                    sizeBytes = file.length(),
                    family = ModelFamily.detectFromFileName(file.name),
                    lastModifiedMillis = file.lastModified()
                )
            }

        _installedModels.value = models
    }

    fun importModelFromUri(uri: Uri) {
        if (activeTransferJob?.isActive == true) {
            logger.warn(TAG, "Transfer already in progress; ignoring import request.")
            return
        }

        activeTransferJob = scope.launch {
            var tempFile: File? = null
            try {
                val (rawName, totalBytes) = resolveUriMetadata(uri)
                val safeName = sanitizeModelFileName(rawName)
                if (!safeName.endsWith(LITERTLM_EXT, ignoreCase = true)) {
                    _transferState.value = ModelTransferState.Failed(
                        "Unsupported file \"$rawName\". Please select a .litertlm model file."
                    )
                    return@launch
                }

                if (totalBytes > 0L) {
                    ensureEnoughDiskSpace(totalBytes)
                }

                val targetFile = resolveUniqueTargetFile(safeName)
                tempFile = File(modelsDir, "${targetFile.name}.tmp")
                logger.info(TAG, "Importing model ${targetFile.name} (${formatFileSize(totalBytes)})...")

                val inputStream = appContext.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open selected document stream.")

                var copied = 0L
                _transferState.value = ModelTransferState.Importing(
                    fileName = targetFile.name,
                    bytesCopied = 0L,
                    totalBytes = totalBytes
                )

                inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        var lastUiUpdate = 0L
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read

                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate >= PROGRESS_UPDATE_INTERVAL_MS) {
                                lastUiUpdate = now
                                _transferState.value = ModelTransferState.Importing(
                                    fileName = targetFile.name,
                                    bytesCopied = copied,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (copied <= 0L) {
                    throw IOException("Imported file is empty (0 bytes).")
                }

                if (!tempFile.renameTo(targetFile)) {
                    throw IOException("Failed to finalize imported model file.")
                }
                tempFile = null

                refreshInstalledModels()
                autoSelectIfNoActiveModel(targetFile)

                val msg = "Imported ${targetFile.name} (${formatFileSize(copied)})"
                logger.info(TAG, msg)
                _transferState.value = ModelTransferState.Completed(targetFile.name, msg)
            } catch (ce: CancellationException) {
                tempFile?.delete()
                logger.info(TAG, "Model import cancelled.")
                _transferState.value = ModelTransferState.Idle
                throw ce
            } catch (t: Throwable) {
                tempFile?.delete()
                logger.error(TAG, "Model import failed", t)
                _transferState.value = ModelTransferState.Failed(
                    t.message ?: "Failed to import model file."
                )
            }
        }
    }

    fun downloadCatalogModel(model: CatalogModel) {
        if (activeTransferJob?.isActive == true) {
            logger.warn(TAG, "Transfer already in progress; ignoring catalog download request.")
            return
        }

        val existing = File(modelsDir, ensureLitertlmExtension(sanitizeModelFileName(model.fileName)))
        if (existing.isFile && existing.length() >= MIN_VALID_MODEL_BYTES) {
            scope.launch {
                refreshInstalledModels()
                selectActiveModel(
                    InstalledModel(
                        fileName = existing.name,
                        absolutePath = existing.absolutePath,
                        sizeBytes = existing.length(),
                        family = ModelFamily.detectFromFileName(existing.name),
                        lastModifiedMillis = existing.lastModified()
                    )
                )
                _transferState.value = ModelTransferState.Completed(
                    fileName = existing.name,
                    message = "${model.displayName} is already installed and selected."
                )
            }
            return
        }

        downloadModelFromUrl(
            rawUrl = model.downloadUrl,
            preferredFileName = model.fileName
        )
    }

    fun downloadModelFromUrl(rawUrl: String, preferredFileName: String? = null) {
        if (activeTransferJob?.isActive == true) {
            logger.warn(TAG, "Transfer already in progress; ignoring download request.")
            return
        }

        val trimmedUrl = rawUrl.trim()
        if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
            !trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            _transferState.value = ModelTransferState.Failed(
                "Please enter a valid http:// or https:// direct download URL."
            )
            return
        }

        activeTransferJob = scope.launch {
            var tempFile: File? = null
            var connection: HttpURLConnection? = null
            try {
                connection = openConnectionFollowingRedirects(trimmedUrl)
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw IOException("Server returned HTTP $responseCode.")
                }

                val contentLength = connection.contentLengthLong
                if (contentLength in 0L until MIN_VALID_MODEL_BYTES) {
                    throw IOException(
                        "File is too small (${formatFileSize(contentLength)}) to be a valid .litertlm model."
                    )
                }
                if (contentLength > 0L) {
                    ensureEnoughDiskSpace(contentLength)
                }

                val resolvedName = if (!preferredFileName.isNullOrBlank()) {
                    ensureLitertlmExtension(sanitizeModelFileName(preferredFileName))
                } else {
                    resolveDownloadFileName(
                        url = connection.url.toString(),
                        contentDisposition = connection.getHeaderField("Content-Disposition")
                    )
                }
                val targetFile = resolveUniqueTargetFile(resolvedName)
                tempFile = File(modelsDir, "${targetFile.name}.tmp")

                logger.info(
                    TAG,
                    "Downloading ${targetFile.name} (${if (contentLength > 0) formatFileSize(contentLength) else "unknown size"})..."
                )

                var downloaded = 0L
                _transferState.value = ModelTransferState.Downloading(
                    fileName = targetFile.name,
                    url = trimmedUrl,
                    bytesDownloaded = 0L,
                    totalBytes = contentLength
                )

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        var lastUiUpdate = 0L
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate >= PROGRESS_UPDATE_INTERVAL_MS) {
                                lastUiUpdate = now
                                _transferState.value = ModelTransferState.Downloading(
                                    fileName = targetFile.name,
                                    url = trimmedUrl,
                                    bytesDownloaded = downloaded,
                                    totalBytes = contentLength
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded < MIN_VALID_MODEL_BYTES) {
                    throw IOException(
                        "Downloaded file is unexpectedly small (${formatFileSize(downloaded)}). Check that the URL is a direct .litertlm link."
                    )
                }
                if (contentLength > 0L && downloaded != contentLength) {
                    throw IOException(
                        "Download incomplete: received ${formatFileSize(downloaded)} of ${formatFileSize(contentLength)}."
                    )
                }

                if (!tempFile.renameTo(targetFile)) {
                    throw IOException("Failed to save downloaded model file.")
                }
                tempFile = null

                refreshInstalledModels()
                autoSelectIfNoActiveModel(targetFile)

                val msg = "Downloaded ${targetFile.name} (${formatFileSize(downloaded)})"
                logger.info(TAG, msg)
                _transferState.value = ModelTransferState.Completed(targetFile.name, msg)
            } catch (ce: CancellationException) {
                tempFile?.delete()
                logger.info(TAG, "Model download cancelled.")
                _transferState.value = ModelTransferState.Idle
                throw ce
            } catch (t: Throwable) {
                tempFile?.delete()
                logger.error(TAG, "Model download failed", t)
                _transferState.value = ModelTransferState.Failed(
                    t.message ?: "Failed to download model."
                )
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun cancelTransfer() {
        activeTransferJob?.cancel()
        activeTransferJob = null
        _transferState.value = ModelTransferState.Idle
    }

    fun dismissTransferBanner() {
        if (_transferState.value is ModelTransferState.Completed ||
            _transferState.value is ModelTransferState.Failed
        ) {
            _transferState.value = ModelTransferState.Idle
        }
    }

    suspend fun selectActiveModel(model: InstalledModel) {
        val currentPath = preferencesRepository.appSettings.first().activeModelPath
        if (currentPath != model.absolutePath && llmEngine.loadedModelPath == currentPath) {
            llmEngine.unload()
        }
        preferencesRepository.setActiveModel(model.fileName, model.absolutePath)
        if (LocalLlmEngine.hasPrecompiledNpuSection(File(model.absolutePath))) {
            preferencesRepository.setUseNpuBackend(true)
            logger.info(TAG, "Auto-enabled Prefer NPU Backend for NPU-compiled model ${model.fileName}.")
        }
        logger.info(TAG, "Selected active model: ${model.fileName} (${model.family.tag}).")
    }

    suspend fun deleteModel(model: InstalledModel) = withContext(Dispatchers.IO) {
        val currentSettings = preferencesRepository.appSettings.first()
        if (currentSettings.activeModelPath == model.absolutePath) {
            llmEngine.unload()
            preferencesRepository.clearActiveModel()
        }
        val deleted = File(model.absolutePath).delete()
        refreshInstalledModels()
        logger.info(TAG, "Deleted model ${model.fileName}: success=$deleted")
    }

    private suspend fun autoSelectIfNoActiveModel(file: File) {
        val currentPath = preferencesRepository.appSettings.first().activeModelPath
        if (currentPath.isBlank() || !File(currentPath).exists()) {
            preferencesRepository.setActiveModel(file.name, file.absolutePath)
            if (LocalLlmEngine.hasPrecompiledNpuSection(file)) {
                preferencesRepository.setUseNpuBackend(true)
                logger.info(TAG, "Auto-enabled Prefer NPU Backend for NPU-compiled model ${file.name}.")
            }
        }
    }

    private fun resolveUriMetadata(uri: Uri): Pair<String, Long> {
        var displayName = "imported_model$LITERTLM_EXT"
        var sizeBytes = -1L
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }
        return displayName to sizeBytes
    }

    private fun openConnectionFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "DigiMe-Android/0.1")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect ($code) missing Location header.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while downloading model.")
    }

    private fun resolveDownloadFileName(url: String, contentDisposition: String?): String {
        val fromHeader = contentDisposition
            ?.let { header ->
                Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                    .find(header)
                    ?.groupValues
                    ?.getOrNull(1)
            }
            ?.trim()

        val fromUrl = runCatching {
            URL(url).path.substringAfterLast('/').substringBefore('?')
        }.getOrNull()?.takeIf { it.isNotBlank() }

        val candidate = sanitizeModelFileName(fromHeader ?: fromUrl ?: "model_${System.currentTimeMillis()}$LITERTLM_EXT")
        return ensureLitertlmExtension(candidate)
    }

    private fun ensureLitertlmExtension(fileName: String): String {
        return if (fileName.endsWith(LITERTLM_EXT, ignoreCase = true)) {
            fileName
        } else {
            "$fileName$LITERTLM_EXT"
        }
    }

    private fun sanitizeModelFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
        return base.ifBlank { "model_${System.currentTimeMillis()}$LITERTLM_EXT" }
    }

    private fun resolveUniqueTargetFile(fileName: String): File {
        var candidate = File(modelsDir, fileName)
        if (!candidate.exists()) return candidate
        val stem = fileName.removeSuffix(LITERTLM_EXT)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(modelsDir, "${stem}_$counter$LITERTLM_EXT")
            counter++
        }
        return candidate
    }

    private fun ensureEnoughDiskSpace(requiredBytes: Long) {
        val statFs = StatFs(modelsDir.absolutePath)
        val availableBytes = statFs.availableBytes
        val safetyMargin = 64L * 1024L * 1024L
        if (availableBytes < requiredBytes + safetyMargin) {
            throw IOException(
                "Not enough storage space. Needed ${formatFileSize(requiredBytes)}, available ${formatFileSize(availableBytes)}."
            )
        }
    }

    companion object {
        private const val TAG = "ModelManager"
        private const val MODELS_DIR_NAME = "models"
        private const val LITERTLM_EXT = ".litertlm"
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val PROGRESS_UPDATE_INTERVAL_MS = 150L
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val MAX_REDIRECTS = 6
        private const val MIN_VALID_MODEL_BYTES = 1024L * 1024L // 1 MB sanity threshold

        fun formatFileSize(bytes: Long): String {
            if (bytes < 0L) return "Unknown size"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }
    }
}
