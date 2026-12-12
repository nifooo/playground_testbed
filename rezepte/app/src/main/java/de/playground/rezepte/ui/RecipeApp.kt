package de.playground.rezepte.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun RecipeApp(vm: RecipeViewModel) {
    val screen = vm.screen
    val snackbar = remember { SnackbarHostState() }
    vm.message?.let { msg ->
        LaunchedEffect(msg) {
            snackbar.showSnackbar(msg)
            vm.message = null
        }
    }
    BackHandler(enabled = screen != Screen.Home || vm.tab != Tab.RECIPES) { vm.back() }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen(vm)
                Screen.Import -> ImportScreen(vm)
                is Screen.PickImage -> ImagePickerScreen(vm, s.recipeId)
                is Screen.Detail -> DetailScreen(vm, s.recipeId)
                is Screen.Browser -> BrowserScreen(vm, s.url)
            }
        }
        ImportDialog(vm)
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(bottom = if (screen == Screen.Home) 88.dp else 8.dp),
        )
    }
}

/** Startseite mit unterer Navigation: Rezepte · Wochenplan · Einkauf. */
@Composable
private fun HomeScreen(vm: RecipeViewModel) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = vm.tab == t,
                        onClick = { vm.tab = t },
                        label = { Text(t.label) },
                        icon = {
                            when (t) {
                                Tab.RECIPES -> Icon(Icons.AutoMirrored.Filled.List, null)
                                Tab.WEEK -> Icon(Icons.Default.DateRange, null)
                                Tab.SHOPPING -> {
                                    val open = vm.shopping.count { !it.checked }
                                    BadgedBox(badge = { if (open > 0) Badge { Text("$open") } }) {
                                        Icon(Icons.Default.ShoppingCart, null)
                                    }
                                }
                            }
                        },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(bottom = pad.calculateBottomPadding())) {
            when (vm.tab) {
                Tab.RECIPES -> ListScreen(vm)
                Tab.WEEK -> WeekScreen(vm)
                Tab.SHOPPING -> ShoppingScreen(vm)
            }
        }
    }
}
