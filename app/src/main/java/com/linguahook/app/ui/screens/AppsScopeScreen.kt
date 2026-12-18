package com.linguahook.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linguahook.app.R
import com.linguahook.app.data.local.AppHookConfig
import com.linguahook.app.data.repository.InstalledAppItem
import com.linguahook.app.ui.AppsFilter
import com.linguahook.app.ui.LinguaHookUiState
import com.linguahook.app.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScopeScreen(
  uiState: LinguaHookUiState,
  onSearchChange: (String) -> Unit,
  onFilterChange: (AppsFilter) -> Unit,
  onRefreshApps: () -> Unit,
  onToggleAppEnabled: (InstalledAppItem, Boolean) -> Unit,
  onSaveAppConfig: (AppHookConfig) -> Unit,
  onClearAppCache: (String, String) -> Unit
) {
  var editingApp by remember { mutableStateOf<InstalledAppItem?>(null) }

  val filteredApps = remember(
    uiState.installedApps,
    uiState.appSearchQuery,
    uiState.appsFilter
  ) {
    val q = uiState.appSearchQuery.trim().lowercase()
    uiState.installedApps.filter { app ->
      val matchesFilter = when (uiState.appsFilter) {
        AppsFilter.USER_APPS -> !app.isSystemApp || app.config.isEnabled
        AppsFilter.ACTIVE_ONLY -> app.config.isEnabled
        AppsFilter.ALL_APPS -> true
      }
      val matchesQuery = q.isEmpty() ||
        app.appLabel.lowercase().contains(q) ||
        app.packageName.lowercase().contains(q)
      matchesFilter && matchesQuery
    }
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp)
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = uiState.appSearchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(R.string.apps_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("apps_search_input")
          )
          IconButton(
            onClick = onRefreshApps,
            modifier = Modifier.testTag("refresh_apps_button")
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh installed apps"
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          AppsFilter.entries.forEach { filter ->
            FilterChip(
              selected = uiState.appsFilter == filter,
              onClick = { onFilterChange(filter) },
              label = { Text(filter.label) },
              modifier = Modifier.testTag("apps_filter_${filter.name}")
            )
          }
        }
      }

      if (uiState.isLoadingApps) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          CircularProgressIndicator()
        }
      } else if (filteredApps.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Android,
              contentDescription = null,
              modifier = Modifier.size(48.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = "No matching apps found",
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = "Try switching to All + System or adjusting your search query.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(filteredApps, key = { it.packageName }) { app ->
            InstalledAppRow(
              app = app,
              onToggle = { enabled -> onToggleAppEnabled(app, enabled) },
              onConfigure = { editingApp = app }
            )
          }
        }
      }
    }
  }

  val target = editingApp
  if (target != null) {
    var draftConfig by remember(target.packageName) { mutableStateOf(target.config) }
    ModalBottomSheet(
      onDismissRequest = { editingApp = null }
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "Hook Rules: ${target.appLabel}",
          style = MaterialTheme.typography.titleLarge
        )
        Text(
          text = target.packageName,
          style = MonoCodeStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ConfigSwitchRow(
          title = "Safe Mode (View-Only Guard)",
          subtitle = "Disables Resources & Dialog hooks for maximum stability on sensitive apps",
          checked = draftConfig.safeMode,
          onCheckedChange = {
            draftConfig = draftConfig.copy(safeMode = it)
            onSaveAppConfig(draftConfig)
          }
        )
        ConfigSwitchRow(
          title = "Hook TextViews & Hints",
          subtitle = "Translates Buttons, Labels, RecyclerView items, and EditText hints",
          checked = draftConfig.hookTextViews,
          onCheckedChange = {
            draftConfig = draftConfig.copy(hookTextViews = it)
            onSaveAppConfig(draftConfig)
          }
        )
        ConfigSwitchRow(
          title = "Hook Menus & Toolbars",
          subtitle = "Translates overflow menus, action bars, and navigation titles",
          checked = draftConfig.hookMenus,
          onCheckedChange = {
            draftConfig = draftConfig.copy(hookMenus = it)
            onSaveAppConfig(draftConfig)
          }
        )
        ConfigSwitchRow(
          title = "Hook Dialogs & Alerts",
          subtitle = "Translates AlertDialog titles and confirmation messages",
          checked = draftConfig.hookDialogs && !draftConfig.safeMode,
          enabled = !draftConfig.safeMode,
          onCheckedChange = {
            draftConfig = draftConfig.copy(hookDialogs = it)
            onSaveAppConfig(draftConfig)
          }
        )
        ConfigSwitchRow(
          title = "Hook App Resources (getString)",
          subtitle = "Instant synchronous L1 replacement for static XML string lookups",
          checked = draftConfig.hookResources && !draftConfig.safeMode,
          enabled = !draftConfig.safeMode,
          onCheckedChange = {
            draftConfig = draftConfig.copy(hookResources = it)
            onSaveAppConfig(draftConfig)
          }
        )

        OutlinedButton(
          onClick = {
            onClearAppCache(target.packageName, target.appLabel)
            editingApp = null
          },
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(
            imageVector = Icons.Default.DeleteSweep,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Clear Unpinned Cache for App")
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@Composable
private fun InstalledAppRow(
  app: InstalledAppItem,
  onToggle: (Boolean) -> Unit,
  onConfigure: () -> Unit
) {
  val iconBitmap = remember(app.packageName) {
    app.icon?.toSafeImageBitmap(96)
  }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = if (app.config.isEnabled) 2.dp else 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onConfigure)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (iconBitmap != null) {
        Image(
          bitmap = iconBitmap,
          contentDescription = "${app.appLabel} icon",
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
        )
      } else {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Android, contentDescription = null)
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = app.appLabel,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (app.config.safeMode) {
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer,
              shape = RoundedCornerShape(6.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Shield,
                  contentDescription = null,
                  modifier = Modifier.size(11.dp),
                  tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                  text = "SAFE",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer
                )
              }
            }
          }
        }
        Text(
          text = app.packageName,
          style = MonoCodeStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (app.config.translatedCount > 0) {
          Text(
            text = "${app.config.translatedCount} strings translated",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary
          )
        }
      }

      IconButton(
        onClick = onConfigure,
        modifier = Modifier.testTag("app_config_${app.packageName}")
      ) {
        Icon(
          imageVector = Icons.Default.Tune,
          contentDescription = "Configure hook layers for ${app.appLabel}",
          modifier = Modifier.size(20.dp)
        )
      }

      Switch(
        checked = app.config.isEnabled,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag("app_toggle_${app.packageName}")
      )
    }
  }
}

@Composable
private fun ConfigSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean = true,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled
    )
  }
}

private fun Drawable.toSafeImageBitmap(sizePx: Int): ImageBitmap? {
  return runCatching {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    bitmap.asImageBitmap()
  }.getOrNull()
}
