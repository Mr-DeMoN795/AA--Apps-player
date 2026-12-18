package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.stageDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "autostage_prefs")

data class StagePreferences(
  val pinnedPackages: Set<String> = emptySet(),
  val displayPreset: DisplayPreset = DisplayPreset.AUTO_ADAPTIVE,
  val audioFocusLock: Boolean = false,
  val autoMirrorOnAppLaunch: Boolean = true,
  val forceLandscapeWhileMirroring: Boolean = true,
  val lastMediaUri: String? = null,
  val lastMediaTitle: String? = null,
  val lastMediaIsVideo: Boolean = false,
)

class StagePreferencesRepository(private val context: Context) {

  private object Keys {
    val PINNED_PACKAGES = stringSetPreferencesKey("pinned_packages")
    val DISPLAY_PRESET = stringPreferencesKey("display_preset")
    val AUDIO_FOCUS_LOCK = booleanPreferencesKey("audio_focus_lock")
    val AUTO_MIRROR_ON_LAUNCH = booleanPreferencesKey("auto_mirror_on_launch")
    val FORCE_LANDSCAPE_MIRROR = booleanPreferencesKey("force_landscape_mirror")
    val LAST_MEDIA_URI = stringPreferencesKey("last_media_uri")
    val LAST_MEDIA_TITLE = stringPreferencesKey("last_media_title")
    val LAST_MEDIA_IS_VIDEO = booleanPreferencesKey("last_media_is_video")
  }

  val preferencesFlow: Flow<StagePreferences> =
    context.stageDataStore.data.map { prefs ->
      val presetName = prefs[Keys.DISPLAY_PRESET]
      val preset =
        DisplayPreset.entries.firstOrNull { it.name == presetName } ?: DisplayPreset.AUTO_ADAPTIVE
      StagePreferences(
        pinnedPackages = prefs[Keys.PINNED_PACKAGES] ?: emptySet(),
        displayPreset = preset,
        audioFocusLock = prefs[Keys.AUDIO_FOCUS_LOCK] ?: false,
        autoMirrorOnAppLaunch = prefs[Keys.AUTO_MIRROR_ON_LAUNCH] ?: true,
        forceLandscapeWhileMirroring = prefs[Keys.FORCE_LANDSCAPE_MIRROR] ?: true,
        lastMediaUri = prefs[Keys.LAST_MEDIA_URI],
        lastMediaTitle = prefs[Keys.LAST_MEDIA_TITLE],
        lastMediaIsVideo = prefs[Keys.LAST_MEDIA_IS_VIDEO] ?: false,
      )
    }

  suspend fun togglePinnedPackage(packageName: String) {
    context.stageDataStore.edit { prefs ->
      val current = prefs[Keys.PINNED_PACKAGES]?.toMutableSet() ?: mutableSetOf()
      if (!current.add(packageName)) {
        current.remove(packageName)
      }
      prefs[Keys.PINNED_PACKAGES] = current
    }
  }

  suspend fun setDisplayPreset(preset: DisplayPreset) {
    context.stageDataStore.edit { prefs -> prefs[Keys.DISPLAY_PRESET] = preset.name }
  }

  suspend fun setAudioFocusLock(enabled: Boolean) {
    context.stageDataStore.edit { prefs -> prefs[Keys.AUDIO_FOCUS_LOCK] = enabled }
  }

  suspend fun setAutoMirrorOnLaunch(enabled: Boolean) {
    context.stageDataStore.edit { prefs -> prefs[Keys.AUTO_MIRROR_ON_LAUNCH] = enabled }
  }

  suspend fun setForceLandscapeWhileMirroring(enabled: Boolean) {
    context.stageDataStore.edit { prefs -> prefs[Keys.FORCE_LANDSCAPE_MIRROR] = enabled }
  }

  suspend fun saveLastMedia(uri: String, title: String, isVideo: Boolean) {
    context.stageDataStore.edit { prefs ->
      prefs[Keys.LAST_MEDIA_URI] = uri
      prefs[Keys.LAST_MEDIA_TITLE] = title
      prefs[Keys.LAST_MEDIA_IS_VIDEO] = isVideo
    }
  }
}
