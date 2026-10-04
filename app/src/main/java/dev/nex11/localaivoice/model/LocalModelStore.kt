package dev.nex11.localaivoice.model

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.os.SystemClock
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Copies an explicitly selected model into private storage; never downloads or accesses Gallery data. */
class LocalModelStore(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val directory = File(context.filesDir, "models").apply { mkdirs() }
    val modelFile = File(directory, "gemma-3n-E2B-it-int4.litertlm")

    suspend fun importModel(uri: Uri, onProgress: (Long, Long?) -> Unit): File = withContext(Dispatchers.IO) {
        var size: Long? = null
        val cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        try {
            if (cursor?.moveToFirst() == true) {
                val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameColumn >= 0) require(cursor.getString(nameColumn)?.endsWith(".litertlm", true) == true) {
                    "Select a .litertlm model, not a .task file"
                }
                val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) size = cursor.getLong(sizeColumn).takeIf { it > 0 }
            }
        } finally {
            cursor?.close()
        }
        val temporary = File(directory, "model-import.part")
        temporary.delete() // Remove an incomplete import left by a terminated process.
        val margin = 256L * 1024 * 1024
        size?.let { require(it <= StatFs(directory.path).availableBytes - margin) { "Not enough storage to import the model" } }
        try {
            val input = resolver.openInputStream(uri) ?: error("Cannot read selected model")
            try {
                FileOutputStream(temporary).use { target ->
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    var lastProgressAt = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        require(StatFs(directory.path).availableBytes > count + margin) { "Not enough storage to import the model" }
                        target.write(buffer, 0, count)
                        copied += count
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastProgressAt >= 200) {
                            onProgress(copied, size)
                            lastProgressAt = now
                        }
                    }
                    require(copied > 0 && (size == null || copied == size)) { "The selected model is empty or incomplete" }
                    target.fd.sync()
                    onProgress(copied, size)
                }
            } finally {
                input.close()
            }
            currentCoroutineContext().ensureActive()
            Files.move(temporary.toPath(), modelFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            modelFile
        } finally {
            temporary.delete()
        }
    }
}
