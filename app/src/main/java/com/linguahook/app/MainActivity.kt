package com.linguahook.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.linguahook.app.ui.MainViewModel
import com.linguahook.app.ui.screens.AppsScopeScreen
import com.linguahook.app.ui.screens.DictionaryScreen
import com.linguahook.app.ui.screens.ModelsAndLogsScreen
import com.linguahook.app.ui.screens.OverviewScreen
import com.linguahook.app.ui.theme.LinguaHookTheme

private data class NavDestination(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
)

private val DESTINATIONS = listOf(
  NavDestination(
    route = "overview",
    labelRes = R.string.nav_overview,
    selectedIcon = Icons.Filled.Home,
    unselectedIcon = Icons.Outlined.Home,
    testTag = "nav_overview"
  ),
  NavDestination(
    route = "apps",
    labelRes = R.string.nav_apps,
    selectedIcon = Icons.Filled.Apps,
    unselectedIcon = Icons.Outlined.Apps,
    testTag = "nav_apps"
  ),
  NavDestination(
    route = "dictionary",
    labelRes = R.string.nav_dictionary,
    selectedIcon = Icons.Filled.Book,
    unselectedIcon = Icons.Outlined.Book,
    testTag = "nav_dictionary"
  ),
  NavDestination(
    route = "models_logs",
    labelRes = R.string.nav_models,
    selectedIcon = Icons.Filled.CloudDownload,
    unselectedIcon = Icons.Outlined.CloudDownload,
    testTag = "nav_models_logs"
  )
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      LinguaHookTheme {
        LinguaHookApp()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinguaHookApp(viewModel: MainViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: "overview"
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.consumeSnackbar()
    }
  }

  fun navigateTo(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge
            )
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          )
        )
      },
      bottomBar = {
        if (!useNavigationRail) {
          NavigationBar {
            DESTINATIONS.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTo(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes)
                  )
                },
                label = { Text(stringResource(dest.labelRes)) },
                modifier = Modifier.testTag(dest.testTag)
              )
            }
          }
        }
      }
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        if (useNavigationRail) {
          NavigationRail {
            DESTINATIONS.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes)
                  )
                },
                label = { Text(stringResource(dest.labelRes)) },
                modifier = Modifier.testTag(dest.testTag)
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = "overview",
          modifier = Modifier.weight(1f)
        ) {
          composable("overview") {
            OverviewScreen(
              uiState = uiState,
              onToggleGlobal = viewModel::setGlobalEnabled,
              onSelectSourceLanguage = viewModel::setSourceLanguageCode,
              onSelectTargetLanguage = viewModel::setTargetLanguageCode,
              onSwapLanguages = viewModel::swapLanguages,
              onSandboxInputChange = viewModel::onSandboxInputChanged,
              onRunSandbox = viewModel::runSandboxTranslation,
              onSelectEngineMode = viewModel::setEngineMode,
              onToggleSkipEnglish = viewModel::setSkipEnglishText,
              onTogglePreservePlaceholders = viewModel::setPreservePlaceholders,
              onOpenAppsTab = { navigateTo("apps") }
            )
          }
          composable("apps") {
            AppsScopeScreen(
              uiState = uiState,
              onSearchChange = viewModel::onAppSearchChanged,
              onFilterChange = viewModel::onAppsFilterChanged,
              onRefreshApps = viewModel::refreshInstalledApps,
              onToggleAppEnabled = viewModel::toggleAppEnabled,
              onSaveAppConfig = viewModel::updateAppConfig,
              onClearAppCache = viewModel::clearPackageCache
            )
          }
          composable("dictionary") {
            DictionaryScreen(
              uiState = uiState,
              onSearchChange = viewModel::onDictionarySearchChanged,
              onFilterChange = viewModel::onDictionaryFilterChanged,
              onSaveOverride = viewModel::saveOverrideTranslation,
              onTogglePin = viewModel::togglePin,
              onDeleteEntry = viewModel::deleteTranslation,
              onClearUnpinned = viewModel::clearAllUnpinned,
              onExportJson = viewModel::exportDictionaryJson,
              onImportJson = viewModel::importDictionaryJson
            )
          }
          composable("models_logs") {
            ModelsAndLogsScreen(
              uiState = uiState,
              onDownloadPack = viewModel::downloadLanguagePack,
              onDeletePack = viewModel::deleteLanguagePack,
              onClearLogs = viewModel::clearLogs
            )
          }
        }
      }
    }
  }
}
