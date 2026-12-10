package de.playground.rezepte.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable

@Composable
fun RecipeApp(vm: RecipeViewModel) {
    val screen = vm.screen
    BackHandler(enabled = screen != Screen.List) { vm.back() }
    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "screen",
    ) { s ->
        when (s) {
            Screen.List -> ListScreen(vm)
            Screen.Import -> ImportScreen(vm)
            is Screen.PickImage -> ImagePickerScreen(vm, s.recipeId)
            is Screen.Detail -> DetailScreen(vm, s.recipeId)
        }
    }
}
