package com.linguahook.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.linguahook.app.R
import com.linguahook.app.data.local.HookDiagnosticLog
import com.linguahook.app.translation.OfflineLanguagePack
import com.linguahook.app.ui.LinguaHookUiState
import com.linguahook.app.ui.theme.MonoCodeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ModelsAndLogsScreen(
  uiState: LinguaHookUiState,
  onDownloadPack: (OfflineLanguagePack) -> Unit,
  onDeletePack: (OfflineLanguagePack) -> Unit,
  onClearLogs: () -> Unit
) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "ML Kit Offline Language Packs",
            style = MaterialTheme.typography.titleLarge
          )
          Text(
            text = "Download on-device Google ML Kit models for instant offline translation without network latency.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      items(uiState.offlinePacks, key = { it.code }) { pack ->
        val isDownloading = uiState.downloadingPackCodes.contains(pack.code)
        LanguagePackRow(
          pack = pack,
          isDownloading = isDownloading,
          onDownload = { onDownloadPack(pack) },
          onDelete = { onDeletePack(pack) }
        )
      }

      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column {
            Text(
              text = "Hook Diagnostics & Logs",
              style = MaterialTheme.typography.titleLarge
            )
            Text(
              text = "Recent LSPosed attachment & sandbox events",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (uiState.hookLogs.isNotEmpty()) {
            TextButton(
              onClick = onClearLogs,
              modifier = Modifier.testTag("clear_logs_button")
            ) {
              Icon(
                imageVector = Icons.Default.DeleteSweep,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Clear")
            }
          }
        }
      }

      if (uiState.hookLogs.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Terminal,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Text(
                text = stringResource(R.string.empty_logs_title),
                style = MaterialTheme.typography.titleMedium
              )
              Text(
                text = stringResource(R.string.empty_logs_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else {
        items(uiState.hookLogs, key = { it.id }) { log ->
          HookLogCard(log)
        }
      }
    }
  }
}

@Composable
private fun LanguagePackRow(
  pack: OfflineLanguagePack,
  isDownloading: Boolean,
  onDownload: () -> Unit,
  onDelete: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.size(44.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = pack.code.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(text = pack.displayName, style = MaterialTheme.typography.titleSmall)
        Text(
          text = pack.nativeSample,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      when {
        isDownloading -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("Downloading…", style = MaterialTheme.typography.labelMedium)
          }
        }

        pack.isDownloaded -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = "Downloaded",
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(20.dp)
            )
            Text(
              text = "Offline Ready",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary
            )
            IconButton(
              onClick = onDelete,
              modifier = Modifier.testTag("delete_pack_${pack.code}")
            ) {
              Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Delete ${pack.displayName} model",
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }

        else -> {
          FilledTonalButton(
            onClick = onDownload,
            modifier = Modifier.testTag("download_pack_${pack.code}")
          ) {
            Icon(
              imageVector = Icons.Default.CloudDownload,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Download")
          }
        }
      }
    }
  }
}

@Composable
private fun HookLogCard(log: HookDiagnosticLog) {
  val formattedTime = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestamp))
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "${log.packageName} • ${log.apiMode}",
          style = MonoCodeStyle,
          color = MaterialTheme.colorScheme.primary
        )
        Text(
          text = formattedTime,
          style = MonoCodeStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Text(
        text = log.message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}
