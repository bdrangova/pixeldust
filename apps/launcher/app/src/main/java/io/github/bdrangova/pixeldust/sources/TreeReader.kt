package io.github.bdrangova.pixeldust.sources

import android.content.ContentResolver
import android.net.Uri
import android.os.CancellationSignal
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document as Doc
import androidx.core.net.toUri
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class TreeReader(private val resolver: ContentResolver) {
    fun readable(tree: String): Boolean = try {
        val uri = tree.toUri()
        val root = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
        resolver.query(root, arrayOf(Doc.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } == true
    } catch (_: RuntimeException) { false }

    fun candidate(doc: Document, signal: CancellationSignal? = null): Candidate {
        if (doc.descriptor == null) return Candidate(doc)
        val fd = resolver.openFileDescriptor(doc.uri.toUri(), "r", signal) ?: throw IOException()
        val bytes = android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readNBytes(1024 * 1024 + 1) }
        if (bytes.size > 1024 * 1024) throw IOException("Oversized playlist")
        return Candidate(doc, references(doc.ext, bytes.toString(Charsets.UTF_8).lines()))
    }

    suspend fun read(tree: Uri): List<Candidate> {
        val pending = ArrayDeque<Pair<String, String>>()
        pending.add(DocumentsContract.getTreeDocumentId(tree) to "")
        val seen = mutableSetOf<String>()
        val result = mutableListOf<Candidate>()
        val fields = arrayOf(Doc.COLUMN_DOCUMENT_ID, Doc.COLUMN_DISPLAY_NAME, Doc.COLUMN_MIME_TYPE)
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (dir, prefix) = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir)
            val cursor = resolver.query(children, fields, null, null, null) ?: throw IOException()
            cursor.use {
                while (it.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val id = it.getString(0) ?: throw IOException()
                    if (!seen.add(id)) continue
                    val path = prefix + (it.getString(1) ?: throw IOException())
                    val mime = it.getString(2) ?: "application/octet-stream"
                    if (mime == Doc.MIME_TYPE_DIR) {
                        pending.add(id to "$path/")
                        continue
                    }
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val doc = Document("file:${tree.authority}:$id", path, uri.toString(), mime)
                    result.add(candidate(doc))
                }
                if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                    it.extras.containsKey(DocumentsContract.EXTRA_ERROR)) throw IOException()
            }
        }
        return result
    }
}
