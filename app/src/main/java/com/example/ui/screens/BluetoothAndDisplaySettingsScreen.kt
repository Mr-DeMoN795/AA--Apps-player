package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.BluetoothRouteState
import com.example.data.DisplayPreset
import com.example.data.StagePreferences
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.CockpitElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalAmber

@Composable
fun BluetoothAndDisplaySettingsScreen(
  preferences: StagePreferences,
  bluetoothState: BluetoothRouteState,
  onSelectPreset: (DisplayPreset) -> Unit,
  onToggleAudioFocusLock: (Boolean) -> Unit,
  onToggleAutoMirror: (Boolean) -> Unit,
  onToggleForceLandscape: (Boolean) -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 700.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Column {
          Text(
            text = "Virtual Display & Bluetooth",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Tune resolution presets, Bluetooth audio focus, and car launcher behavior",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Virtual Display Resolution Presets
      item {
        Card(
          modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CockpitCard),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.DisplaySettings, contentDescription = null, tint = ElectricCyan)
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Virtual Display Resolution",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            DisplayPreset.entries.forEach { preset ->
              val selected = preset == preferences.displayPreset
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else CockpitElevated)
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("preset_${preset.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = selected,
                  onClick = { onSelectPreset(preset) },
                  colors = RadioButtonDefaults.colors(selectedColor = ElectricCyan),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "${preset.width} x ${preset.height} • ${preset.densityDpi} DPI",
                    style = MonoTelemetryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      // Streaming & Interaction Toggles
      item {
        Card(
          modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CockpitCard),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = "Audio & Stage Behavior",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            SettingSwitchRow(
              title = "Bluetooth Audio Focus Lock",
              subtitle = "Hold media audio focus so car Bluetooth streams smoothly without interruptions",
              checked = preferences.audioFocusLock,
              testTag = "switch_audio_focus_lock",
              onCheckedChange = onToggleAudioFocusLock,
            )

            SettingSwitchRow(
              title = "Auto-Mirror on App Launch",
              subtitle = "Automatically switch car stage to live mirror when launching a phone app",
              checked = preferences.autoMirrorOnAppLaunch,
              testTag = "switch_auto_mirror",
              onCheckedChange = onToggleAutoMirror,
            )

            SettingSwitchRow(
              title = "Auto Landscape on Virtual Stage",
              subtitle = "Switch apps sideways to fill the wide car screen clearly while mirroring (requires Virtual Touch)",
              checked = preferences.forceLandscapeWhileMirroring,
              testTag = "switch_force_landscape_mirror",
              onCheckedChange = onToggleForceLandscape,
            )
          }
        }
      }

      // Bluetooth & Android Auto Customize Launcher Guide
      item {
        Card(
          modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CockpitCard),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = SignalAmber)
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Android Auto Customize Launcher",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text =
                "AutoStage declares both CarAppService (template) and MediaLibraryService (media). On your phone, open Android Auto Settings -> Customize Launcher to pin AutoStage to your car home screen. For sideloaded debug builds, enable Unknown Sources inside Android Auto Developer Settings.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onOpenBluetoothSettings,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("open_bt_settings_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bluetooth (${if (bluetoothState.isBluetoothEnabled) "On" else "Off"})")
              }
              OutlinedButton(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("open_a11y_settings_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Text("Touch Service")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .background(CockpitElevated)
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = CockpitElevated,
          checkedTrackColor = EmeraldLive,
          uncheckedTrackColor = CockpitBorder,
        ),
    )
  }
}
