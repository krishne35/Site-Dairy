package com.sitediary.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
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

private sealed interface PdfPreviewState {
    data object Loading : PdfPreviewState
    data class Ready(val pages: List<android.graphics.Bitmap>) : PdfPreviewState
    data object Error : PdfPreviewState
}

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
    var imageFailed by remember(uri) { mutableStateOf(false) }

    val bitmap = remember(uri, isPdf) {
        if (isPdf) null else runCatching {
            val input = if (uri.startsWith("/")) File(uri).inputStream()
            else context.contentResolver.openInputStream(Uri.parse(uri))
            input?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull().also { if (it == null && !isPdf) imageFailed = true }
    }

    val pdfState by produceState<PdfPreviewState>(initialValue = PdfPreviewState.Loading, key1 = uri, key2 = isPdf) {
        if (!isPdf) return@produceState
        value = withContext(Dispatchers.IO) {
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
                    val pages = (0 until renderer.pageCount).map { index ->
                        renderer.openPage(index).use { page ->
                            val width = (page.width * 1.5f).toInt().coerceAtLeast(1)
                            val height = (page.height * 1.5f).toInt().coerceAtLeast(1)
                            android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                                .also { page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                        }
                    }
                    if (pages.isEmpty()) PdfPreviewState.Error else PdfPreviewState.Ready(pages)
                } finally {
                    renderer.close()
                    pfd.close()
                }
            }.getOrDefault(PdfPreviewState.Error)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF0E110E)) {
            Box(Modifier.fillMaxSize()) {
                when {
                    isPdf -> when (val state = pdfState) {
                        PdfPreviewState.Loading -> Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                            Text("Rendering PDF…", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                        }
                        PdfPreviewState.Error -> Column(
                            Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
                            Text("Unable to preview this PDF", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text("Try opening it in an external PDF viewer.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                        }
                        is PdfPreviewState.Ready -> LazyColumn(
                            Modifier.fillMaxSize().padding(top = 72.dp, bottom = 16.dp).navigationBarsPadding(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(state.pages) { index, page ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        page.asImageBitmap(),
                                        contentDescription = "PDF page ${index + 1}",
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                        contentScale = ContentScale.FillWidth
                                    )
                                    Text(
                                        "Page ${index + 1} of ${state.pages.size}",
                                        color = Color.White.copy(alpha = 0.65f),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    bitmap != null -> Image(
                        bitmap.asImageBitmap(),
                        contentDescription = "Full-screen attachment preview with pinch and double-tap zoom",
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(uri) {
                                detectTapGestures(onDoubleTap = {
                                    if (imageScale > 1.2f) {
                                        imageScale = 1f; imageOffsetX = 0f; imageOffsetY = 0f
                                    } else {
                                        imageScale = 2.5f
                                    }
                                })
                            }
                            .pointerInput(uri) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    imageScale = (imageScale * zoom).coerceIn(1f, 5f)
                                    if (imageScale > 1f) {
                                        imageOffsetX += pan.x
                                        imageOffsetY += pan.y
                                    } else {
                                        imageOffsetX = 0f; imageOffsetY = 0f
                                    }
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
                    imageFailed -> Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
                        Text("Unable to preview this image", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }

                // Translucent scrim so header actions remain legible over bright PDFs and photos.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 16.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = attachment.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isPdf && imageScale > 1.05f) {
                        IconButton(onClick = { imageScale = 1f; imageOffsetX = 0f; imageOffsetY = 0f }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Reset zoom", tint = Color.White)
                        }
                    }
                    IconButton(onClick = { openAttachment(context, attachment.uri, attachment.mime) }) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = "Open externally", tint = Color.White)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
                    }
                }

                if (!isPdf && bitmap != null && imageScale <= 1.05f) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp),
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Text(
                            "Pinch or double-tap to zoom",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.size(0.dp))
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
