package com.linguahook.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linguahook.app.R
import com.linguahook.app.data.local.TranslationEntry
import com.linguahook.app.data.model.SupportedLanguages
import com.linguahook.app.data.model.TranslationEngineSource
import com.linguahook.app.ui.DictionaryFilter
import com.linguahook.app.ui.LinguaHookUiState
import com.linguahook.app.ui.theme.MonoCodeStyle
import kotlinx.coroutines.launch

@Composable
fun DictionaryScreen(
  uiState: LinguaHookUiState,
  onSearchChange: (String) -> Unit,
  onFilterChange: (DictionaryFilter) -> Unit,
  onSaveOverride: (TranslationEntry, String) -> Unit,
  onTogglePin: (TranslationEntry) -> Unit,
  onDeleteEntry: (TranslationEntry) -> Unit,
  onClearUnpinned: () -> Unit,
  onExportJson: suspend () -> String,
  onImportJson: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var editingEntry by remember { mutableStateOf<TranslationEntry?>(null) }
  var editDraft by remember { mutableStateOf("") }
  var showImportDialog by remember { mutableStateOf(false) }
  var importDraft by remember { mutableStateOf("") }
  var statusNote by remember { mutableStateOf<String?>(null) }

  val filteredEntries = remember(
    uiState.translations,
    uiState.dictionarySearchQuery,
    uiState.dictionaryFilter
  ) {
    val q = uiState.dictionarySearchQuery.trim().lowercase()
    uiState.translations.filter { entry ->
      val matchesFilter = when (uiState.dictionaryFilter) {
        DictionaryFilter.ALL -> true
        DictionaryFilter.PINNED -> entry.isPinned
        DictionaryFilter.ML_KIT -> entry.engineSource == TranslationEngineSource.ML_KIT.name
        DictionaryFilter.GOOGLE_WEB -> entry.engineSource == TranslationEngineSource.GOOGLE_WEB.name
      }
      val matchesQuery = q.isEmpty() ||
        entry.sourceText.lowercase().contains(q) ||
        entry.translatedText.lowercase().contains(q) ||
        entry.packageName.lowercase().contains(q)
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
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          OutlinedTextField(
            value = uiState.dictionarySearchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(R.string.dictionary_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("dictionary_search_input")
          )
          IconButton(
            onClick = {
              scope.launch {
                val json = onExportJson()
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("LinguaHook Dictionary", json))
                statusNote = "Copied ${uiState.translations.size} entries as JSON"
              }
            },
            modifier = Modifier.testTag("export_dictionary_button")
          ) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy JSON backup")
          }
          IconButton(
            onClick = { showImportDialog = true },
            modifier = Modifier.testTag("import_dictionary_button")
          ) {
            Icon(Icons.Default.FileUpload, contentDescription = "Import JSON dictionary")
          }
          IconButton(
            onClick = onClearUnpinned,
            modifier = Modifier.testTag("clear_unpinned_button")
          ) {
            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear unpinned cache")
          }
        }

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          DictionaryFilter.entries.forEach { filter ->
            FilterChip(
              selected = uiState.dictionaryFilter == filter,
              onClick = { onFilterChange(filter) },
              label = { Text(filter.label) },
              modifier = Modifier.testTag("dict_filter_${filter.name}")
            )
          }
        }

        if (statusNote != null) {
          Text(
            text = statusNote.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
          )
        }
      }

      if (filteredEntries.isEmpty()) {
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
              imageVector = Icons.Default.Book,
              contentDescription = null,
              modifier = Modifier.size(48.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = stringResource(R.string.empty_dictionary_title),
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = stringResource(R.string.empty_dictionary_subtitle),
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
          items(filteredEntries, key = { it.cacheKey }) { entry ->
            DictionaryEntryCard(
              entry = entry,
              onEdit = {
                editingEntry = entry
                editDraft = entry.translatedText
              },
              onTogglePin = { onTogglePin(entry) },
              onDelete = { onDeleteEntry(entry) }
            )
          }
        }
      }
    }
  }

  val target = editingEntry
  if (target != null) {
    AlertDialog(
      onDismissRequest = { editingEntry = null },
      title = { Text("Override ${SupportedLanguages.displayNameFor(target.targetLang)} Translation") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = target.sourceText,
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedTextField(
            value = editDraft,
            onValueChange = { editDraft = it },
            label = { Text("Pinned translation") },
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSaveOverride(target, editDraft)
            editingEntry = null
          }
        ) {
          Text("Save & Pin")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingEntry = null }) {
          Text("Cancel")
        }
      }
    )
  }

  if (showImportDialog) {
    AlertDialog(
      onDismissRequest = { showImportDialog = false },
      title = { Text("Import Dictionary JSON") },
      text = {
        OutlinedTextField(
          value = importDraft,
          onValueChange = { importDraft = it },
          label = { Text("Paste exported JSON array") },
          minLines = 4,
          maxLines = 8,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onImportJson(importDraft)
            importDraft = ""
            showImportDialog = false
          },
          enabled = importDraft.isNotBlank()
        ) {
          Text("Import")
        }
      },
      dismissButton = {
        TextButton(onClick = { showImportDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun DictionaryEntryCard(
  entry: TranslationEntry,
  onEdit: () -> Unit,
  onTogglePin: () -> Unit,
  onDelete: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(6.dp)
        ) {
          Text(
            text = "${entry.sourceLang.uppercase()} → ${entry.targetLang.uppercase()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
          )
        }
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(6.dp)
        ) {
          Text(
            text = entry.engineSource,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
          )
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
          text = if (entry.packageName == "*") "Global" else entry.packageName,
          style = MonoCodeStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Text(
        text = entry.sourceText,
        style = MonoCodeStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Text(
        text = entry.translatedText,
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "Used ${entry.hitCount}×",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onTogglePin) {
            Icon(
              imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
              contentDescription = if (entry.isPinned) "Unpin entry" else "Pin entry",
              tint = if (entry.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp)
            )
          }
          IconButton(onClick = onEdit) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "Edit translation",
              modifier = Modifier.size(20.dp)
            )
          }
          IconButton(onClick = onDelete) {
            Icon(
              imageVector = Icons.Default.Delete,
              contentDescription = "Delete entry",
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }
    }
  }
}
