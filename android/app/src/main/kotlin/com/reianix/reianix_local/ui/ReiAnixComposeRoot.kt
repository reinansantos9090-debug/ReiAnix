package com.reianix.reianix_local.ui

import androidx.annotation.Keep
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalContext
import com.reianix.reianix_local.data.profile.ReiAnixProfileStore
import com.reianix.reianix_local.data.settings.ReiAnixPalette
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.ui.theme.ReiAnixComposeTheme

@Keep
/**
 * Root Compose presentation boundary used by the native App Shell during the
 * incremental Flet -> Compose cutover. Domain state, navigation and Android
 * services remain outside this theme/background wrapper.
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun ReiAnixComposeRoot(
    themeMode: String? = null,
    palette: ReiAnixPalette = ReiAnixPalette.DEFAULT,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        ReiAnixProfileStore.from(context).removeLegacyBanner()
    }
    ReiAnixComposeTheme(themeMode = themeMode, palette = palette) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .then(if (BuildConfig.BUILD_TYPE == "benchmark") {
                    Modifier.semantics { testTagsAsResourceId = true }
                } else Modifier),
        ) {
            content()
        }
    }
}
