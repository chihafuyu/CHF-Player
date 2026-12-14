package com.chfplayer.app.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chfplayer.app.AppContainer
import com.chfplayer.app.PipState
import com.chfplayer.app.R
import com.chfplayer.app.ui.detail.DetailScreen
import com.chfplayer.app.ui.home.HomeScreen
import com.chfplayer.app.ui.home.HomeViewModel
import com.chfplayer.app.ui.home.RailGridScreen
import com.chfplayer.app.ui.library.LibraryScreen
import com.chfplayer.app.ui.player.PlayerArgs
import com.chfplayer.app.ui.player.PlayerScreen
import com.chfplayer.app.ui.search.SearchScreen
import com.chfplayer.app.ui.settings.AboutScreen
import com.chfplayer.app.ui.settings.SettingsScreen

private data class TopDestination(
    val route: String,
    @StringRes val labelRes: Int,
)

@Composable
fun AppNav(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val inPip by PipState.isInPip

    val destinations =
        listOf(
            TopDestination("home", R.string.nav_home),
            TopDestination("search", R.string.nav_search),
            TopDestination("library", R.string.nav_library),
            TopDestination("settings", R.string.nav_settings),
        )
    val showBottomBar = !inPip && destinations.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    destinations.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector =
                                        when (destination.route) {
                                            "home" -> Icons.Filled.Home
                                            "search" -> Icons.Filled.Search
                                            "settings" -> Icons.Filled.Settings
                                            else -> Icons.Filled.Favorite
                                        },
                                    contentDescription = stringResource(destination.labelRes),
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
        ) {
            composable("home") {
                val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(container.repository))
                HomeScreen(
                    viewModel = vm,
                    onOpenDetail = { item -> navController.navigate("detail/${item.type}/${item.id}") },
                    onOpenRail = { key -> navController.navigate("rail/$key") },
                )
            }

            composable("search") {
                SearchScreen(
                    repo = container.repository,
                    onOpenDetail = { item -> navController.navigate("detail/${item.type}/${item.id}") },
                )
            }

            composable("library") {
                LibraryScreen(
                    store = container.store,
                    onOpenDetail = { item -> navController.navigate("detail/${item.type}/${item.id}") },
                    onPlayHistory = { entry ->
                        navController.navigate(
                            "player/${entry.type}/${entry.id}" +
                                "?season=${entry.season}&episode=${entry.episode}" +
                                "&title=${Uri.encode(entry.title)}",
                        )
                    },
                )
            }

            composable("settings") {
                SettingsScreen(
                    store = container.store,
                    onOpenAbout = { navController.navigate("about") },
                )
            }

            composable("about") {
                AboutScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = "rail/{key}",
                arguments = listOf(navArgument("key") { type = NavType.StringType }),
            ) { entry ->
                val key = entry.arguments?.getString("key").orEmpty()
                RailGridScreen(
                    repo = container.repository,
                    railKey = key,
                    onOpenDetail = { item -> navController.navigate("detail/${item.type}/${item.id}") },
                )
            }

            composable(
                route = "detail/{type}/{id}",
                arguments =
                    listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType },
                    ),
            ) { entry ->
                val type = entry.arguments?.getString("type").orEmpty()
                val id = entry.arguments?.getString("id").orEmpty()
                DetailScreen(
                    containerRepo = container.repository,
                    containerStore = container.store,
                    type = type,
                    id = id,
                    onBack = { navController.popBackStack() },
                    onPlay = { season, episode, title, animeTotal, tvSpec ->
                        navController.navigate(
                            "player/$type/$id?season=$season&episode=$episode&title=${Uri.encode(title)}" +
                                "&animeTotal=$animeTotal&tvSpec=${Uri.encode(tvSpec)}",
                        )
                    },
                    onOpenDetail = { item -> navController.navigate("detail/${item.type}/${item.id}") },
                )
            }

            composable(
                route = "player/{type}/{id}?season={season}&episode={episode}&title={title}&animeTotal={animeTotal}&tvSpec={tvSpec}",
                arguments =
                    listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType },
                        navArgument("season") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                        navArgument("episode") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                        navArgument("title") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("animeTotal") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                        navArgument("tvSpec") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
            ) { entry ->
                val args =
                    PlayerArgs(
                        id = entry.arguments?.getString("id").orEmpty(),
                        type = entry.arguments?.getString("type").orEmpty(),
                        title =
                            entry.arguments
                                ?.getString("title")
                                ?.let { Uri.decode(it) }
                                .orEmpty(),
                        season = entry.arguments?.getInt("season") ?: 0,
                        episode = entry.arguments?.getInt("episode") ?: 0,
                        animeTotalEpisodes = entry.arguments?.getInt("animeTotal") ?: 0,
                        tvSeasonsSpec =
                            entry.arguments
                                ?.getString("tvSpec")
                                ?.let { Uri.decode(it) }
                                .orEmpty(),
                    )
                PlayerScreen(
                    repo = container.repository,
                    store = container.store,
                    args = args,
                    onBack = { navController.popBackStack() },
                    onPlayNext = { nextSeason, nextEpisode ->
                        val route =
                            "player/${args.type}/${args.id}?season=$nextSeason&episode=$nextEpisode" +
                                "&title=${Uri.encode(args.title)}" +
                                "&animeTotal=${args.animeTotalEpisodes}&tvSpec=${Uri.encode(args.tvSeasonsSpec)}"
                        navController.navigate(route) {
                            popUpTo(navController.currentDestination?.id ?: navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
    }
}
