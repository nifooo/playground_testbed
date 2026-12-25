package app.paperlessviewer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.paperlessviewer.data.PaperlessApi
import app.paperlessviewer.data.SessionStore
import app.paperlessviewer.ui.DocumentListScreen
import app.paperlessviewer.ui.DocumentScreen
import app.paperlessviewer.ui.LoginScreen
import app.paperlessviewer.ui.PaperlessTheme
import coil.ImageLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SessionStore(applicationContext)
        setContent {
            PaperlessTheme {
                App(store)
            }
        }
    }
}

@Composable
private fun App(store: SessionStore) {
    var session by remember { mutableStateOf(store.load()) }
    val current = session

    if (current == null) {
        LoginScreen(
            initialUrl = store.lastUrl(),
            onLoggedIn = {
                store.save(it)
                session = it
            },
        )
        return
    }

    val context = LocalContext.current
    val api = remember(current) { PaperlessApi(current.baseUrl, current.token) }
    val imageLoader = remember(api) {
        ImageLoader.Builder(context).okHttpClient(api.client).crossfade(true).build()
    }
    val logout = {
        store.clear()
        session = null
    }
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = "list") {
        composable("list") {
            DocumentListScreen(
                api = api,
                session = current,
                imageLoader = imageLoader,
                onOpenDocument = { id -> nav.navigate("doc/$id") },
                onLogout = logout,
            )
        }
        composable(
            "doc/{id}",
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            DocumentScreen(
                api = api,
                documentId = entry.arguments?.getInt("id") ?: 0,
                imageLoader = imageLoader,
                onBack = { nav.popBackStack() },
                onAuthError = logout,
            )
        }
    }
}
