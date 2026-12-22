package com.reianix.reianix_local.ui

import android.os.Build
import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil3.Image
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.asPainter
import coil3.request.SuccessResult
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Size
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.personal.ReiAnixWatchStatus
import com.reianix.reianix_local.ui.artwork.LocalReiAnixRemoteArtworkAllowed
import com.reianix.reianix_local.ui.artwork.artworkCandidates
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val LocalPosterPreviewFavorite = staticCompositionLocalOf<((Long) -> Unit)?> { null }

internal fun posterPreviewScreenBounds(coordinates: LayoutCoordinates, view: android.view.View): Rect {
    val screen = IntArray(2)
    val window = IntArray(2)
    view.getLocationOnScreen(screen)
    view.getLocationInWindow(window)
    return coordinates.boundsInWindow().translate(
        Offset((screen[0] - window[0]).toFloat(), (screen[1] - window[1]).toFloat())
    )
}

/** Only an opened preview requests original pixels; normal cards retain their existing requests. */
@Composable
internal fun ReiAnixPosterPreviewHost(
    visible: Boolean,
    animeId: Long,
    title: String,
    year: String?,
    localPath: String?,
    externalUrl: String?,
    favorite: Boolean,
    anchor: Rect?,
    onDismiss: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    fallbackLocalPath: String? = null,
) {
    var showList by remember(animeId) { mutableStateOf(false) }
    if (visible) {
        PosterPreviewDialog(
            title = title, year = year, localPath = localPath, fallbackLocalPath = fallbackLocalPath,
            externalUrl = externalUrl, favorite = favorite, anchor = anchor,
            onDismiss = onDismiss, onList = { showList = true },
            onToggleFavorite = onToggleFavorite,
        )
    }
    if (showList) {
        PosterListPicker(animeId) { showList = false }
    }
}

/** Character preview shares poster animation, blur and dismissal. */
@Composable
internal fun ReiAnixCharacterPreview(
    title: String,
    imageUrl: String?,
    largeImageUrl: String?,
    initialImage: Image?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val allowRemote = LocalReiAnixRemoteArtworkAllowed.current
    // Keep the exact decoded portrait from the row, even if Coil evicts its cache entry.
    // The higher-resolution request never replaces this state with a loading or error value.
    var displayedImage by remember(title, imageUrl) { mutableStateOf(initialImage) }
    var displayedSource by remember(title, imageUrl) {
        mutableStateOf(imageUrl.takeIf { initialImage != null })
    }
    var loading by remember(title, imageUrl) { mutableStateOf(initialImage == null) }
    LaunchedEffect(context, title, imageUrl, largeImageUrl, allowRemote) {
        val urls = listOfNotNull(largeImageUrl, imageUrl).distinct()
        if (!allowRemote || urls.isEmpty()) {
            loading = false
            return@LaunchedEffect
        }
        // With a visible thumbnail, wait for the large URL rather than reloading the same thumbnail.
        if (displayedImage != null && (largeImageUrl == null || largeImageUrl == displayedSource)) {
            loading = false
            return@LaunchedEffect
        }
        loading = displayedImage == null
        try {
            for (url in urls) {
                if (displayedImage != null && url == displayedSource) break
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(Size.ORIGINAL)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                if (result is SuccessResult && result.image.width > 0 && result.image.height > 0) {
                    // Swap only after a complete successful decode; never clear the current portrait.
                    displayedImage = result.image
                    displayedSource = url
                    break
                }
            }
        } finally {
            loading = false
        }
    }
    PosterPreviewDialog(
        title = title, year = null, localPath = null, fallbackLocalPath = null,
        externalUrl = null, favorite = false, anchor = anchor,
        onDismiss = onDismiss, onList = {}, onToggleFavorite = null,
        characterContent = content, characterImage = displayedImage, characterLoading = loading,
    )
}

@Composable
private fun PosterPreviewDialog(
    title: String,
    year: String?,
    localPath: String?,
    fallbackLocalPath: String?,
    externalUrl: String?,
    favorite: Boolean,
    anchor: Rect?,
    onDismiss: () -> Unit,
    onList: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    characterContent: (@Composable () -> Unit)? = null,
    characterImage: Image? = null,
    characterLoading: Boolean = false,
) {
    val sourceView = LocalView.current
    val blurPx = with(LocalDensity.current) { 36.dp.toPx() }
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    // Blur only the underlying Compose view, never the sharp preview or its menu.
    // On older Android versions the dialog retains the dark scrim.
    DisposableEffect(sourceView, blurPx) {
        if (Build.VERSION.SDK_INT >= 31 && sourceView.isHardwareAccelerated) {
            sourceView.setRenderEffect(RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP))
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= 31 && sourceView.isHardwareAccelerated) sourceView.setRenderEffect(null)
        }
    }
    val zoom = remember { Animatable(if (animate) 0f else 1f) }
    val menu = remember { Animatable(if (animate) 0f else 1f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Rect?>(null) }
    val dismiss by rememberUpdatedState(onDismiss)
    fun close(action: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        scope.launch {
            if (animate) coroutineScope {
                launch { menu.animateTo(0f, tween(140)) }
                launch { zoom.animateTo(0f, spring(dampingRatio = 1f, stiffness = 460f)) }
            }
            dismiss()
            action?.invoke()
        }
    }
    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window?.setDimAmount(.45f)
            onDispose {}
        }
        LaunchedEffect(target != null) {
            if (target == null || !animate || closing) return@LaunchedEffect
            coroutineScope {
                launch { zoom.animateTo(1f, spring(dampingRatio = 1f, stiffness = 340f)) }
                launch { delay(60); menu.animateTo(1f, spring(dampingRatio = .8f, stiffness = 420f)) }
            }
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { close() },
            contentAlignment = Alignment.Center,
        ) {
            val aspect = if (characterContent != null) {
                characterImage?.let { image ->
                    if (image.width > 0 && image.height > 0) image.width.toFloat() / image.height else null
                } ?: ReiAnixTokens.Dimensions.posterAspectRatio
            } else ReiAnixTokens.Dimensions.posterAspectRatio
            val posterHeight = minOf(maxWidth * .60f / aspect, maxHeight * .44f)
            val posterWidth = posterHeight * aspect
            val menuWidth = minOf(
                if (characterContent != null) 380.dp else 280.dp,
                (maxWidth - 48.dp).coerceAtLeast(1.dp),
            )
            Column(
                modifier = Modifier.width(maxOf(posterWidth, menuWidth))
                    .then(if (characterContent != null) Modifier
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val portraitModifier = Modifier.size(posterWidth, posterHeight)
                        .onGloballyPositioned { target = posterPreviewScreenBounds(it, view) }
                        .graphicsLayer {
                            val fraction = zoom.value.coerceIn(0f, 1f)
                            val end = target
                            alpha = if (end == null) 0f else 1f
                            transformOrigin = TransformOrigin(0f, 0f)
                            if (anchor != null && end != null && end.width > 0f && end.height > 0f) {
                                scaleX = anchor.width / end.width + (1f - anchor.width / end.width) * fraction
                                scaleY = anchor.height / end.height + (1f - anchor.height / end.height) * fraction
                                translationX = (anchor.left - end.left) * (1f - fraction)
                                translationY = (anchor.top - end.top) * (1f - fraction)
                            } else {
                                alpha = fraction
                                scaleX = .86f + .14f * fraction
                                scaleY = scaleX
                            }
                        }
                if (characterContent != null) {
                    Box(portraitModifier.clip(RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                        if (characterImage != null) {
                            val context = LocalContext.current
                            val painter = remember(characterImage, context) { characterImage.asPainter(context) }
                            ComposeImage(
                                painter = painter,
                                contentDescription = title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                        } else if (characterLoading) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                        }
                    }
                } else {
                    OriginalPoster(title, localPath, fallbackLocalPath, externalUrl, portraitModifier)
                }
                Spacer(Modifier.height(18.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        alpha = menu.value.coerceIn(0f, 1f)
                        translationY = (1f - menu.value) * 10.dp.toPx()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp))
                    if (!year.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(year, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (characterContent != null) {
                    Column(
                        modifier = Modifier.width(menuWidth).graphicsLayer {
                            alpha = menu.value.coerceIn(0f, 1f)
                            translationY = (1f - menu.value) * 10.dp.toPx()
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) { characterContent() }
                } else Column(
                    modifier = Modifier.width(menuWidth).graphicsLayer {
                        val progress = menu.value.coerceIn(0f, 1f)
                        alpha = progress
                        scaleX = .62f + .38f * progress
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(.5f, 0f)
                    }.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    PreviewAction(stringResource(R.string.common_add_mylist), Icons.Filled.Add, !closing) { close(onList) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PreviewAction(
                        stringResource(if (favorite) R.string.poster_preview_remove_favorite else R.string.poster_preview_add_favorite),
                        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        !closing && onToggleFavorite != null,
                    ) { close(onToggleFavorite) }
                }
            }
        }
    }
}

@Composable
private fun PreviewAction(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun OriginalPoster(title: String, localPath: String?, fallback: String?, remote: String?, modifier: Modifier) {
    val context = LocalContext.current
    val allowRemote = LocalReiAnixRemoteArtworkAllowed.current
    val candidates = remember(localPath, fallback, remote, allowRemote) {
        artworkCandidates(localPath, fallback, remote.takeIf { allowRemote }, null)
    }
    var index by remember(candidates) { mutableIntStateOf(0) }
    val source = candidates.getOrNull(index)
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        if (source == null) {
            Text(title, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
        } else {
            val request = remember(context, source) {
                ImageRequest.Builder(context)
                    .data(if (source.startsWith("/") ) java.io.File(source) else android.net.Uri.parse(source))
                    .size(Size.ORIGINAL)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build()
            }
            AsyncImage(model = request, contentDescription = title, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { if (index < candidates.size) index++ })
        }
    }
}

/** Existing personal watch lists are distinct from the legacy favorite/My List flag. */
@Composable
private fun PosterListPicker(animeId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val service = remember(context) { ReiAnixAppDependencies.from(context).personalAnimeService }
    val scope = rememberCoroutineScope()
    var selected by remember(animeId) { mutableStateOf<ReiAnixWatchStatus?>(null) }
    var ready by remember(animeId) { mutableStateOf(false) }
    var saving by remember(animeId) { mutableStateOf(false) }
    var error by remember(animeId) { mutableStateOf(false) }
    LaunchedEffect(animeId) {
        try {
            selected = service.load(animeId).status
            ready = true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
    }
    fun save(status: ReiAnixWatchStatus?) {
        if (!ready || saving) return
        saving = true
        scope.launch {
            try {
                service.setStatus(animeId, status)
                onDismiss()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = true }
            finally { saving = false }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.common_add_mylist)) },
        text = {
            Column {
                if (error) Text(stringResource(R.string.profile_list_save_error), color = MaterialTheme.colorScheme.error)
                if (!ready && !error) CircularProgressIndicator()
                if (ready) {
                    ReiAnixWatchStatus.entries.forEach { status ->
                        TextButton(onClick = { save(status) }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                            Text((if (selected == status) "✓ " else "") + localizedUiLabel(status.label))
                        }
                    }
                    if (selected != null) TextButton(onClick = { save(null) }, enabled = !saving) {
                        Text(stringResource(R.string.more_remove_list))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.ui_close)) } },
    )
}
