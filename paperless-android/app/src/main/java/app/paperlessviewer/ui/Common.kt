package app.paperlessviewer.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.paperlessviewer.data.Tag
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val germanDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/** Paperless sends dates as "2024-03-01" or "2024-03-01T00:00:00+01:00". */
fun formatDate(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return runCatching { LocalDate.parse(value.take(10)).format(germanDate) }.getOrDefault(value)
}

private fun parseColor(hex: String?): Color? =
    hex?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }

@Composable
fun TagChip(tag: Tag, modifier: Modifier = Modifier) {
    val background = parseColor(tag.color) ?: MaterialTheme.colorScheme.secondaryContainer
    val text = parseColor(tag.textColor) ?: MaterialTheme.colorScheme.onSecondaryContainer
    Surface(color = background, contentColor = text, shape = RoundedCornerShape(50), modifier = modifier) {
        Text(
            tag.name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
