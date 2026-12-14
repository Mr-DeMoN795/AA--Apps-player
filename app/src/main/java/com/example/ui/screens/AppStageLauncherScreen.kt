package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PhoneAppInfo
import com.example.ui.AppFilter
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.CockpitElevated
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalAmber

@Composable
fun AppStageLauncherScreen(
  apps: List<PhoneAppInfo>,
  searchQuery: String,
  selectedFilter: AppFilter,
  activePackage: String?,
  onSearchQueryChange: (String) -> Unit,
  onSelectFilter: (AppFilter) -> Unit,
  onRefreshApps: () -> Unit,
  onTogglePin: (String) -> Unit,
  onLaunchApp: (PhoneAppInfo) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 700.dp).padding(horizontal = 16.dp)) {
      Spacer(modifier = Modifier.height(14.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Virtual App Stage",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Run any phone app inside Android Auto — even non-Auto apps",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onRefreshApps,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_apps_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh installed apps",
            tint = ElectricCyan,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        modifier = Modifier.fillMaxWidth().testTag("app_search_input"),
        placeholder = { Text("Search installed phone apps...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchQueryChange("") }) {
              Icon(Icons.Rounded.Close, contentDescription = "Clear search")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ElectricCyan,
            unfocusedBorderColor = CockpitBorder,
            focusedContainerColor = CockpitCard,
            unfocusedContainerColor = CockpitCard,
          ),
      )

      Spacer(modifier = Modifier.height(10.dp))

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AppFilter.entries) { filter ->
          FilterChip(
            selected = filter == selectedFilter,
            onClick = { onSelectFilter(filter) },
            label = { Text(filter.label) },
            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = ElectricCyan,
                containerColor = CockpitCard,
              ),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      if (apps.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.Apps,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "No matching apps found",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Try clearing your search or switching back to All Apps.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(bottom = 24.dp, top = 4.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(apps, key = { it.packageName }) { app ->
            PhoneAppRowCard(
              app = app,
              isActive = app.packageName == activePackage,
              onTogglePin = { onTogglePin(app.packageName) },
              onLaunch = { onLaunchApp(app) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PhoneAppRowCard(
  app: PhoneAppInfo,
  isActive: Boolean,
  onTogglePin: () -> Unit,
  onLaunch: () -> Unit,
) {
  val iconBitmap = remember(app.packageName) { app.icon?.let { drawableToBitmap(it, 96, 96) } }

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(CockpitCard)
        .border(
          width = 1.dp,
          color = if (isActive) ElectricCyan else CockpitBorder,
          shape = RoundedCornerShape(16.dp),
        )
        .clickable(onClick = onLaunch)
        .padding(12.dp)
        .testTag("app_card_${app.packageName}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (iconBitmap != null) {
      Image(
        bitmap = iconBitmap.asImageBitmap(),
        contentDescription = "${app.label} icon",
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
      )
    } else {
      Box(
        modifier =
          Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(CockpitElevated),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.Apps, contentDescription = null, tint = ElectricCyan)
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = app.label,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color =
            if (app.hasNativeCarSupport) EmeraldLive.copy(alpha = 0.16f)
            else SignalAmber.copy(alpha = 0.16f),
        ) {
          Text(
            text = if (app.hasNativeCarSupport) "AUTO NATIVE" else "VIRTUALIZED",
            style = MonoTelemetryStyle,
            color = if (app.hasNativeCarSupport) EmeraldLive else SignalAmber,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    IconButton(
      onClick = onTogglePin,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("pin_app_${app.packageName}"),
    ) {
      Icon(
        imageVector = if (app.isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
        contentDescription = if (app.isPinned) "Unpin app" else "Pin app",
        tint = if (app.isPinned) SignalAmber else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Button(
      onClick = onLaunch,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("stage_launch_${app.packageName}"),
      shape = RoundedCornerShape(12.dp),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = ElectricCyan,
          contentColor = CockpitVoid,
        ),
    ) {
      Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(4.dp))
      Text("Stage", style = MaterialTheme.typography.labelLarge)
    }
  }
}

private fun drawableToBitmap(drawable: Drawable, width: Int, height: Int): Bitmap {
  val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  drawable.setBounds(0, 0, canvas.width, canvas.height)
  drawable.draw(canvas)
  return bitmap
}
