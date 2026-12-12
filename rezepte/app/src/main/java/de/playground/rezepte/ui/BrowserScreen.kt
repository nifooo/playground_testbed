package de.playground.rezepte.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/**
 * Eingebauter Browser: lädt die Seite wie ein normaler Browser (für Seiten, die den direkten Abruf
 * blockieren). "Rezept übernehmen" liest das HTML der angezeigten Seite aus.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: RecipeViewModel, startUrl: String) {
    val context = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(startUrl) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            // Mit zwei Fingern zoomen – falls ein Hinweis-Fenster nicht ganz ins Bild passt
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme
                    return scheme != "http" && scheme != "https" // z. B. intent:// nicht öffnen
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    currentUrl = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    currentUrl = url
                    pageTitle = view.title.orEmpty()
                }
            }
            webChromeClient = object : android.webkit.WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }
            }
            loadUrl(startUrl)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    // Zurück: erst innerhalb der Seite, dann zurück in die App
    BackHandler { if (webView.canGoBack()) webView.goBack() else vm.back() }

    vm.browserFailure?.let { html ->
        AlertDialog(
            onDismissRequest = { vm.browserFailure = null },
            title = { Text("Kein Rezept erkannt") },
            text = {
                Text(
                    "Auf dieser Seite hat die App kein Rezept gefunden. Ist die Seite ganz geladen? Dann noch " +
                        "einmal versuchen.\n\nWenn es dauerhaft nicht klappt, kannst du die Seite als Datei teilen " +
                        "(z. B. an dich selbst) – damit lässt sich die Erkennung für diese Website verbessern.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.browserFailure = null }) { Text("OK") } },
            dismissButton = {
                TextButton(onClick = {
                    vm.browserFailure = null
                    sharePageHtml(context, html, webView.url ?: currentUrl)
                }) { Text("Seite teilen") }
            },
        )
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                pageTitle.ifBlank { "Seite wird geladen …" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                currentUrl,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { vm.back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                        }
                    },
                )
                if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    Text(
                        "Cookie-Hinweis musst du nicht bestätigen – das Rezept steckt trotzdem in der Seite.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            webView.evaluateJavascript("document.documentElement.outerHTML") { result ->
                                val html = try {
                                    (Json.parseToJsonElement(result) as? JsonPrimitive)?.content
                                } catch (e: Exception) {
                                    null
                                }
                                if (html.isNullOrBlank()) vm.message = "Die Seite konnte nicht gelesen werden."
                                else vm.importFromBrowser(html, webView.url ?: currentUrl)
                            }
                        },
                        enabled = !vm.busy && progress >= 30,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        if (vm.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Rezept übernehmen")
                    }
                }
            }
        },
    ) { padding ->
        AndroidView(factory = { webView }, modifier = Modifier.padding(padding).fillMaxSize())
    }
}

/** Speichert das HTML der Seite im Cache und öffnet "Teilen" (zur Analyse der Erkennung). */
private fun sharePageHtml(context: android.content.Context, html: String, url: String) {
    val dir = java.io.File(context.cacheDir, "pdf").apply { mkdirs() }
    val name = (android.net.Uri.parse(url).host ?: "seite").replace(Regex("[^A-Za-z0-9.-]"), "_")
    val f = java.io.File(dir, "$name.html")
    f.writeText("<!-- Quelle: $url -->\n$html")
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/html")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Rezeptseite: $url")
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(android.content.Intent.createChooser(send, "Seite teilen"))
}
