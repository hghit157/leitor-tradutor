package com.multifontes.leitor.tradutor.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.data.settings.SettingsStore
import com.multifontes.leitor.tradutor.ui.screens.CloudflareScreen
import com.multifontes.leitor.tradutor.ui.screens.DetailsScreen
import com.multifontes.leitor.tradutor.ui.screens.ExploreScreen
import com.multifontes.leitor.tradutor.ui.screens.ExtensionsScreen
import com.multifontes.leitor.tradutor.ui.screens.HistoryScreen
import com.multifontes.leitor.tradutor.ui.screens.LibraryScreen
import com.multifontes.leitor.tradutor.ui.screens.MoreScreen
import com.multifontes.leitor.tradutor.ui.screens.ReaderScreen
import com.multifontes.leitor.tradutor.ui.screens.SettingsScreen
import com.multifontes.leitor.tradutor.ui.screens.UpdatesScreen
import java.net.URLDecoder
import java.net.URLEncoder

/** Rotas do app. Os ids vão codificados (podem conter "/" ou ":"). */
object Routes {
    const val LIBRARY = "library"
    const val UPDATES = "updates"
    const val HISTORY = "history"
    const val EXPLORE = "explore"
    const val MORE = "more"
    const val SETTINGS = "settings"
    const val EXTENSIONS = "extensions"
    const val CLOUDFLARE = "cloudflare"
    const val DETAILS = "details/{workKey}"
    const val READER = "reader/{workKey}/{chapterId}"

    fun details(workKey: String): String =
        "details/${encode(workKey)}"

    fun reader(workKey: String, chapterId: String): String =
        "reader/${encode(workKey)}/${encode(chapterId)}"

    fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, Charsets.UTF_8.name())
    }.getOrDefault(value)
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val BOTTOM_TABS = listOf(
    BottomTab(Routes.LIBRARY, "Biblioteca", Icons.Default.LibraryBooks),
    BottomTab(Routes.UPDATES, "Atualizações", Icons.Default.Update),
    BottomTab(Routes.HISTORY, "Histórico", Icons.Default.History),
    BottomTab(Routes.EXPLORE, "Explorar", Icons.Default.Explore),
    BottomTab(Routes.MORE, "Mais", Icons.Default.MoreHoriz),
)

/**
 * Navegação do Otaku Translate: 5 abas na barra inferior, estilo
 * Komikku (Biblioteca, Atualizações, Histórico, Explorar, Mais) +
 * Detalhes e Leitor sem barra; Extensões e Ajustes abrem a partir
 * de Mais, também sem barra. Sem anime, sem player.
 */
@Composable
fun NavGraph(
    navController: NavHostController,
    repository: LibraryRepository,
    settingsStore: SettingsStore,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = BOTTOM_TABS.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    BOTTOM_TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                            label = { Text(text = tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LIBRARY,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    repository = repository,
                    onWorkClick = { workKey ->
                        navController.navigate(Routes.details(workKey))
                    },
                )
            }
            composable(Routes.UPDATES) {
                UpdatesScreen(
                    repository = repository,
                    onWorkClick = { work ->
                        navController.navigate(Routes.details(LibraryRepository.workKey(work)))
                    },
                )
            }
            composable(Routes.HISTORY) {
                HistoryScreen(
                    repository = repository,
                    onWorkClick = { workKey ->
                        navController.navigate(Routes.details(workKey))
                    },
                    onChapterClick = { workKey, chapterId ->
                        navController.navigate(Routes.reader(workKey, chapterId))
                    },
                )
            }
            composable(Routes.EXPLORE) {
                ExploreScreen(
                    repository = repository,
                    onWorkClick = { work ->
                        navController.navigate(Routes.details(LibraryRepository.workKey(work)))
                    },
                )
            }
            composable(Routes.MORE) {
                MoreScreen(
                    onExtensionsClick = { navController.navigate(Routes.EXTENSIONS) },
                    onSettingsClick = { navController.navigate(Routes.SETTINGS) },
                    onCloudflareClick = { navController.navigate(Routes.CLOUDFLARE) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settingsStore = settingsStore,
                    onExtensionsClick = { navController.navigate(Routes.EXTENSIONS) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.EXTENSIONS) {
                ExtensionsScreen(
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.CLOUDFLARE) {
                CloudflareScreen(
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.DETAILS,
                arguments = listOf(navArgument("workKey") { type = NavType.StringType }),
            ) { entry ->
                val workKey = Routes.decode(entry.arguments?.getString("workKey").orEmpty())
                DetailsScreen(
                    workKey = workKey,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onChapterClick = { key, chapter ->
                        navController.navigate(Routes.reader(key, chapter.id))
                    },
                )
            }
            composable(
                route = Routes.READER,
                arguments = listOf(
                    navArgument("workKey") { type = NavType.StringType },
                    navArgument("chapterId") { type = NavType.StringType },
                ),
            ) { entry ->
                val workKey = Routes.decode(entry.arguments?.getString("workKey").orEmpty())
                val chapterId = Routes.decode(entry.arguments?.getString("chapterId").orEmpty())
                ReaderScreen(
                    workKey = workKey,
                    chapterId = chapterId,
                    repository = repository,
                    settingsStore = settingsStore,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
