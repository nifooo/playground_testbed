package app.paperlessviewer.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/** Android's PdfRenderer allows one open page at a time, so all access goes through a lock. */
private class PdfDocument(file: File) : Closeable {
    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }
    private val lock = Mutex()
    private var closed = false

    /** Width and height of every page in PDF points. */
    val pageSizes: List<Pair<Int, Int>> = (0 until renderer.pageCount).map { i ->
        val page = renderer.openPage(i)
        try {
            page.width to page.height
        } finally {
            page.close()
        }
    }

    suspend fun render(index: Int, widthPx: Int): Bitmap? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (closed) return@withContext null
            val page = renderer.openPage(index)
            try {
                val heightPx = (widthPx.toLong() * page.height / page.width).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            } finally {
                page.close()
            }
        }
    }

    override fun close() {
        // Waits for a render in progress before the renderer goes away.
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                closed = true
                renderer.close()
                descriptor.close()
            }
        }
    }
}

/** Shows every page of a PDF file in a scrolling list with pinch zoom. */
@Composable
fun PdfViewer(file: File, modifier: Modifier = Modifier, onUnreadable: @Composable (Throwable) -> Unit) {
    val pdf = remember(file) { runCatching { PdfDocument(file) } }
    DisposableEffect(pdf) {
        onDispose { pdf.getOrNull()?.close() }
    }
    val document = pdf.getOrElse {
        onUnreadable(it)
        return
    }

    val zoom = remember(file) { ZoomState() }
    val listState = rememberLazyListState()
    val pageCount = document.pageSizes.size
    val currentPage by remember { derivedStateOf { listState.firstVisibleItemIndex + 1 } }

    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)) {
        // Rendered sharper than the screen so zooming in stays readable; capped to save memory.
        val renderWidth = (constraints.maxWidth * 1.5f).toInt().coerceIn(600, 2000)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .pinchZoom(zoom, panVertically = false),
        ) {
            items(pageCount) { index ->
                val (w, h) = document.pageSizes[index]
                val bitmap by produceState<ImageBitmap?>(null, document, index, renderWidth) {
                    value = document.render(index, renderWidth)?.asImageBitmap()
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(w.toFloat() / h.coerceAtLeast(1))
                        .background(androidx.compose.ui.graphics.Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = bitmap
                    if (bmp != null) {
                        Image(bmp, contentDescription = "Seite ${index + 1}", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxSize())
                    } else {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
            }
        }
        if (pageCount > 1) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f),
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    "$currentPage / $pageCount",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}
