package de.playground.rezepte.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import de.playground.rezepte.data.RecipeStore
import de.playground.rezepte.model.Recipe
import java.io.File

/** Bild aus dem Netz – mit Referer, weil manche Seiten sonst die Bilder sperren. */
@Composable
fun WebImage(
    url: String,
    referer: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onSuccess: ((AsyncImagePainter.State.Success) -> Unit)? = null,
    onError: ((AsyncImagePainter.State.Error) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(ctx)
            .data(url)
            .addHeader("Referer", referer)
            .addHeader("User-Agent", RecipeStore.USER_AGENT)
            .crossfade(true)
            .build(),
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
        onSuccess = onSuccess,
        onError = onError,
    )
}

/** Das gewählte Rezeptbild: lokale Kopie bevorzugt, sonst die Online-Adresse. */
@Composable
fun RecipeImage(recipe: Recipe, modifier: Modifier = Modifier) {
    val local = recipe.imageFile?.let(::File)?.takeIf { it.exists() }
    if (local != null) {
        AsyncImage(model = local, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else if (recipe.imageUrl != null) {
        WebImage(recipe.imageUrl, recipe.sourceUrl, modifier)
    }
}

fun Recipe.hasImage() = imageFile?.let { File(it).exists() } == true || imageUrl != null
