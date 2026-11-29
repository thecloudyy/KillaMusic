package com.killa.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.killa.music.AppContainer
import com.killa.music.BuildConfig
import com.killa.music.model.AudioQuality
import com.killa.music.model.ThemeMode
import com.killa.music.ui.components.CaptionText
import com.killa.music.ui.components.Divider
import com.killa.music.ui.components.KText
import com.killa.music.ui.components.KTopBar
import com.killa.music.ui.components.MutedText
import com.killa.music.ui.components.SectionLabel
import com.killa.music.ui.components.card
import com.killa.music.ui.containerViewModel
import com.killa.music.ui.theme.LocalKillaColors
import com.killa.music.util.formatSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

private fun qualityLabel(quality: AudioQuality): String = when (quality) {
    AudioQuality.Low -> "Low (saves data)"
    AudioQuality.Medium -> "Medium"
    AudioQuality.High -> "High (best quality)"
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.Light -> "Light"
    ThemeMode.Dark -> "Dark"
    ThemeMode.System -> "Follow system"
}

class SettingsViewModel(container: AppContainer) : ViewModel() {
    private val settings = container.settings
    private val downloads = container.downloads
    private val imageCache = container.images
    private val dialogs = container.dialogs

    val downloadFolder: String = downloads.downloadDirectory

    private val _wifiOnly = MutableStateFlow(settings.downloadOverWifiOnly)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    private val _streamingQuality = MutableStateFlow(settings.streamingQuality)
    val streamingQuality: StateFlow<AudioQuality> = _streamingQuality.asStateFlow()

    private val _downloadQuality = MutableStateFlow(settings.downloadQuality)
    val downloadQuality: StateFlow<AudioQuality> = _downloadQuality.asStateFlow()

    val theme: StateFlow<ThemeMode> = settings.themeFlow

    private val _downloadsSize = MutableStateFlow("…")
    val downloadsSize: StateFlow<String> = _downloadsSize.asStateFlow()

    private val _imageCacheSize = MutableStateFlow("…")
    val imageCacheSize: StateFlow<String> = _imageCacheSize.asStateFlow()

    fun setWifiOnly(enabled: Boolean) {
        settings.downloadOverWifiOnly = enabled
        _wifiOnly.value = enabled
    }

    fun refreshSizes() {
        viewModelScope.launch {
            try {
                _downloadsSize.value = formatSize(downloads.getTotalSizeBytes())
                _imageCacheSize.value = formatSize(imageCache.getSizeBytes())
            } catch (e: IOException) {
                _downloadsSize.value = "Unknown"
                _imageCacheSize.value = "Unknown"
            } catch (e: SecurityException) {
                _downloadsSize.value = "Unknown"
                _imageCacheSize.value = "Unknown"
            }
        }
    }

    fun chooseStreamingQuality() {
        viewModelScope.launch {
            pickQuality("Streaming quality", settings.streamingQuality)?.let {
                settings.streamingQuality = it
                _streamingQuality.value = it
            }
        }
    }

    fun chooseDownloadQuality() {
        viewModelScope.launch {
            pickQuality("Download quality", settings.downloadQuality)?.let {
                settings.downloadQuality = it
                _downloadQuality.value = it
            }
        }
    }

    fun chooseTheme() {
        viewModelScope.launch {
            val modes = ThemeMode.entries
            val labels = modes.map { themeLabel(it) }
            val choice = dialogs.showActionSheet("Appearance", labels)
            val index = if (choice == null) -1 else labels.indexOf(choice)
            if (index >= 0) settings.theme = modes[index]
        }
    }

    fun clearDownloads() {
        viewModelScope.launch {
            val confirmed = dialogs.confirm(
                "Delete all downloads",
                "Downloaded tracks will no longer be available offline.",
                "Delete all",
            )
            if (!confirmed) return@launch
            try {
                downloads.clearAll()
                dialogs.showToast("Downloads deleted")
                refreshSizes()
            } catch (e: IOException) {
                dialogs.showToast("Couldn't delete some files.")
            } catch (e: SecurityException) {
                dialogs.showToast("Couldn't delete some files.")
            }
        }
    }

    fun clearImageCache() {
        viewModelScope.launch {
            try {
                imageCache.clear()
                dialogs.showToast("Image cache cleared")
                refreshSizes()
            } catch (e: IOException) {
                dialogs.showToast("Couldn't clear the cache.")
            } catch (e: SecurityException) {
                dialogs.showToast("Couldn't clear the cache.")
            }
        }
    }

    private suspend fun pickQuality(title: String, current: AudioQuality): AudioQuality? {
        val values = AudioQuality.entries
        val labels = values.map { qualityLabel(it) }
        val choice = dialogs.showActionSheet("$title (now: ${qualityLabel(current)})", labels)
        val index = if (choice == null) -1 else labels.indexOf(choice)
        return if (index < 0) null else values[index]
    }
}

@Composable
fun SettingsScreen() {
    val vm = containerViewModel { SettingsViewModel(it) }
    val colors = LocalKillaColors.current
    val wifiOnly by vm.wifiOnly.collectAsStateWithLifecycle()
    val streaming by vm.streamingQuality.collectAsStateWithLifecycle()
    val download by vm.downloadQuality.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val downloadsSize by vm.downloadsSize.collectAsStateWithLifecycle()
    val cacheSize by vm.imageCacheSize.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.refreshSizes() }

    Column(Modifier.fillMaxSize()) {
        KTopBar("Settings")
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            SectionLabel("Playback", top = 16.dp)
            SettingsCard {
                ChoiceRow(
                    title = "Streaming quality",
                    caption = "Audio bitrate used when streaming",
                    value = qualityLabel(streaming),
                    onClick = vm::chooseStreamingQuality,
                )
            }

            SectionLabel("Downloads")
            SettingsCard {
                ChoiceRow(title = "Download quality", value = qualityLabel(download), onClick = vm::chooseDownloadQuality)
                CardDivider()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        KText("Download over Wi-Fi only", semibold = true)
                        CaptionText("Never use mobile data for downloads")
                    }
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = vm::setWifiOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = if (colors.isDark) colors.text else colors.surface,
                            checkedTrackColor = colors.accent,
                            checkedBorderColor = colors.accent,
                            uncheckedThumbColor = colors.textMuted,
                            uncheckedTrackColor = colors.surfaceAlt,
                            uncheckedBorderColor = colors.outline,
                        ),
                    )
                }
                CardDivider()
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    KText("Download folder", semibold = true)
                    CaptionText(vm.downloadFolder)
                    CaptionText("Used: $downloadsSize")
                }
                CardDivider()
                DangerRow("Delete all downloads", vm::clearDownloads)
            }

            SectionLabel("Appearance")
            SettingsCard {
                ChoiceRow(title = "Theme", value = themeLabel(theme), onClick = vm::chooseTheme)
            }

            SectionLabel("Storage")
            SettingsCard {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        KText("Cover image cache", semibold = true)
                        CaptionText("Thumbnails are stored locally so they load once")
                    }
                    MutedText(cacheSize)
                }
                CardDivider()
                DangerRow("Clear image cache", vm::clearImageCache)
            }

            CaptionText(
                "Version ${BuildConfig.VERSION_NAME}",
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp),
                textAlign = TextAlign.Center,
            )
            CaptionText(
                "YouTube search, streaming and downloads use InnerTubeX and require internet. No API key is required. Private, paid, region-restricted or age-restricted content may be unavailable. Local audio works offline; import files in Library. Libraries stay on this device and do not sync with desktop.",
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            CaptionText(
                "GPL-3.0 · InnerTubeX / Metrolist contributors. Interface references: ArchiveTune (Rukamori), Vivi Music (vivizzz007), Metrolist (MetrolistGroup); all GPL-3.0. No reference code or branding copied. Open Sans: Apache-2.0. Full source and notices accompany this release.",
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().card()) {
        content()
    }
}

@Composable
private fun CardDivider() {
    Box(Modifier.padding(horizontal = 16.dp)) { Divider() }
}

@Composable
private fun ChoiceRow(title: String, value: String, onClick: () -> Unit, caption: String? = null) {
    val colors = LocalKillaColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            KText(title, semibold = true)
            if (caption != null) CaptionText(caption)
        }
        KText(value, semibold = true, color = colors.accent)
    }
}

@Composable
private fun DangerRow(text: String, onClick: () -> Unit) {
    val colors = LocalKillaColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        KText(text, semibold = true, color = colors.danger)
    }
}
