package com.nightstand.launcher.data

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Photos from one folder that the person picked. The app can see no other files. */
class PhotoRepo(private val context: Context) {

    suspend fun list(folder: Uri): List<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                folder, DocumentsContract.getTreeDocumentId(folder),
            )
            val columns = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            context.contentResolver.query(children, columns, null, null, null)?.use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        if (rows.getString(1).orEmpty().startsWith("image/")) {
                            add(DocumentsContract.buildDocumentUriUsingTree(folder, rows.getString(0)))
                        }
                    }
                }
            }.orEmpty()
        }.onFailure { Log.w("Photos", "Can't read the folder: ${it.message}") }.getOrDefault(emptyList())
    }

    /** @return the photo, no larger than the screen needs, or null if it can't be read */
    suspend fun load(photo: Uri, screen: Size): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, photo)) { decoder, info, _ ->
                val shrink = max(1, minOf(info.size.width / screen.width, info.size.height / screen.height))
                decoder.setTargetSampleSize(shrink)
            }.asImageBitmap()
        }.onFailure { Log.w("Photos", "Can't open a photo: ${it.message}") }.getOrNull()
    }
}
