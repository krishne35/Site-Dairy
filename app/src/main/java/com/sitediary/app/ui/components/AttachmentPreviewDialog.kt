package com.sitediary.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class JournalAttachmentDraft(
    val id: String?,
    val name: String,
    val mime: String,
    val uri: String
)

@Composable
fun AttachmentPreviewDialog(
    context: Context,
    attachment: JournalAttachmentDraft,
    onDismiss: () -> Unit
) {
    val uri = attachment.uri
    val isPdf = attachment.mime.equals("application/pdf", true) || uri.endsWith(".pdf", true)
    var imageScale by remember(uri) { mutableFloatStateOf(1f) }
    var imageOffsetX by remember(uri) { mutableFloatStateOf(0f) }
    var imageOffsetY by remember(uri) { mutableFloatStateOf(0f) }
    val bitmap = remember(uri, isPdf) {
        if (isPdf) null else runCatching {
            val input = if (uri.startsWith("/")) File(uri).inputStream()
            else context.contentResolver.openInputStream(Uri.parse(uri))
            input?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    val pdfPages by produceState<List<android.graphics.Bitmap>>(initialValue = emptyList(), key1 = uri, key2 = isPdf) {
        if (isPdf) value = withContext(Dispatchers.IO) {
            runCatching {
                val file = if (uri.startsWith("/")) File(uri)
                else File(context.cacheDir, "preview_${System.currentTimeMillis()}.pdf").also { target ->
                    val input = context.contentResolver.openInputStream(Uri.parse(uri))
                        ?: throw IllegalStateException("Attachment is no longer available")
                    input.use { source -> target.outputStream().use { source.copyTo(it) } }
                }
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                try {
                    (0 until renderer.pageCount).map { index ->
                        renderer.openPage(index).use { page ->
                            val width = (page.width * 1.5f).toInt().coerceAtLeast(1)
                            val height = (page.height * 1.5f).toInt().coerceAtLeast(1)
                            android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                                .also { page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                        }
                    }
                } finally {
                    renderer.close()
                    pfd.close()
                }
            }.getOrDefault(emptyList())
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                if (isPdf) {
                    if (pdfPages.isEmpty()) {
                        Text("Unable to preview this PDF", color = Color.White, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
                            Modifier.fillMaxSize().padding(top = 52.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            items(pdfPages) { page ->
                                Image(
                                    page.asImageBitmap(),
                                    contentDescription = "PDF page",
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                    contentScale = ContentScale.FillWidth
                                )
                            }
                        }
                    }
                } else if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        contentDescription = "Full-screen attachment preview with pinch zoom",
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(uri) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    imageScale = (imageScale * zoom).coerceIn(1f, 5f)
                                    imageOffsetX += pan.x
                                    imageOffsetY += pan.y
                                }
                            }
                            .graphicsLayer {
                                scaleX = imageScale
                                scaleY = imageScale
                                translationX = imageOffsetX
                                translationY = imageOffsetY
                            },
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text("Unable to preview this image", color = Color.White, modifier = Modifier.align(Alignment.Center))
                }
                Text(attachment.name, color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(16.dp))
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }
        }
    }
}

fun openAttachment(context: Context, rawUri: String, mime: String) {
    runCatching {
        val viewUri = if (rawUri.startsWith("/")) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(rawUri))
        } else Uri.parse(rawUri)
        val resolvedMime = mime.takeIf { it.isNotBlank() && it != "image/*" }
            ?: if (rawUri.endsWith(".pdf", true)) "application/pdf" else "image/*"
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(viewUri, resolvedMime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Open attachment"))
    }.onFailure {
        Toast.makeText(context, "No app found to open this attachment", Toast.LENGTH_LONG).show()
    }
}
