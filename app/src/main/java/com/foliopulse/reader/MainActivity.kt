package com.foliopulse.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.foliopulse.reader.ui.MainViewModel
import com.foliopulse.reader.ui.screens.ArticleReaderScreen
import com.foliopulse.reader.ui.screens.BookReaderScreen
import com.foliopulse.reader.ui.screens.FeedsScreen
import com.foliopulse.reader.ui.screens.KindleScreen
import com.foliopulse.reader.ui.screens.LibraryScreen
import com.foliopulse.reader.ui.screens.NewsScreen
import com.foliopulse.reader.ui.theme.FolioPulseTheme

private enum class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    LIBRARY("library", "Library", Icons.Default.AutoStories),
    KINDLE("kindle", "Kindle", Icons.Default.CloudQueue),
    NEWS("news", "News", Icons.Default.Newspaper),
    FEEDS("feeds", "Feeds", Icons.Default.RssFeed)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FolioPulseApp

        setContent {
            FolioPulseTheme {
                val viewModel: MainViewModel = viewModel(factory = MainViewModel.factory(app))
                FolioPulseRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun FolioPulseRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val statusMessage by viewModel.statusMessage.collectAsState()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val topRoutes = remember { TopTab.entries.map { it.route }.toSet() }
    val showBottomBar = currentDestination?.route in topRoutes

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = TopTab.LIBRARY.route
            ) {
                composable(TopTab.LIBRARY.route) {
                    LibraryScreen(
                        viewModel = viewModel,
                        onOpenBook = { bookId -> navController.navigate("reader/$bookId") },
                        onOpenKindleTab = {
                            navController.navigate(TopTab.KINDLE.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
                composable(TopTab.KINDLE.route) {
                    KindleScreen(viewModel = viewModel)
                }
                composable(TopTab.NEWS.route) {
                    NewsScreen(
                        viewModel = viewModel,
                        onOpenArticle = { articleId -> navController.navigate("article/$articleId") }
                    )
                }
                composable(TopTab.FEEDS.route) {
                    FeedsScreen(viewModel = viewModel)
                }
                composable(
                    route = "reader/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.LongType })
                ) { entry ->
                    val bookId = entry.arguments?.getLong("bookId") ?: return@composable
                    BookReaderScreen(
                        bookId = bookId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "article/{articleId}",
                    arguments = listOf(navArgument("articleId") { type = NavType.LongType })
                ) { entry ->
                    val articleId = entry.arguments?.getLong("articleId") ?: return@composable
                    ArticleReaderScreen(
                        articleId = articleId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
