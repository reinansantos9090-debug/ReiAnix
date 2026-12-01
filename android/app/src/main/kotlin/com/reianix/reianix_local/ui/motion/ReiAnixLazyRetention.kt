package com.reianix.reianix_local.ui.motion

import android.app.ActivityManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Keep a small reversible-scroll window instead of recreating image painters,
 * text layouts and gesture nodes on every direction change. On Android low-RAM
 * devices retain the framework defaults. Never precompose the entire catalog. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberReiAnixRetentionWindow(): LazyLayoutCacheWindow? {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val manager = context.getSystemService(ActivityManager::class.java)
        if (manager == null || manager.isLowRamDevice) null
        else LazyLayoutCacheWindow(aheadFraction = 0.4f, behindFraction = 0.2f)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberReiAnixRetainedGridState(): LazyGridState {
    val window = rememberReiAnixRetentionWindow()
    return if (window == null) rememberLazyGridState() else rememberLazyGridState(cacheWindow = window)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberReiAnixRetainedListState(): LazyListState {
    val window = rememberReiAnixRetentionWindow()
    return if (window == null) rememberLazyListState() else rememberLazyListState(cacheWindow = window)
}
