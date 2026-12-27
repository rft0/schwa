package app.schwa.voice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.graph

enum class Screen(val parent: Screen?) {
    HOME(null), SETTINGS(HOME), MODELS(SETTINGS), LANGUAGE(SETTINGS), DICTIONARY(SETTINGS), SNIPPETS(SETTINGS), BUBBLE(SETTINGS), APP_LANGUAGE(SETTINGS), CREDITS(SETTINGS)
}

@Composable
fun AppUi() {
    val settings by LocalContext.current.graph.settings.settings.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    val colors = MaterialTheme.colorScheme

    CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
        Box(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
            if (!settings.onboardingDone) {
                Onboarding()
                return@Box
            }
            BackHandler(enabled = screen.parent != null) { screen = screen.parent!! }
            AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { shown ->
                val back = { screen = shown.parent ?: Screen.HOME }
                when (shown) {
                    Screen.HOME -> Home(open = { screen = it })
                    Screen.SETTINGS -> SettingsScreen(open = { screen = it }, onBack = back)
                    Screen.MODELS -> ModelsScreen(back)
                    Screen.LANGUAGE -> LanguageScreen(back)
                    Screen.APP_LANGUAGE -> AppLanguageScreen(back)
                    Screen.DICTIONARY -> DictionaryScreen(back)
                    Screen.SNIPPETS -> SnippetsScreen(back)
                    Screen.BUBBLE -> BubbleScreen(back)
                    Screen.CREDITS -> CreditsScreen(back)
                }
            }
        }
    }
}
