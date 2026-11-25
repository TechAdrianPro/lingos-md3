package dev.lingosmd3.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.lingosmd3.AppContainer
import dev.lingosmd3.R
import dev.lingosmd3.data.ParseException
import dev.lingosmd3.ui.screens.HomeData
import dev.lingosmd3.ui.screens.HomeScreen
import dev.lingosmd3.ui.screens.LessonScreen
import dev.lingosmd3.ui.screens.LoginScreen
import dev.lingosmd3.ui.screens.ProgressScreen
import dev.lingosmd3.ui.screens.SettingsScreen
import dev.lingosmd3.ui.screens.WordsetDetailScreen
import dev.lingosmd3.ui.screens.WordsetsScreen
import dev.lingosmd3.ui.theme.LingosTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private const val LOGIN = "login"
private const val MAIN = "main"
private const val LESSON = "lesson?unitId={unitId}"
private const val WORDSET = "wordset/{id}"

@Composable
fun LingosRoot(container: AppContainer) {
    LingosTheme {
        val nav = rememberNavController()
        val uri = LocalUriHandler.current
        val toLogin = {
            container.logout()
            nav.navigate(LOGIN) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
        }
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            NavHost(nav, startDestination = if (container.hasSavedLogin) MAIN else LOGIN) {
                composable(LOGIN) {
                    LoginScreen(container) { nav.navigate(MAIN) { popUpTo(LOGIN) { inclusive = true } } }
                }
                composable(MAIN) {
                    MainTabs(
                        container,
                        onStartLesson = { unit -> nav.navigate("lesson?unitId=${unit ?: -1}") },
                        onBrowse = { id -> nav.navigate("wordset/$id") },
                        onLogin = { toLogin() },
                    )
                }
                composable(LESSON, arguments = listOf(navArgument("unitId") { type = NavType.IntType; defaultValue = -1 })) { entry ->
                    val unit = entry.arguments?.getInt("unitId")?.takeIf { it >= 0 }
                    val vm: LessonViewModel = viewModel {
                        LessonViewModel(
                            container.api,
                            groupIdProvider = { container.api.dashboard().dashboard.currentGroup?.id ?: throw ParseException("brak grupy") },
                            unitId = unit,
                            autoPlay = { container.autoPlayAudio },
                        )
                    }
                    LessonScreen(vm, onExit = { nav.popBackStack() }, onLogin = { toLogin() }, onOpenUrl = { runCatching { uri.openUri(it) } })
                }
                composable(WORDSET, arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                    val id = entry.arguments!!.getInt("id")
                    val vm: LoadViewModel<dev.lingosmd3.data.WordsetDetailPage> = viewModel(key = "wordset$id") { LoadViewModel { container.api.wordset(id) } }
                    WordsetDetailScreen(
                        vm, onBack = { nav.popBackStack() },
                        onLearn = { nav.navigate("lesson?unitId=$it") }, onLogin = { toLogin() },
                    )
                }
            }
        }
    }
}

private enum class Tab(val label: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Rounded.Home),
    WORDSETS(R.string.nav_wordsets, Icons.Rounded.LibraryBooks),
    PROGRESS(R.string.nav_progress, Icons.Rounded.Insights),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings),
}

@Composable
private fun MainTabs(
    container: AppContainer,
    onStartLesson: (Int?) -> Unit,
    onBrowse: (Int) -> Unit,
    onLogin: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val api = container.api
    val home: LoadViewModel<HomeData> = viewModel(key = "home") {
        LoadViewModel {
            coroutineScope {
                val d = async { api.dashboard() }
                val w = async { runCatching { api.wordsets().wordsets }.getOrNull() }
                HomeData(d.await(), w.await())
            }
        }
    }
    val wordsets: LoadViewModel<dev.lingosmd3.data.WordsetsData> = viewModel(key = "wordsets") { LoadViewModel { api.wordsets().wordsets } }
    val progress: LoadViewModel<List<dev.lingosmd3.data.ProgressDay>> = viewModel(key = "progress") { LoadViewModel { api.progress().progress.days } }
    val homeState by home.state.collectAsStateWithLifecycle()
    var autoPlay by remember { mutableStateOf(container.autoPlayAudio) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEachIndexed { i, t ->
                item(
                    selected = tab == i, onClick = { tab = i },
                    icon = { Icon(t.icon, contentDescription = null) },
                    label = { Text(stringResource(t.label)) },
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            when (Tab.entries[tab]) {
                Tab.HOME -> HomeScreen(home, onStartLesson = { onStartLesson(null) }, onLogin = onLogin)
                Tab.WORDSETS -> WordsetsScreen(wordsets, onBrowse = onBrowse, onLearn = { onStartLesson(it) }, onLogin = onLogin)
                Tab.PROGRESS -> ProgressScreen(progress, onLogin = onLogin)
                Tab.SETTINGS -> SettingsScreen(
                    account = container.savedUser.orEmpty(),
                    group = (homeState as? Load.Ok)?.data?.page?.dashboard?.currentGroup?.name,
                    autoPlay = autoPlay,
                    onAutoPlay = { autoPlay = it; container.autoPlayAudio = it },
                    onLogout = onLogin,
                )
            }
        }
    }
}
