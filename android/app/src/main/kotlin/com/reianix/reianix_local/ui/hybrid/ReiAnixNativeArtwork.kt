package com.reianix.reianix_local.ui.hybrid

import android.content.Context
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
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
    contentScale: ContentScale, onSuccess: (SuccessResult) -> Unit, onError: (ErrorResult) -> Unit) {
    val success = rememberUpdatedState(onSuccess)
    val error = rememberUpdatedState(onError)
    AndroidView(
        factory = { ArtworkView(it) },
        modifier = modifier.then(if (contentDescription == null) Modifier else Modifier.semantics { this.contentDescription = contentDescription }),
        onReset = { it.clear() },
        onRelease = { it.clear() },
        update = { view -> view.bind(request, contentScale, { success.value(it) }, { error.value(it) }) },
    )
}
