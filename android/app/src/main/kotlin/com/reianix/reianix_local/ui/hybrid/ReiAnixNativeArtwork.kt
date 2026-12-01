package com.reianix.reianix_local.ui.hybrid

import android.content.Context
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline as ComposeOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import coil3.SingletonImageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.target
import coil3.request.ErrorResult
import coil3.request.SuccessResult

private class ArtworkView(context: Context) : ImageView(context) {
    private var request: ImageRequest? = null
    private var disposable: Disposable? = null
    private var outlineSpec: Triple<Shape, Density, LayoutDirection>? = null
    private val artworkOutline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val (shape, density, direction) = outlineSpec ?: return
            if (view.width <= 0 || view.height <= 0) return
            when (val geometry = shape.createOutline(Size(view.width.toFloat(), view.height.toFloat()), direction, density)) {
                is ComposeOutline.Rounded -> outline.setRoundRect(0, 0, view.width, view.height, geometry.roundRect.topLeftCornerRadius.x)
                is ComposeOutline.Rectangle -> outline.setRect(0, 0, view.width, view.height)
                is ComposeOutline.Generic -> outline.setRect(0, 0, view.width, view.height)
            }
        }
    }
    fun bindOutline(shape: Shape?, density: Density, direction: LayoutDirection) {
        val spec = shape?.let { Triple(it, density, direction) }
        if (outlineSpec == spec) return
        outlineSpec = spec
        outlineProvider = if (spec == null) ViewOutlineProvider.BACKGROUND else artworkOutline
        clipToOutline = spec != null
        invalidateOutline()
    }
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        isFocusable = false
    }
    fun bind(model: ImageRequest, contentScale: ContentScale, success: (SuccessResult) -> Unit, error: (ErrorResult) -> Unit) {
        scaleType = when (contentScale) {
            ContentScale.Fit -> ScaleType.FIT_CENTER
            ContentScale.Inside -> ScaleType.CENTER_INSIDE
            ContentScale.FillBounds -> ScaleType.FIT_XY
            else -> ScaleType.CENTER_CROP
        }
        if (request === model) return
        clear()
        request = model
        val targetRequest = model.newBuilder(context)
            .target(this)
            .listener(
                onSuccess = { _, result -> if (request === model) success(result) },
                onError = { _, result -> if (request === model) error(result) },
            )
            .build()
        disposable = SingletonImageLoader.get(context.applicationContext).enqueue(targetRequest)
    }
    fun clear() {
        request = null
        disposable?.dispose()
        disposable = null
        setImageDrawable(null)
    }
}
@Composable
internal fun NativeArtworkImage(request: ImageRequest, contentDescription: String?, modifier: Modifier,
    contentScale: ContentScale, shape: Shape?, onSuccess: (SuccessResult) -> Unit, onError: (ErrorResult) -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val success = rememberUpdatedState(onSuccess)
    val error = rememberUpdatedState(onError)
    AndroidView(
        factory = { ArtworkView(it) },
        modifier = modifier.then(if (contentDescription == null) Modifier else Modifier.semantics { this.contentDescription = contentDescription }),
        onReset = { it.clear() },
        onRelease = { it.clear() },
        update = { view ->
            view.bindOutline(shape, density, direction)
            view.bind(request, contentScale, { success.value(it) }, { error.value(it) })
        },
    )
}
