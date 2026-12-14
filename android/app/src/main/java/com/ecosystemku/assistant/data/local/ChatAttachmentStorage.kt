package com.ecosystemku.assistant.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed interface DocumentSaveResult {
    data class Success(
        val filename: String,
        val displayName: String,
        val byteSize: Long
    ) : DocumentSaveResult

    data class Error(val message: String) : DocumentSaveResult
}

object ChatAttachmentStorage {
    const val MAX_ATTACHMENTS_PER_MESSAGE = 2
    const val MAX_DOCUMENTS_PER_MESSAGE = 2
    const val MAX_DOCUMENT_BYTES = 5L * 1024L * 1024L
    const val MAX_PDF_INPUT_BYTES = 25L * 1024L * 1024L
    val SUPPORTED_DOCUMENT_MIME_TYPES = arrayOf(
        "application/pdf",
        "application/json",
        "text/markdown",
        "text/x-markdown",
        "text/plain",
        "application/octet-stream"
    )
    private const val MAX_DIMENSION_PX = 1280
    private const val JPEG_QUALITY = 80
    private const val ATTACHMENTS_DIR = "chat_attachments"
    private const val CAMERA_TEMP_DIR = "camera_temp"

    fun isDocumentAttachment(filename: String): Boolean =
        ChatDocumentProcessor.isDocumentAttachment(filename)

    fun isImageAttachment(filename: String): Boolean =
        ChatDocumentProcessor.isImageAttachment(filename)

    fun displayNameForAttachment(filename: String): String =
        ChatDocumentProcessor.displayNameForAttachment(filename)

    fun remainingImageSlots(pending: List<String>): Int =
        (MAX_ATTACHMENTS_PER_MESSAGE - pending.count(::isImageAttachment)).coerceAtLeast(0)

    fun remainingDocumentSlots(pending: List<String>): Int =
        (MAX_DOCUMENTS_PER_MESSAGE - pending.count(::isDocumentAttachment)).coerceAtLeast(0)

    fun autoTitleForAttachments(attachments: List<String>): String {
        val firstDoc = attachments.firstOrNull(::isDocumentAttachment)
        if (firstDoc != null) {
            val label = "Dokumen: ${displayNameForAttachment(firstDoc)}"
            return if (label.length > 42) label.take(42) + "..." else label
        }
        return "Lampiran Gambar"
    }

    fun attachmentsDir(context: Context): File {
        return File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
    }

    fun fileFor(context: Context, filename: String): File {
        val safeName = File(filename).name
        return File(attachmentsDir(context), safeName)
    }

    fun createCameraTempUri(context: Context): Pair<Uri, File> {
        val tempDir = File(context.cacheDir, CAMERA_TEMP_DIR).apply { mkdirs() }
        val tempFile = File(tempDir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return uri to tempFile
    }

    suspend fun saveDocumentFromUri(context: Context, uri: Uri): DocumentSaveResult = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var queriedName: String? = null
            var queriedSize: Long = -1L
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) queriedName = cursor.getString(nameIdx)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) queriedSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            val displayName = queriedName ?: uri.lastPathSegment?.substringAfterLast('/')
            val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
            val resolvedExt = ChatDocumentProcessor.normalizeExtensionFromNameOrMime(displayName, mimeType)
                ?: return@withContext DocumentSaveResult.Error("Format didukung: .pdf, .md, .txt, .json")

            val maxInputBytes = if (resolvedExt == "pdf") MAX_PDF_INPUT_BYTES else MAX_DOCUMENT_BYTES
            if (queriedSize > maxInputBytes) {
                val maxMb = maxInputBytes / (1024L * 1024L)
                return@withContext DocumentSaveResult.Error("File terlalu besar (maksimal $maxMb MB)")
            }

            val decodedText = if (resolvedExt == "pdf") {
                val tempPdf = File.createTempFile("pdf_in_", ".pdf", context.cacheDir)
                try {
                    val copyErr = FileOutputStream(tempPdf).use { fos ->
                        copyUriWithByteLimit(resolver, uri, maxInputBytes, fos)
                    }
                    if (copyErr != null) {
                        return@withContext DocumentSaveResult.Error(copyErr)
                    }

                    val extractedRes = PdfTextExtractor.extractText(context, tempPdf)
                    val extracted = extractedRes.getOrElse { err ->
                        return@withContext DocumentSaveResult.Error(
                            err.message?.takeIf { it.isNotBlank() } ?: "Gagal mengekstrak teks PDF"
                        )
                    }
                    if (extracted.toByteArray(Charsets.UTF_8).size > MAX_DOCUMENT_BYTES) {
                        return@withContext DocumentSaveResult.Error("Teks PDF hasil ekstrak terlalu besar (maksimal 5 MB)")
                    }
                    extracted
                } finally {
                    runCatching { tempPdf.delete() }
                }
            } else {
                val baos = ByteArrayOutputStream()
                val copyErr = copyUriWithByteLimit(resolver, uri, maxInputBytes, baos)
                if (copyErr != null) {
                    return@withContext DocumentSaveResult.Error(copyErr)
                }
                ChatDocumentProcessor.decodeUtf8Text(baos.toByteArray())
                    ?: return@withContext DocumentSaveResult.Error("File kosong atau bukan teks UTF-8 valid")
            }

            val storageFilename = ChatDocumentProcessor.buildDocumentStorageFilename(
                originalName = displayName,
                resolvedExt = resolvedExt
            )
            val outFile = fileFor(context, storageFilename)
            outFile.writeText(decodedText, Charsets.UTF_8)

            DocumentSaveResult.Success(
                filename = storageFilename,
                displayName = ChatDocumentProcessor.displayNameForAttachment(storageFilename),
                byteSize = outFile.length()
            )
        }.getOrElse { err ->
            DocumentSaveResult.Error("Gagal membaca file: ${err.message?.take(60) ?: "Error tidak diketahui"}")
        }
    }

    suspend fun readPreparedDocument(context: Context, filename: String): PreparedDocument? = withContext(Dispatchers.IO) {
        if (!isDocumentAttachment(filename)) return@withContext null
        runCatching {
            val file = fileFor(context, filename)
            if (!file.exists() || file.length() <= 0L) return@runCatching null
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) return@runCatching null
            ChatDocumentProcessor.prepareDocument(
                storageFilename = filename,
                rawText = text,
                rawByteSize = file.length()
            )
        }.getOrNull()
    }

    suspend fun compressAndSaveFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

            val sampleSize = computeInSampleSize(
                boundsOpts.outWidth,
                boundsOpts.outHeight,
                MAX_DIMENSION_PX
            )
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val orientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            val scaled = scaleDownIfNeeded(oriented, MAX_DIMENSION_PX)
            if (scaled !== oriented) oriented.recycle()

            val filename = "att_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val outFile = fileFor(context, filename)
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            scaled.recycle()
            filename
        }.getOrNull()
    }

    suspend fun decodeThumbnailBitmap(
        context: Context,
        filename: String,
        maxSizePx: Int = 512
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileFor(context, filename)
            if (!file.exists()) return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxSizePx)
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    suspend fun encodeBase64DataUrl(context: Context, filename: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileFor(context, filename)
            if (!file.exists() || file.length() <= 0L) return@runCatching null
            val bytes = file.readBytes()
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        }.getOrNull()
    }

    fun deleteFiles(context: Context, filenames: Collection<String>) {
        filenames.forEach { name ->
            runCatching {
                val f = fileFor(context, name)
                if (f.exists()) f.delete()
            }
        }
    }

    fun deleteAll(context: Context) {
        runCatching {
            val dir = File(context.filesDir, ATTACHMENTS_DIR)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    internal fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val longest = maxOf(width, height)
        if (longest > maxDim) {
            var half = longest / 2
            while (half / inSampleSize >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun copyUriWithByteLimit(
        resolver: android.content.ContentResolver,
        uri: Uri,
        maxInputBytes: Long,
        output: java.io.OutputStream
    ): String? {
        val input = resolver.openInputStream(uri) ?: return "Gagal membuka file dari penyimpanan"
        return input.use { stream ->
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxInputBytes) {
                    val maxMb = maxInputBytes / (1024L * 1024L)
                    return@use "File terlalu besar (maksimal $maxMb MB)"
                }
                output.write(buf, 0, read)
            }
            null
        }
    }
}
