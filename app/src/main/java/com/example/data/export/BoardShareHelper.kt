package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.example.domain.model.BoardDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

object BoardShareHelper {
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun shareBitmap(context: Context, bitmap: Bitmap, title: String) {
        val file = withContext(Dispatchers.IO) {
            File(exportsDir(context), "${sanitizeFileName(title)}.png").also { f ->
                FileOutputStream(f).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Whiteboard Image"))
    }

    suspend fun sharePdf(context: Context, board: BoardDocument, pageIndices: List<Int>, includeBackground: Boolean) {
        val file = withContext(Dispatchers.IO) {
            File(exportsDir(context), "${sanitizeFileName(board.title)}.pdf")
        }
        val result = withContext(Dispatchers.IO) {
            FileOutputStream(file).use { out ->
                BoardRenderer.exportBoardToPdf(board, pageIndices, 595, 842, includeBackground, out)
            }
        }
        if (result.isSuccess) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${board.title}.pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Whiteboard PDF"))
        }
    }

    suspend fun shareEditableBoardFile(context: Context, board: BoardDocument) {
        val file = withContext(Dispatchers.IO) {
            File(exportsDir(context), "${sanitizeFileName(board.title)}.swb.json").also { f ->
                f.writeText(json.encodeToString(board))
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${board.title} (Editable Board)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Editable Board"))
    }

    fun shareText(context: Context, subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "whiteboard" }
}
