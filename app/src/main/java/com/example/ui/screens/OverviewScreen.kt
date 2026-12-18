package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EngineMode
import com.example.ui.LinguaHookUiState
import com.example.ui.theme.MonoCodeStyle

@Composable
fun OverviewScreen(
  uiState: LinguaHookUiState,
  onToggleGlobal: (Boolean) -> Unit,
  onSandboxInputChange: (String) -> Unit,
  onRunSandbox: () -> Unit,
  onSelectEngineMode: (EngineMode) -> Unit,
  onToggleSkipEnglish: (Boolean) -> Unit,
  onTogglePreservePlaceholders: (Boolean) -> Unit,
  onOpenAppsTab: () -> Unit
) {
  var showSetupGuide by remember { mutableStateOf(false) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      item {
        ModuleStatusHeroCard(
          uiState = uiState,
          onToggleGlobal = onToggleGlobal,
          onShowSetupGuide = { showSetupGuide = true }
        )
      }

      item {
        MetricsRow(
          enabledApps = uiState.enabledAppsCount,
          cachedStrings = uiState.totalCachedCount,
          cacheHits = uiState.totalCacheHits,
          onOpenApps = onOpenAppsTab
        )
      }

      item {
        LiveSandboxCard(
          uiState = uiState,
          onInputChange = onSandboxInputChange,
          onTranslateClick = onRunSandbox
        )
      }

      item {
        EngineStrategyCard(
          selectedMode = uiState.settings.engineMode,
          skipEnglish = uiState.settings.skipEnglishText,
          preservePlaceholders = uiState.settings.preservePlaceholders,
          onSelectMode = onSelectEngineMode,
          onToggleSkipEnglish = onToggleSkipEnglish,
          onTogglePreservePlaceholders = onTogglePreservePlaceholders
        )
      }
    }
  }

  if (showSetupGuide) {
    AlertDialog(
      onDismissRequest = { showSetupGuide = false },
      icon = {
        Icon(
          imageVector = Icons.Default.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary
        )
      },
      title = { Text("LSPosed Setup & Signature Safety") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "1. Open LSPosed Manager (supports both modern libxposed API 102 and classic API 82) and enable LinguaHook under Modules.",
            style = MaterialTheme.typography.bodyMedium
          )
          Text(
            "2. In LSPosed Scope for LinguaHook, check only the apps you want translated (leave System Framework unchecked).",
            style = MaterialTheme.typography.bodyMedium
          )
          Text(
            "3. Force-stop and reopen the target app, then toggle it on in LinguaHook's Apps tab.",
            style = MaterialTheme.typography.bodyMedium
          )
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text(
              "Zero APK Patching: Installed APKs are never modified or re-signed on disk, so developer signatures and app updates remain 100% valid.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(10.dp)
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSetupGuide = false }) {
          Text("Got it")
        }
      }
    )
  }
}

@Composable
private fun ModuleStatusHeroCard(
  uiState: LinguaHookUiState,
  onToggleGlobal: (Boolean) -> Unit,
  onShowSetupGuide: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_bridge_banner),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  Color(0xAA0F172A),
                  Color(0xEE0F172A)
                )
              )
            )
        )
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              color = if (uiState.isModuleActive) Color(0x3310B981) else Color(0x33F59E0B),
              shape = RoundedCornerShape(50),
              border = BorderStroke(
                1.dp,
                if (uiState.isModuleActive) Color(0xFF34D399) else Color(0xFFFBBF24)
              )
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = if (uiState.isModuleActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                  contentDescription = null,
                  tint = if (uiState.isModuleActive) Color(0xFF34D399) else Color(0xFFFBBF24),
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = if (uiState.isModuleActive) {
                    stringResource(R.string.status_active_title)
                  } else {
                    stringResource(R.string.status_inactive_title)
                  },
                  style = MaterialTheme.typography.labelLarge,
                  color = Color.White
                )
              }
            }

            Surface(
              color = Color(0x336366F1),
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(
                text = if (uiState.isModuleActive) uiState.activeApiMode.label else "API 102 + 82 Ready",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE0E7FF),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }

          Column {
            Text(
              text = "Runtime App Translation",
              style = MaterialTheme.typography.headlineSmall,
              color = Color.White
            )
            Text(
              text = "In-memory LSPosed hooks • Original APK signatures untouched",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFFCBD5E1)
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (!uiState.isModuleActive) {
          Text(
            text = stringResource(R.string.status_inactive_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Master Translation Switch",
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = if (uiState.settings.globalEnabled) {
                "Scoped apps translate automatically into English"
              } else {
                "All live translation hooks paused globally"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Switch(
            checked = uiState.settings.globalEnabled,
            onCheckedChange = onToggleGlobal,
            modifier = Modifier.testTag("global_translation_switch")
          )
        }

        OutlinedButton(
          onClick = onShowSetupGuide,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("setup_guide_button")
        ) {
          Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("LSPosed Activation & Signature Guide")
        }
      }
    }
  }
}

@Composable
private fun MetricsRow(
  enabledApps: Int,
  cachedStrings: Int,
  cacheHits: Int,
  onOpenApps: () -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    MetricChipCard(
      label = "Scoped Apps",
      value = enabledApps.toString(),
      accent = MaterialTheme.colorScheme.primary,
      modifier = Modifier
        .weight(1f)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onOpenApps)
        .testTag("metric_scoped_apps")
    )
    MetricChipCard(
      label = "Cached Strings",
      value = cachedStrings.toString(),
      accent = MaterialTheme.colorScheme.secondary,
      modifier = Modifier.weight(1f)
    )
    MetricChipCard(
      label = "Cache Hits",
      value = cacheHits.toString(),
      accent = MaterialTheme.colorScheme.tertiary,
      modifier = Modifier.weight(1f)
    )
  }
}

@Composable
private fun MetricChipCard(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Box(
        modifier = Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(accent)
      )
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun LiveSandboxCard(
  uiState: LinguaHookUiState,
  onInputChange: (String) -> Unit,
  onTranslateClick: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = Icons.Default.Translate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary
        )
        Column {
          Text(
            text = stringResource(R.string.tester_title),
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = "Verify auto-detect + hybrid ML Kit / Google Translate before hooking apps",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      OutlinedTextField(
        value = uiState.sandboxInput,
        onValueChange = onInputChange,
        label = { Text(stringResource(R.string.tester_hint)) },
        maxLines = 4,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sandbox_input")
      )

      Button(
        onClick = onTranslateClick,
        enabled = !uiState.isTranslatingSandbox && uiState.sandboxInput.isNotBlank(),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sandbox_translate_button")
      ) {
        if (uiState.isTranslatingSandbox) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Translating…")
        } else {
          Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.tester_action))
        }
      }

      AnimatedVisibility(visible = uiState.sandboxOutcome != null) {
        val outcome = uiState.sandboxOutcome
        if (outcome != null) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.primary,
                  shape = RoundedCornerShape(6.dp)
                ) {
                  Text(
                    text = outcome.detectedLang.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp)
                )
                Surface(
                  color = MaterialTheme.colorScheme.secondary,
                  shape = RoundedCornerShape(6.dp)
                ) {
                  Text(
                    text = "EN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                  text = if (outcome.fromCache) "${outcome.engineSource} (Cached)" else outcome.engineSource,
                  style = MonoCodeStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }

              Text(
                text = outcome.translatedText,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EngineStrategyCard(
  selectedMode: EngineMode,
  skipEnglish: Boolean,
  preservePlaceholders: Boolean,
  onSelectMode: (EngineMode) -> Unit,
  onToggleSkipEnglish: (Boolean) -> Unit,
  onTogglePreservePlaceholders: (Boolean) -> Unit
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = "Hybrid Translation Strategy",
        style = MaterialTheme.typography.titleMedium
      )

      EngineMode.entries.forEach { mode ->
        val selected = mode == selectedMode
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
          } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
          },
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelectMode(mode) }
            .testTag("engine_mode_${mode.name}")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            RadioButton(
              selected = selected,
              onClick = { onSelectMode(mode) }
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = mode.label, style = MaterialTheme.typography.titleSmall)
              Text(
                text = mode.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Skip Already-English Text", style = MaterialTheme.typography.titleSmall)
          Text(
            "Avoids touching ASCII/English labels or technical IDs",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Switch(
          checked = skipEnglish,
          onCheckedChange = onToggleSkipEnglish,
          modifier = Modifier.testTag("skip_english_switch")
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Protect Format Placeholders", style = MaterialTheme.typography.titleSmall)
          Text(
            "Preserves %s, %1\$d, and {0} tokens so layouts never crash",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Switch(
          checked = preservePlaceholders,
          onCheckedChange = onTogglePreservePlaceholders,
          modifier = Modifier.testTag("preserve_placeholders_switch")
        )
      }
    }
  }
}
