package com.reianix.reianix_local.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import com.reianix.reianix_local.player.DeviceInteractionProfile
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.vectorResource
import com.reianix.reianix_local.R
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** CloudStream-style touch feedback: react immediately rather than leaving a
 * delayed opaque highlight visible while the next settings page is opening.
 */
fun Modifier.settingsClickable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier = composed {
    val interactions = remember { MutableInteractionSource() }
    val currentClick by rememberUpdatedState(onClick)
    val scope = rememberCoroutineScope()
    var blocked by remember { mutableStateOf(false) }
    val rippleColor = MaterialTheme.colorScheme.onSurface
    val context = LocalContext.current
    val television = remember(context) { DeviceInteractionProfile.detect(context).isTelevision }
    val focused by interactions.collectIsFocusedAsState()
    val focusModifier = if (television && focused && enabled) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier
    focusModifier.clickable(
        enabled = enabled,
        role = role,
        interactionSource = interactions,
        indication = androidx.compose.material3.ripple(color = rippleColor),
    ) {
        if (blocked) return@clickable
        blocked = true
        try {
            currentClick()
        } finally {
            // Only debounce repeated taps; never delay the actual navigation.
            scope.launch {
                delay(180)
                blocked = false
            }
        }
    }
}

/*
Lucide Scaling icon, adapted as a Compose ImageVector.
Source: https://github.com/lucide-icons/lucide/blob/0.456.0/icons/scaling.svg
ISC License

Copyright (c) for portions of Lucide are held by Cole Bemis 2013-2022 as part of Feather (MIT). All other copyright (c) for Lucide are held by Lucide Contributors 2022.

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN
ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF
OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
*/
private val interfaceScalingIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ReiAnixInterfaceScaling",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3f)
            lineTo(5f, 3f)
            curveTo(3.89543f, 3f, 3f, 3.89543f, 3f, 5f)
            lineTo(3f, 19f)
            curveTo(3f, 20.10457f, 3.89543f, 21f, 5f, 21f)
            lineTo(19f, 21f)
            curveTo(20.10457f, 21f, 21f, 20.10457f, 21f, 19f)
            lineTo(21f, 12f)
            moveTo(14f, 15f)
            lineTo(9f, 15f)
            lineTo(9f, 10f)
            moveTo(16f, 3f)
            lineTo(21f, 3f)
            lineTo(21f, 8f)
            moveTo(21f, 3f)
            lineTo(9f, 15f)
        }
    }.build()
}

/** Explicit icons avoid substring collisions (e.g., every backup or subtitle option).
 * Each action has its own symbol; unknown future keys use the safe Settings fallback.
 */
internal fun settingsIcon(key: String): ImageVector = when (key) {
    "app.immersive" -> Icons.Filled.FullscreenExit
    "app.confirm_destructive" -> Icons.Filled.Security
    "releases.notifications" -> Icons.Filled.NotificationsActive
    "player.reset" -> Icons.Filled.RestartAlt
    "metadata.anilist_enabled" -> Icons.Filled.Public
    "metadata.auto_match" -> Icons.Filled.AutoFixHigh
    "privacy:trace_moe" -> Icons.Filled.ImageSearch
    "privacy:rei_online" -> Icons.Filled.AutoAwesome
    "Backup protegido" -> Icons.Filled.EnhancedEncryption
    "artwork.enabled" -> Icons.Filled.CloudDownload
    "artwork.cache_limit_mb" -> Icons.Filled.DataUsage
    "data-cache:artwork-cache" -> Icons.Filled.DeleteSweep
    "about:app" -> Icons.Filled.Info
    "about:licenses" -> Icons.Filled.Gavel
    "about:privacy" -> Icons.Filled.PrivacyTip
    "about:terms" -> Icons.Filled.Description
    "legal:online" -> Icons.Filled.OpenInNew
    "library.sort_default" -> Icons.Filled.SortByAlpha
    "library.page_size" -> Icons.Filled.FormatListNumbered
    "folders" -> Icons.Filled.FolderOpen
    ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY -> Icons.Filled.Palette
    ReiAnixSettingsContract.INTERFACE_SCALE_KEY -> interfaceScalingIcon
    ReiAnixSettingsContract.NAVIGATION_STYLE_KEY -> Icons.Filled.Menu
    "appearance.theme" -> Icons.Filled.DarkMode
    "appearance.card_size" -> Icons.Filled.CropPortrait
    "appearance.poster_size" -> Icons.Filled.PhotoSizeSelectSmall
    "appearance.show_thumbnails" -> Icons.Filled.Collections
    "library.continue_watching" -> Icons.Filled.VideoLibrary
    "library.continue_watching_limit" -> Icons.Filled.PlaylistPlay
    "player.engine" -> Icons.Filled.Movie
    "player.default_player" -> Icons.Filled.PlayCircle
    "player.aniskip_enabled" -> Icons.Filled.MovieFilter
    "player.anime_preferences_enabled" -> Icons.Filled.FolderSpecial
    "player.autoplay_next" -> Icons.Filled.SkipNext
    "player.resume" -> Icons.Filled.PlayCircleOutline
    "player.smart_resume" -> Icons.Filled.History
    "player.default_speed" -> Icons.Filled.Speed
    "player.aspect_ratio" -> Icons.Filled.FitScreen
    "player.max_video_resolution" -> Icons.Filled.Hd
    "player.max_video_frame_rate" -> Icons.Filled.SlowMotionVideo
    "player.zoom_enabled" -> Icons.Filled.ZoomIn
    "player.lock_mode" -> Icons.Filled.Lock
    "player.double_tap_seek_seconds" -> Icons.Filled.Forward10
    "player.long_press_speed" -> Icons.Filled.FastForward
    "gestures.volume" -> Icons.Filled.VolumeUp
    "gestures.brightness" -> Icons.Filled.Brightness6
    "gestures.horizontal_seek" -> Icons.Filled.Swipe
    "gestures.double_tap" -> Icons.Filled.TouchApp
    "gestures.long_press" -> Icons.Filled.PanToolAlt
    "player.max_audio_channels" -> Icons.Filled.SurroundSound
    "audio.preferred_language" -> Icons.Filled.Translate
    "audio.preferred_subtitle_language" -> Icons.Filled.Language
    "audio.subtitle_scale" -> Icons.Filled.FormatSize
    "audio.subtitle_bottom_padding" -> Icons.Filled.VerticalAlignBottom
    "audio.subtitle_color" -> Icons.Filled.ColorLens
    "audio.subtitle_font" -> Icons.Filled.FontDownload
    "audio.subtitle_embedded_style" -> Icons.Filled.FormatColorText
    "audio.subtitles" -> Icons.Filled.Subtitles
    "player.immersive" -> Icons.Filled.Fullscreen
    "player.rotation" -> Icons.Filled.ScreenRotation
    "player.pip" -> Icons.Filled.PictureInPictureAlt
    "player.auto_hide_seconds" -> Icons.Filled.TimerOff
    "data-cache:actions" -> Icons.Filled.SettingsBackupRestore
    "backup:actions" -> Icons.Filled.Backup
    "data-cache:info" -> Icons.Filled.Storage
    "backup:info" -> Icons.Filled.CloudDone
    "Restaurar" -> Icons.Filled.Restore
    "Limpar cache de capas" -> Icons.Filled.CleaningServices
    "Exportar configurações" -> Icons.Filled.UploadFile
    "Importar configurações" -> Icons.Filled.Download
    "Restaurar configurações" -> Icons.Filled.RestorePage
    "Fazer backup" -> Icons.Filled.Save
    "Restaurar backup" -> Icons.Filled.RestoreFromTrash
    "Verificar integridade" -> Icons.Filled.Verified
    "Reconciliar arquivos" -> Icons.Filled.Sync
    "Trocar conta" -> Icons.Filled.SwitchAccount
    "Sair" -> Icons.Filled.Logout
    "Adicionar pasta" -> Icons.Filled.CreateNewFolder
    "Pasta da biblioteca" -> Icons.Filled.Folder
    else -> Icons.Filled.Settings
}

@Composable
internal fun SettingsLeadingIcon(key: String, modifier: Modifier = Modifier) {
    val icon = when (key) {
        "gestures.horizontal_seek" -> ImageVector.vectorResource(R.drawable.ic_gesture_horizontal_seek)
        "gestures.volume", "gestures.brightness" -> ImageVector.vectorResource(R.drawable.ic_gesture_vertical_adjust)
        "gestures.long_press" -> ImageVector.vectorResource(R.drawable.ic_gesture_long_press)
        "player.zoom_enabled" -> ImageVector.vectorResource(R.drawable.ic_gesture_adjust_fill)
        else -> settingsIcon(key)
    }
    Icon(icon, contentDescription = null,
        modifier = modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
}
