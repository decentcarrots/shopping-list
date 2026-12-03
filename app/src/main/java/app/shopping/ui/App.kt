package app.shopping.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shopping.BuildConfig
import app.shopping.MainViewModel
import app.shopping.Screen
import app.shopping.data.Ordering
import app.shopping.data.Provider
import app.shopping.ui.theme.AppTheme
import app.shopping.ui.theme.Contrast
import app.shopping.ui.theme.LocalAppColors
import app.shopping.ui.theme.LocalMotionScale
import app.shopping.ui.theme.ms

private enum class Dest(val order: Int) { LOADING(0), SETUP(1), LOGIN(2), PICKER(3), MAIN(4), COMPLETED(5) }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ShoppingApp(vm: MainViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as ComponentActivity

    // Recolour the system bars with the theme; icons follow the background's lightness.
    LaunchedEffect(s.theme.background) {
        val dark = Contrast.isDark(s.theme.background)
        val transparent = Color.Transparent.toArgb()
        val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    AppTheme(s.theme.background, s.theme.text) {
        val c = LocalAppColors.current
        val scale = LocalMotionScale.current
        val knownKeys = remember(s.listId) { mutableSetOf<String>() }
        val dest = when (s.screen) {
            Screen.LOADING -> Dest.LOADING
            Screen.SETUP -> Dest.SETUP
            Screen.KEEP_LOGIN, Screen.TODOIST_LOGIN -> Dest.LOGIN
            Screen.PICKER -> Dest.PICKER
            Screen.MAIN -> if (s.showCompleted) Dest.COMPLETED else Dest.MAIN
        }
        val providerLabel = s.provider?.label.orEmpty()

        Box(Modifier.fillMaxSize().background(c.background).semantics { testTagsAsResourceId = true }) {
            AnimatedContent(
                targetState = dest,
                transitionSpec = {
                    val dir = if (targetState.order >= initialState.order) 1 else -1
                    val d = scale.ms(280)
                    (fadeIn(tween(d)) + slideInHorizontally(tween(d)) { w -> dir * w / 6 }) togetherWith
                        (fadeOut(tween(scale.ms(180))) + slideOutHorizontally(tween(d)) { w -> -dir * w / 6 })
                },
                label = "screens",
            ) { d ->
                when (d) {
                    Dest.LOADING -> Box(Modifier.fillMaxSize())
                    Dest.SETUP -> SetupScreen(vm::chooseProvider)
                    Dest.LOGIN -> if (s.provider == Provider.TODOIST) {
                        TodoistLoginScreen(s.busy, s.message, vm::todoistSignIn, vm::switchProvider)
                    } else {
                        KeepLoginScreen(s.keepEmail, s.busy, s.message, { e, t, p -> vm.keepSignIn(e, t, p) }, vm::switchProvider)
                    }
                    Dest.PICKER -> PickerScreen(
                        providerLabel = providerLabel,
                        lists = s.lists,
                        loading = s.listsLoading,
                        offline = s.offline,
                        message = s.message,
                        onClearMessage = vm::clearMessage,
                        onPick = { vm.selectList(it) },
                        onCreate = { vm.createList(it) },
                        onSettings = { vm.showSettings(true) },
                    )
                    Dest.MAIN -> ShoppingScreen(
                        title = s.listTitle,
                        items = Ordering.unchecked(s.items),
                        loaded = s.itemsLoaded,
                        offline = s.offline,
                        message = s.message,
                        knownKeys = knownKeys,
                        onClearMessage = vm::clearMessage,
                        onLists = { vm.openLists() },
                        onCompleted = { vm.showCompleted(true) },
                        onSettings = { vm.showSettings(true) },
                        onAdd = vm::add,
                        onComplete = { vm.setChecked(it.id, true) },
                        onDelete = { vm.delete(it.id) },
                    )
                    Dest.COMPLETED -> CompletedScreen(
                        items = Ordering.completed(s.items, s.tickTimes),
                        onBack = { vm.showCompleted(false) },
                        onUntick = { vm.setChecked(it.id, false) },
                    )
                }
            }
            if (s.screen == Screen.MAIN || s.screen == Screen.PICKER) {
                SettingsPanel(
                    visible = s.showSettings,
                    theme = s.theme,
                    listTitle = s.listTitle.takeIf { s.listId != null },
                    providerLabel = providerLabel,
                    version = BuildConfig.VERSION_NAME,
                    onClose = { vm.showSettings(false) },
                    onPreset = vm::setPreset,
                    onCustomText = vm::setCustomText,
                    onSwitchList = { vm.openLists() },
                    onSwitchProvider = vm::switchProvider,
                    onSignOut = { vm.signOut() },
                )
            }
        }
    }
}
