package app.paperlessviewer.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF17541F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9D7BC),
    onPrimaryContainer = Color(0xFF002107),
    secondary = Color(0xFF52634F),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9ED29F),
    onPrimary = Color(0xFF003910),
    primaryContainer = Color(0xFF17541F),
    onPrimaryContainer = Color(0xFFB9D7BC),
    secondary = Color(0xFFB9CCB4),
)

/** Material 3 theme; uses the wallpaper colours on Android 12 and newer. */
@Composable
fun PaperlessTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
