package com.demongroker.stash.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.demongroker.stash.ui.detail.DetailScreen
import com.demongroker.stash.ui.inbox.InboxScreen
import com.demongroker.stash.ui.library.LibraryScreen
import com.demongroker.stash.ui.today.TodayScreen
import kotlinx.serialization.Serializable

@Serializable
data object TodayRoute

@Serializable
data class LibraryRoute(val filter: String = FILTER_ALL)

@Serializable
data class DetailRoute(val id: String)

@Serializable
data object InboxRoute

const val FILTER_ALL = "all"

@Composable
fun StashApp(openToday: Boolean = false, onOpenTodayHandled: () -> Unit = {}) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val destination = backStackEntry?.destination
  val onDetail = destination?.hasRoute(DetailRoute::class) == true

  fun select(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  LaunchedEffect(openToday) {
    if (openToday) {
      select(TodayRoute)
      onOpenTodayHandled()
    }
  }

  Scaffold(
    // Screens own the status-bar inset via their TopAppBar; applying it here too
    // pushed the header down twice. Only the bottom bar inset is handled here.
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    bottomBar = {
      if (!onDetail) {
        NavigationBar {
          NavigationBarItem(
            selected = destination?.hasRoute(TodayRoute::class) == true,
            onClick = { select(TodayRoute) },
            icon = { Icon(Icons.Default.Home, null) },
            label = { Text("Today") },
          )
          NavigationBarItem(
            selected = destination?.hasRoute(LibraryRoute::class) == true,
            onClick = { select(LibraryRoute()) },
            icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
            label = { Text("Library") },
          )
          NavigationBarItem(
            selected = destination?.hasRoute(InboxRoute::class) == true,
            onClick = { select(InboxRoute) },
            icon = { Icon(Icons.Default.Email, null) },
            label = { Text("Inbox") },
          )
        }
      }
    },
  ) { padding ->
    NavHost(
      navController = navController,
      startDestination = TodayRoute,
      modifier = Modifier.padding(padding),
    ) {
      composable<TodayRoute> {
        TodayScreen(
          onOpenFilter = { filter -> navController.navigate(LibraryRoute(filter)) },
        )
      }
      composable<LibraryRoute> { entry ->
        val route = entry.toRoute<LibraryRoute>()
        LibraryScreen(
          initialFilter = route.filter,
          onOpenTitle = { id -> navController.navigate(DetailRoute(id)) },
        )
      }
      composable<InboxRoute> {
        InboxScreen()
      }
      composable<DetailRoute> { entry ->
        val route = entry.toRoute<DetailRoute>()
        DetailScreen(
          titleId = route.id,
          onBack = { navController.popBackStack() },
        )
      }
    }
  }
}
