package com.reianix.reianix_local.ui
import com.reianix.reianix_local.ui.theme.ReiAnixHybridPosterDetails
import com.reianix.reianix_local.ui.theme.ReiAnixHybridOriginalContent

import com.reianix.reianix_local.ui.diagnostics.AnimeCardRenderStyle
import com.reianix.reianix_local.ui.diagnostics.LocalAnimeCardRenderStyle

import androidx.compose.foundation.interaction.collectIsPressedAsState
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import com.reianix.reianix_local.ui.motion.posterMotion
import androidx.compose.foundation.combinedClickable
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.ui.theme.LocalReiAnixWallpaperVisible

import com.reianix.reianix_local.ui.theme.reiAnixContentTint

import com.reianix.reianix_local.ui.theme.reiAnixContentBackground

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.ui.artwork.ReiAnixEpisodeThumbnail
import com.reianix.reianix_local.ui.artwork.ReiAnixPoster
import com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixHomeAnimeUiModel
import com.reianix.reianix_local.ui.model.presentationStateLabelRes
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.reiAnixBaseColorScheme
import com.reianix.reianix_local.ui.theme.reiAnixPrimaryButtonColor
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import kotlin.math.roundToInt

@Composable
fun ReiAnixSurface(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = ReiAnixTokens.Shapes.card,
    color: androidx.compose.ui.graphics.Color = reiAnixContentBackground(MaterialTheme.colorScheme.surface),
    borderColor: androidx.compose.ui.graphics.Color? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = color,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = borderColor?.let {
            androidx.compose.foundation.BorderStroke(
                width = ReiAnixTokens.Dimensions.borderWidth,
                color = it,
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            content()
        }
    }
}

@Composable
fun ReiAnixDivider(
    modifier: Modifier = Modifier,
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = ReiAnixTokens.Dimensions.dividerHeight,
        color = MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = ReiAnixTokens.Colors.dividerAlpha,
        ),
    )
}

@Composable
fun ReiAnixBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: ReiAnixBadgeTone = ReiAnixBadgeTone.Neutral,
) {
    val container = when (tone) {
        ReiAnixBadgeTone.Primary -> MaterialTheme.colorScheme.primary
        ReiAnixBadgeTone.Success -> ReiAnixTokens.Colors.success.copy(alpha = ReiAnixTokens.Colors.statusContainerAlpha)
        ReiAnixBadgeTone.Warning -> ReiAnixTokens.Colors.warning.copy(alpha = ReiAnixTokens.Colors.statusContainerAlpha)
        ReiAnixBadgeTone.Error -> ReiAnixTokens.Colors.errorContainer
        ReiAnixBadgeTone.Info -> MaterialTheme.colorScheme.primary.copy(alpha = ReiAnixTokens.Colors.statusContainerAlpha)
        ReiAnixBadgeTone.Neutral -> MaterialTheme.colorScheme.surfaceContainer
    }
    val content = when (tone) {
        ReiAnixBadgeTone.Primary -> MaterialTheme.colorScheme.onPrimary
        ReiAnixBadgeTone.Success -> ReiAnixTokens.Colors.success
        ReiAnixBadgeTone.Warning -> ReiAnixTokens.Colors.warning
        ReiAnixBadgeTone.Error -> ReiAnixTokens.Colors.onErrorContainer
        ReiAnixBadgeTone.Info -> MaterialTheme.colorScheme.primary
        ReiAnixBadgeTone.Neutral -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = modifier,
        shape = ReiAnixTokens.Shapes.chip,
        color = container,
        contentColor = content,
    ) {
        Text(
            text = text,
            style = ReiAnixTokens.TypographyTokens.chip,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = ReiAnixTokens.Spacing.sm,
                vertical = ReiAnixTokens.Spacing.xs,
            ),
        )
    }
}

enum class ReiAnixBadgeTone {
    Neutral,
    Primary,
    Success,
    Warning,
    Error,
    Info,
}

@Composable
fun ReiAnixCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .heightIn(min = ReiAnixTokens.Dimensions.cardMinHeight),
        shape = ReiAnixTokens.Shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = ReiAnixTokens.Colors.disabledContainerAlpha),
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = ReiAnixTokens.Dimensions.borderWidth,
            color = MaterialTheme.colorScheme.outline.copy(alpha = ReiAnixTokens.Colors.subtleBorderAlpha),
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = ReiAnixTokens.Elevation.card,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ReiAnixTokens.Spacing.lg),
            content = content,
        )
    }
}

@Composable
fun ReiAnixPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = ReiAnixTokens.Dimensions.touchTarget)
            .semantics {
                role = Role.Button
                stateDescription = if (enabled) "Habilitado" else "Desabilitado"
            },
        shape = ReiAnixTokens.Shapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = reiAnixPrimaryButtonColor(),
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = reiAnixPrimaryButtonColor(enabled = false),
            disabledContentColor = reiAnixBaseColorScheme().onPrimary.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
        ),
    ) {
        leadingIcon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(ReiAnixTokens.Dimensions.iconSmall),
            )
            androidx.compose.foundation.layout.Spacer(
                modifier = Modifier.width(ReiAnixTokens.Spacing.sm),
            )
        }
        Text(
            text = text,
            style = ReiAnixTokens.TypographyTokens.button,
            maxLines = 2,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
fun ReiAnixSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    transparentOnWallpaper: Boolean = false,
) {
    val revealWallpaper = transparentOnWallpaper && LocalReiAnixWallpaperVisible.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = ReiAnixTokens.Dimensions.touchTarget)
            .semantics {
                role = Role.Button
                stateDescription = if (enabled) "Habilitado" else "Desabilitado"
            },
        shape = ReiAnixTokens.Shapes.button,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (revealWallpaper) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surface,
            contentColor = if (revealWallpaper) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = ReiAnixTokens.Dimensions.borderWidth,
            color = if (revealWallpaper && enabled) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.45f)
                else if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        leadingIcon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(ReiAnixTokens.Dimensions.iconSmall),
            )
            androidx.compose.foundation.layout.Spacer(
                modifier = Modifier.width(ReiAnixTokens.Spacing.sm),
            )
        }
        Text(
            text = text,
            style = ReiAnixTokens.TypographyTokens.button,
            maxLines = 2,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
fun ReiAnixCompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = ButtonDefaults.TextButtonContentPadding,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = ReiAnixTokens.Dimensions.touchTarget)
            .semantics {
                role = Role.Button
                stateDescription = if (enabled) "Habilitado" else "Desabilitado"
            },
        shape = ReiAnixTokens.Shapes.button,
        contentPadding = contentPadding,
    ) {
        Text(
            text = text,
            style = ReiAnixTokens.TypographyTokens.button,
            maxLines = 2,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun reiAnixOutlinedTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = ReiAnixTokens.Colors.disabledContainerAlpha),
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
)

@Composable
fun ReiAnixTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ReiAnixTokens.Dimensions.searchFieldHeight),
        label = label,
        placeholder = placeholder,
        singleLine = singleLine,
        enabled = enabled,
        shape = ReiAnixTokens.Shapes.textField,
        colors = reiAnixOutlinedTextFieldColors(),
    )
}

@Composable
fun ReiAnixSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    accessibilityLabel: String? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ReiAnixTokens.Dimensions.searchFieldHeight)
            .semantics {
                accessibilityLabel?.takeIf { it.isNotBlank() }?.let { label ->
                    contentDescription = label
                }
            },
        singleLine = singleLine,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = ReiAnixTokens.Shapes.textField,
        colors = reiAnixOutlinedTextFieldColors(),
    )
}

@Composable
fun ReiAnixChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    val selectedDescription = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = ReiAnixTokens.Dimensions.chipMinHeight)
            .semantics {
                stateDescription = selectedDescription
            },
        label = {
            Text(
                text = text,
                style = ReiAnixTokens.TypographyTokens.chip,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha)
                    selected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        shape = ReiAnixTokens.Shapes.chip,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = ReiAnixTokens.Colors.disabledContainerAlpha),
            disabledLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
fun ReiAnixSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() },
    ) {
        Text(
            text = title,
            style = ReiAnixTokens.TypographyTokens.sectionTitle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Clip,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = ReiAnixTokens.Spacing.xs),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ReiAnixScreenTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() },
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
            ReiAnixTokens.Dimensions.sectionTitleGap,
        ),
    ) {
        Text(
            text = title,
            style = ReiAnixTokens.TypographyTokens.screenTitle,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            ReiAnixSecondaryText(
                text = subtitle,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun ReiAnixMetadata(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        style = ReiAnixTokens.TypographyTokens.metadata,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun ReiAnixSecondaryText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    Text(
        text = text,
        style = ReiAnixTokens.TypographyTokens.secondary,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun ReiAnixIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(ReiAnixTokens.Dimensions.touchTarget)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
                stateDescription = if (enabled) "Habilitado" else "Desabilitado"
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha)
            },
            modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
        )
    }
}


/**
 * Canonical compact header for ReiAnix screens.
 * Screen-specific actions stay in the caller, while sizing, title hierarchy,
 * horizontal spacing, navigation affordance and accessibility remain shared.
 */
@Composable
fun ReiAnixTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: ImageVector? = null,
    navigationContentDescription: String = stringResource(R.string.ui_back),
    onNavigationClick: (() -> Unit)? = null,
    titleStyle: TextStyle = ReiAnixTokens.TypographyTokens.screenTitle,
    titleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onBackground,
    applyResponsiveHorizontalPadding: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Protect controls locally. A scrolling header releases this inset
            // with its own height instead of padding every destination.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = ReiAnixTokens.Dimensions.topBarMinHeight)
            .then(
                if (applyResponsiveHorizontalPadding) {
                    Modifier.padding(horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding)
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
            ReiAnixTokens.Spacing.xs,
        ),
    ) {
        if (navigationIcon != null && onNavigationClick != null) {
            ReiAnixIconActionButton(
                icon = navigationIcon,
                contentDescription = navigationContentDescription,
                onClick = onNavigationClick,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                if (subtitle.isNullOrBlank()) ReiAnixTokens.Spacing.none else ReiAnixTokens.Spacing.xs,
            ),
        ) {
            Text(
                text = title,
                style = titleStyle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            subtitle?.takeIf { it.isNotBlank() }?.let { detail ->
                Text(
                    text = detail,
                    style = ReiAnixTokens.TypographyTokens.secondary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
fun ReiAnixAnimeCard(
    anime: ReiAnixAnimeUiModel,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    maxDimensionPx: Int = 512,
    bottomBadgeText: String? = null,
    onFavoriteClick: (() -> Unit)? = null,
) {
    val countLabel = anime.availableContentCount.takeIf { it > 0 }?.let {
        if (anime.mediaKind == ReiAnixMediaKind.VIDEO) anime.localVideoDurationSeconds?.let(::formatDurationLabel)
            ?: androidx.compose.ui.res.pluralStringResource(R.plurals.local_video_count, it, it)
        else localizedEpisodeCount(it)
    }
    ReiAnixAnimeCard(
        title = anime.title,
        artworkPath = anime.artwork?.localPath,
        artworkExternalUrl = anime.artwork?.externalUrl,
        artworkSourceRevisions = anime.artwork?.sourceRevisions.orEmpty(),
        metadata = buildList {
            anime.year?.let { add(it.toString()) }
            countLabel?.let(::add)
        },
        // This summary is already cached per immutable anime. Rewalking every
        // episode while a lazy grid card enters composition adds work on the UI thread.
        progress = anime.resumeProgressFraction,
        favorite = anime.favorite,
        watched = anime.hasWatchedEpisode,
        watching = anime.isWatching,
        completed = anime.isCompleted,
        modifier = modifier,
        onClick = onClick,
        onFavoriteClick = onFavoriteClick,
        maxDimensionPx = maxDimensionPx,
        artworkIdentity = anime.stableKey,
        bottomBadgeText = bottomBadgeText ?: if (anime.mediaKind == ReiAnixMediaKind.VIDEO) stringResource(R.string.local_video_badge) else presentationStateLabelRes(anime.presentationState)?.let { stringResource(it) },
    )
}

@Composable
fun ReiAnixAnimeCard(
    anime: ReiAnixHomeAnimeUiModel,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    maxDimensionPx: Int = 512,
    bottomBadgeText: String? = null,
    onFavoriteClick: (() -> Unit)? = null,
    previewFavoriteAction: (() -> Unit)? = null,
) {
    val countLabel = anime.availableContentCount.takeIf { it > 0 }?.let {
        if (anime.mediaKind == ReiAnixMediaKind.VIDEO) anime.localVideoDurationSeconds?.let(::formatDurationLabel)
            ?: androidx.compose.ui.res.pluralStringResource(R.plurals.local_video_count, it, it)
        else localizedEpisodeCount(it)
    }
    ReiAnixAnimeCard(
        title = anime.title,
        artworkPath = anime.artwork?.localPath,
        artworkExternalUrl = anime.artwork?.externalUrl,
        artworkSourceRevisions = anime.artwork?.sourceRevisions.orEmpty(),
        metadata = buildList {
            anime.year?.let { add(it.toString()) }
            countLabel?.let(::add)
        },
        progress = null,
        favorite = anime.favorite,
        watched = false,
        watching = anime.isWatching,
        completed = false,
        modifier = modifier,
        onClick = onClick,
        onFavoriteClick = onFavoriteClick,
        maxDimensionPx = maxDimensionPx,
        artworkIdentity = anime.stableKey,
        previewAnimeId = anime.id.takeIf { previewFavoriteAction != null },
        previewFavoriteAction = previewFavoriteAction,
        bottomBadgeText = bottomBadgeText ?: if (anime.mediaKind == ReiAnixMediaKind.VIDEO) stringResource(R.string.local_video_badge) else presentationStateLabelRes(anime.presentationState)?.let { stringResource(it) },
    )
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun ReiAnixAnimeCard(
    title: String,
    artworkPath: String?,
    artworkExternalUrl: String? = null,
    metadata: List<String> = emptyList(),
    progress: Float? = null,
    favorite: Boolean = false,
    watching: Boolean = false,
    watched: Boolean = false,
    completed: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onFavoriteClick: (() -> Unit)? = null,
    maxDimensionPx: Int = 512,
    artworkIdentity: String? = null,
    artworkSourceRevisions: Map<String, String> = emptyMap(),
    bottomBadgeText: String? = null,
    previewAnimeId: Long? = null,
    previewFavoriteAction: (() -> Unit)? = null,
    exactPosterSlotPx: IntSize? = null,
) {
    val metadataText = remember(metadata) { metadata.joinToString(" • ") }
    val accessibilityMetadata = remember(metadata) {
        metadata.filter { it.isNotBlank() }.joinToString(" • ")
    }
    val statusLabel = when {
        completed -> localizedUiLabel("Concluído")
        watching -> localizedUiLabel("Assistindo")
        watched -> localizedUiLabel("Assistido")
        favorite -> localizedUiLabel("Na Minha Lista")
        else -> null
    }
    val progressLabel = progress?.takeIf { it.isFinite() && it > 0f }?.let {
        stringResource(R.string.common_watched_percent, (it.coerceIn(0f, 1f) * 100f).roundToInt())
    }
    val animeAccessibilityLabel = remember(title, accessibilityMetadata, statusLabel, progressLabel) {
        buildList {
            add(title)
            accessibilityMetadata.takeIf { it.isNotBlank() }?.let(::add)
            statusLabel?.let(::add)
            progressLabel?.let(::add)
        }.joinToString(", ")
    }

    val openLabel = stringResource(R.string.common_open, animeAccessibilityLabel)
    val favoriteActionLabel = stringResource(if (favorite) R.string.common_remove_mylist else R.string.common_add_mylist)
    var occurrence by androidx.compose.runtime.saveable.rememberSaveable(artworkIdentity) {
        mutableStateOf<String?>(null)
    }
    val selection = com.reianix.reianix_local.ui.motion.LocalPosterMotionSelection.current
    val cardStyle = LocalAnimeCardRenderStyle.current
    val lightweight = cardStyle != AnimeCardRenderStyle.ORIGINAL
    val motionEnabled = com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy.systemAnimationsEnabled()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // The verified low-cost path does not subscribe to presses to tilt every
    // poster. Ripple, long press, preview and shared transitions stay intact.
    val tilt = if (!lightweight) {
        val pressed = interaction.collectIsPressedAsState()
        androidx.compose.animation.core.animateFloatAsState(
            if (motionEnabled && pressed.value) 1f else 0f,
            animationSpec = if (motionEnabled) androidx.compose.animation.core.spring(stiffness = 600f, dampingRatio = .85f)
                else androidx.compose.animation.core.snap(),
            label = "poster depth",
        )
    } else null
    val preview = remember(artworkIdentity, title) { mutableStateOf(false) }
    val anchor = remember(artworkIdentity) { mutableStateOf<Rect?>(null) }
    val coordinates = remember(artworkIdentity) { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    var dismissRequest by remember { mutableStateOf(0) }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    fun openDetails() {
        selection?.let {
            val token = occurrence ?: java.util.UUID.randomUUID().toString().also { occurrence = it }
            it.choose(artworkIdentity, token)
        }
        onClick?.invoke()
    }
    if (previewAnimeId != null) {
        ReiAnixPosterPreviewHost(
            visible = preview.value,
            animeId = previewAnimeId,
            title = title,
            year = metadata.firstOrNull { it.toIntOrNull() != null },
            localPath = artworkPath,
            externalUrl = artworkExternalUrl,
            favorite = favorite,
            anchor = anchor.value,
            onDismiss = { preview.value = false },
            onToggleFavorite = previewFavoriteAction ?: onFavoriteClick,
        )
    }
    if (preview.value && previewAnimeId == null) {
        ReiAnixHybridOriginalContent {
        val source = remember { anchor.value }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { dismissRequest += 1 },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val entry = remember { androidx.compose.animation.core.Animatable(0f) }
            val actions = remember { androidx.compose.animation.core.Animatable(0f) }
            val scope = rememberCoroutineScope()
            var target by remember { mutableStateOf<Rect?>(null) }
            var closing by remember { mutableStateOf(false) }
            val dialogView = LocalView.current
            val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            androidx.compose.runtime.DisposableEffect(window) {
                if (android.os.Build.VERSION.SDK_INT >= 31 && window != null) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply { blurBehindRadius = 24 }
                }
                onDispose {}
            }
            androidx.compose.runtime.LaunchedEffect(target != null) {
                if (target == null) return@LaunchedEffect
                if (!motionEnabled) {
                    entry.snapTo(1f); actions.snapTo(1f)
                } else {
                    launch { entry.animateTo(1f, androidx.compose.animation.core.spring(stiffness = 480f, dampingRatio = .9f)) }
                    launch { kotlinx.coroutines.delay(55); actions.animateTo(1f, com.reianix.reianix_local.ui.motion.reiAnixPrimaryTabMotionSpec()) }
                }
            }
            fun close(action: (() -> Unit)? = null) {
                if (closing) return
                closing = true
                scope.launch {
                    if (motionEnabled) {
                        launch { actions.animateTo(0f, androidx.compose.animation.core.tween(100)) }
                        entry.animateTo(0f, androidx.compose.animation.core.spring(stiffness = 650f, dampingRatio = 1f))
                    }
                    preview.value = false
                    action?.invoke()
                }
            }
            val initialDismissRequest = remember { dismissRequest }
            androidx.compose.runtime.LaunchedEffect(dismissRequest) {
                if (dismissRequest != initialDismissRequest) close()
            }
            BoxWithConstraints(
                Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { close() },
                contentAlignment = Alignment.Center,
            ) {
                val posterWidth = minOf(maxWidth * .60f, maxHeight * .42f * ReiAnixTokens.Dimensions.posterAspectRatio, 280.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ReiAnixPoster(
                        localPath = artworkPath, externalUrl = artworkExternalUrl,
                        contentDescription = title, identity = artworkIdentity,
                        modifier = Modifier.width(posterWidth).aspectRatio(ReiAnixTokens.Dimensions.posterAspectRatio)
                            .onGloballyPositioned { target = posterScreenBounds(it, dialogView) }
                            .graphicsLayer {
                                val progress = entry.value
                                val finish = target
                                val begin = source
                                alpha = if (finish == null) 0f else 1f
                                transformOrigin = TransformOrigin(0f, 0f)
                                if (begin != null && finish != null && finish.width > 0 && finish.height > 0) {
                                    scaleX = begin.width / finish.width + (1f - begin.width / finish.width) * progress
                                    scaleY = begin.height / finish.height + (1f - begin.height / finish.height) * progress
                                    translationX = (begin.left - finish.left) * (1f - progress)
                                    translationY = (begin.top - finish.top) * (1f - progress)
                                } else {
                                    alpha = progress
                                    scaleX = .86f + .14f * progress; scaleY = scaleX
                                }
                            },
                        maxDimensionPx = maxDimensionPx,
                        sourceRevisions = artworkSourceRevisions,
                    )
                    Card(
                        modifier = Modifier.padding(top = 14.dp).widthIn(max = 280.dp).fillMaxWidth(.8f)
                            .graphicsLayer {
                                alpha = actions.value
                                translationY = (1f - actions.value) * 12.dp.toPx()
                                scaleX = .92f + .08f * actions.value; scaleY = scaleX
                            },
                        shape = ReiAnixTokens.Shapes.card,
                    ) {
                        TextButton(onClick = { close(::openDetails) }, enabled = !closing) { Text(title, maxLines = 2) }
                        onFavoriteClick?.let { action ->
                            TextButton(onClick = { close(action) }, enabled = !closing) { Text(favoriteActionLabel) }
                        }
                    }
                }
            }
        }
        }
    }
    Card(
        modifier = modifier.then(if (tilt != null) Modifier.graphicsLayer {
                rotationY = tilt.value * 3f
                rotationX = -tilt.value * 2f
            } else Modifier)
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onLongClick = {
                                anchor.value = coordinates[0]?.takeIf { it.isAttached }?.let { posterScreenBounds(it, view) }
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                preview.value = true
                            },
                            onClick = ::openDetails,
                        )
                        .semantics {
                            role = Role.Button
                            this.contentDescription = openLabel
                        }
                } else {
                    Modifier.semantics {
                        this.contentDescription = animeAccessibilityLabel
                    }
                },
            ),
        border = if (lightweight) null else androidx.compose.foundation.BorderStroke(0.7.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.Black.copy(alpha = .16f)))),
        // In the lightweight path only the poster owns the rounded outline.
        // Clipping the entire card would round the text container, not the bottom of the image.
        shape = if (lightweight) androidx.compose.ui.graphics.RectangleShape else ReiAnixTokens.Shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = reiAnixScreenBackground(),
            contentColor = if (LocalReiAnixWallpaperVisible.current) MaterialTheme.colorScheme.onSurface
                else androidx.compose.material3.contentColorFor(MaterialTheme.colorScheme.background),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (LocalReiAnixWallpaperVisible.current) 0.dp else ReiAnixTokens.Elevation.card),
    ) {
        Column {
            Box {
                val sharedPosterKey = artworkIdentity.takeIf {
                    occurrence != null && selection?.token?.value == occurrence && selection?.key?.value == artworkIdentity
                }
                ReiAnixPoster(
                    localPath = artworkPath,
                    contentDescription = title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ReiAnixTokens.Dimensions.posterAspectRatio)
                        .onGloballyPositioned { coordinates[0] = it }
                        .posterMotion(sharedPosterKey)
                        .then(if (!lightweight || preview.value) Modifier.graphicsLayer { alpha = if (preview.value) 0f else 1f } else Modifier)
                        .then(if (lightweight) Modifier else Modifier.drawWithCache {
                            val sheen = androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.White.copy(alpha = .10f),
                                .24f to Color.Transparent,
                                1f to Color.Transparent,
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(sheen)
                            }
                        }),
                    clipArtwork = cardStyle != AnimeCardRenderStyle.FLAT,
                    posterDecoration = cardStyle == AnimeCardRenderStyle.LIGHT,
                    identity = artworkIdentity,
                    maxDimensionPx = maxDimensionPx,
                    externalUrl = artworkExternalUrl,
                    sourceRevisions = artworkSourceRevisions,
                    exactPosterSlotPx = exactPosterSlotPx.takeIf { sharedPosterKey == null },
                )
                if (favorite || watching || watched || completed) {
                    Text(
                        text = when {
                            completed -> stringResource(R.string.flow_finished)
                            watching -> stringResource(R.string.ui_watching)
                            watched -> stringResource(R.string.common_watched)
                            else -> stringResource(R.string.ui_my_list)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(ReiAnixTokens.Spacing.sm)
                            .background(
                                color = ReiAnixTokens.Colors.overlay,
                                shape = ReiAnixTokens.Shapes.chip,
                            )
                            .padding(
                                horizontal = ReiAnixTokens.Spacing.sm,
                                vertical = ReiAnixTokens.Spacing.xs,
                            ),
                    )
                }
                ReiAnixHybridPosterDetails {
                onFavoriteClick?.let { favoriteAction ->
                    androidx.compose.material3.IconButton(
                        onClick = favoriteAction,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(ReiAnixTokens.Dimensions.touchTarget)
                            .semantics {
                                this.contentDescription = favoriteActionLabel
                            },
                    ) {
                        Icon(
                            imageVector = if (favorite) {
                                Icons.Filled.Favorite
                            } else {
                                Icons.Filled.FavoriteBorder
                            },
                            contentDescription = null,
                            tint = if (favorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
                }
                if (!bottomBadgeText.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = ReiAnixTokens.Spacing.md),
                        shape = ReiAnixTokens.Shapes.chip,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = ReiAnixTokens.Colors.surfaceOverlayAlpha),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            text = localizedUiLabel(bottomBadgeText),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(
                                horizontal = ReiAnixTokens.Spacing.md,
                                vertical = ReiAnixTokens.Spacing.xs,
                            ),
                        )
                    }
                }
                // Most library posters have no playback progress. Skip composing
                // Material's progress indicator entirely for those cards; in a dense
                // grid this removes one layout/draw/semantics node per visible poster.
                progress?.takeIf { it > 0f }?.let { posterProgress ->
                    ReiAnixProgressIndicator(
                        progress = posterProgress,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = ReiAnixTokens.Spacing.sm),
                    )
                }
            }
            ReiAnixHybridPosterDetails {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ReiAnixTokens.Spacing.sm,
                        vertical = ReiAnixTokens.Spacing.md,
                    )
                    .then(if (onClick != null) Modifier.clearAndSetSemantics {} else Modifier),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                    ReiAnixTokens.Spacing.xs,
                ),
            ) {
                Text(
                    text = title,
                    style = ReiAnixTokens.TypographyTokens.cardTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metadata.isNotEmpty()) {
                    ReiAnixMetadata(text = metadataText)
                }
            }
            }
        }
    }
}

@Composable
fun ReiAnixEpisodeCard(
    episode: ReiAnixEpisodeUiModel,
    modifier: Modifier = Modifier,
    onPlay: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    isCurrent: Boolean = false,
    isNext: Boolean = false,
    showThumbnail: Boolean = true,
) {
    val episodeColors = reiAnixBaseColorScheme()
    val playable = episode.isPlayable && onPlay != null
    val progressDescription = episode.progressPercent?.let { stringResource(R.string.common_watched_percent, it) }
    val currentDescription = if (isCurrent) stringResource(R.string.common_now) else if (isNext) stringResource(R.string.ui_next) else null
    val completionDescription = if (episode.isCompleted) stringResource(R.string.flow_finished) else if (episode.consumptionState == com.reianix.reianix_local.ui.model.ReiAnixConsumptionState.IN_PROGRESS) stringResource(R.string.common_in_progress) else null
    val unavailableDescription = if (!episode.isPlayable) stringResource(R.string.common_media_unavailable) else null
    val playbackDescription = localizedUiLabel(episode.playbackActionLabel)
    val episodeAccessibilityLabel = buildList {
        episode.number?.let { number ->
            add(
                if (number % 1.0 == 0.0) {
                    "E" + number.toInt().toString().padStart(2, '0')
                } else {
                    "E" + number.toString()
                },
            )
        }
        add(episode.displayTitle)
        add(
            episode.durationSeconds
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let(::formatDurationLabel)
                ?: "—",
        )
        progressDescription?.let(::add)
        currentDescription?.let(::add)
        completionDescription?.let(::add)
        unavailableDescription?.let(::add)
        add(playbackDescription)
    }.distinct().joinToString(", ")

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (playable) {
                    Modifier.clickable(
                        onClick = { onPlay?.invoke() },
                    )
                } else {
                    Modifier
                },
            )
            .semantics {
                this.contentDescription = episodeAccessibilityLabel
                if (playable) role = Role.Button
            },
        shape = ReiAnixTokens.Shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = when {
                isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                isNext -> reiAnixContentTint(MaterialTheme.colorScheme.surfaceContainer)
                else -> reiAnixScreenBackground()
            },
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (LocalReiAnixWallpaperVisible.current) 0.dp else ReiAnixTokens.Elevation.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ReiAnixTokens.Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(ReiAnixTokens.Dimensions.episodeThumbnailWidth)
                    .height(ReiAnixTokens.Dimensions.episodeThumbnailHeight)
                    .clip(ReiAnixTokens.Shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                if (showThumbnail) {
                    ReiAnixEpisodeThumbnail(
                        localPath = episode.artwork?.localPath,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        identity = episode.stableKey,
                        externalUrl = episode.artwork?.externalUrl,
                        sourceRevisions = episode.artwork?.sourceRevisions.orEmpty(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                episode.durationSeconds
                    ?.takeIf { it.isFinite() && it > 0.0 }
                    ?.let { duration ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(ReiAnixTokens.Spacing.xs),
                            shape = ReiAnixTokens.Shapes.chip,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Text(
                                text = formatDurationLabel(duration),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                modifier = Modifier.padding(
                                    horizontal = ReiAnixTokens.Spacing.xs,
                                    vertical = ReiAnixTokens.Spacing.xs / 2,
                                ),
                            )
                        }
                    }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = ReiAnixTokens.Spacing.md)
                    .clearAndSetSemantics {},
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                    ReiAnixTokens.Spacing.xs,
                ),
            ) {
                Row(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ReiAnixTokens.Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isCurrent || isNext) {
                        Surface(
                            shape = ReiAnixTokens.Shapes.chip,
                            color = if (isCurrent) episodeColors.primary else episodeColors.surfaceVariant,
                        ) {
                            Text(
                                text = stringResource(if (isCurrent) R.string.common_now else R.string.ui_next),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) episodeColors.onPrimary else episodeColors.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    horizontal = ReiAnixTokens.Spacing.xs,
                                    vertical = ReiAnixTokens.Spacing.xs / 2,
                                ),
                            )
                        }
                    }
                    if (episode.isCompleted) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.flow_finished),
                            tint = episodeColors.primary,
                            modifier = Modifier.size(ReiAnixTokens.Dimensions.iconSmall),
                        )
                    }
                }
                Text(
                    text = episode.displayTitle,
                    style = ReiAnixTokens.TypographyTokens.cardTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                ReiAnixMetadata(
                    text = buildString {
                        episode.number?.let {
                            append(
                                if (it % 1.0 == 0.0) {
                                    "E" + it.toInt().toString().padStart(2, '0')
                                } else {
                                    "E" + it.toString()
                                },
                            )
                        }
                        if (isNotEmpty()) append(" • ")
                        append(
                            episode.durationSeconds
                                ?.takeIf { it.isFinite() && it > 0.0 }
                                ?.let(::formatDurationLabel)
                                ?: "—",
                        )
                        episode.progressPercent?.let {
                            if (isNotEmpty()) append(" • ")
                            append("$it%")
                        }
                    }.ifBlank { stringResource(R.string.flow_episode) },
                )
                ReiAnixProgressIndicator(
                    progress = episode.progressFraction,
                    visible = episode.progressFraction > 0f,
                    announceProgress = false,
                    color = episodeColors.primary,
                )
                Text(
                    text = stringResource(when {
                        !episode.isPlayable -> R.string.tail_file_unavailable
                        episode.episodeType == "video" -> R.string.local_video_label
                        else -> R.string.common_local_episode
                    }),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (episode.isPlayable) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier.width(ReiAnixTokens.Dimensions.touchTarget),
                contentAlignment = Alignment.Center,
            ) {
                if (trailingContent != null) {
                    trailingContent()
                } else if (playable) {
                    Icon(
                        imageVector = Icons.Filled.ArrowForward,
                        contentDescription = null,
                        tint = episodeColors.primary,
                        modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
                    )
                }
            }
        }
    }
}

internal fun formatDurationLabel(seconds: Double): String {
    if (!seconds.isFinite() || seconds <= 0.0) return "—"
    val total = seconds.toLong().coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val rest = total % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(java.util.Locale.ROOT, hours, minutes, rest)
    } else {
        "%d:%02d".format(java.util.Locale.ROOT, minutes, rest)
    }
}

@Composable
fun ReiAnixSettingCard(
    title: String,
    description: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    continuous: Boolean = false,
) {
    Card(
        onClick = onClick ?: {},
        enabled = onClick != null && enabled,
        shape = if (continuous) androidx.compose.ui.graphics.RectangleShape else ReiAnixTokens.Shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = reiAnixContentBackground(if (continuous) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainer),
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = ReiAnixTokens.Colors.disabledContainerAlpha),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.semantics(mergeDescendants = true) {
                        this.contentDescription =
                            if (description.isNullOrBlank()) title else "$title. $description"
                        role = Role.Button
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = ReiAnixTokens.Spacing.lg,
                    vertical = ReiAnixTokens.Spacing.md,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                ReiAnixTokens.Spacing.md,
            ),
        ) {
            icon?.let {
                Box(
                    modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha)
                        },
                        modifier = Modifier.size(ReiAnixTokens.Dimensions.iconMedium),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = ReiAnixTokens.Colors.disabledTextAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                description?.takeIf { it.isNotBlank() }?.let {
                    ReiAnixSecondaryText(text = it, maxLines = 2)
                }
                value?.takeIf { it.isNotBlank() }?.let {
                    ReiAnixMetadata(text = it)
                }
            }
            trailingContent?.invoke()
        }
    }
}

@Composable
fun ReiAnixArtwork(
    painter: Painter?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    shape: androidx.compose.ui.graphics.Shape = ReiAnixTokens.Shapes.artwork,
) {
    Box(
        modifier = modifier
            .aspectRatio(ReiAnixTokens.Dimensions.posterAspectRatio)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (painter != null) {
            Image(
                painter = painter,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape),
                contentScale = contentScale,
            )
        } else {
            Text(
                text = stringResource(R.string.extra_art_missing),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ReiAnixProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    announceProgress: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val clampedProgress = if (progress.isFinite()) {
        progress.coerceIn(0f, 1f)
    } else {
        0f
    }
    val progressDescription = if (announceProgress && visible) stringResource(R.string.common_progress) else ""
    val watchedDescription = if (announceProgress && visible) stringResource(R.string.common_watched_percent, (clampedProgress * 100f).roundToInt()) else ""
    LinearProgressIndicator(
        progress = { clampedProgress },
        modifier = modifier
            .fillMaxWidth()
            .height(ReiAnixTokens.Dimensions.progressHeight)
            .then(
                if (announceProgress && visible) {
                    Modifier.semantics {
                        contentDescription = progressDescription
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = clampedProgress,
                            range = 0f..1f,
                            steps = 0,
                        )
                        stateDescription = watchedDescription
                    }
                } else {
                    Modifier
                },
            ),
        color = if (visible) color else Color.Transparent,
        trackColor = if (visible) MaterialTheme.colorScheme.outline else androidx.compose.ui.graphics.Color.Transparent,
    )
}

@Composable
fun ReiAnixScreen(
    modifier: Modifier = Modifier,
    applySafeDrawing: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applySafeDrawing) Modifier.safeDrawingPadding() else Modifier,
            )
            .padding(
                horizontal = ReiAnixTokens.Dimensions.screenHorizontalPadding,
                vertical = ReiAnixTokens.Dimensions.screenTopPadding,
            ),
        content = content,
    )
}

/** Translate window-local layout bounds to screen coordinates so the poster
 * travels from its real shelf position into the preview's separate window. */
private fun posterScreenBounds(
    coordinates: androidx.compose.ui.layout.LayoutCoordinates,
    view: android.view.View,
): Rect {
    val screen = IntArray(2)
    val window = IntArray(2)
    view.getLocationOnScreen(screen)
    view.getLocationInWindow(window)
    return coordinates.boundsInWindow().translate(
        Offset((screen[0] - window[0]).toFloat(), (screen[1] - window[1]).toFloat())
    )
}
