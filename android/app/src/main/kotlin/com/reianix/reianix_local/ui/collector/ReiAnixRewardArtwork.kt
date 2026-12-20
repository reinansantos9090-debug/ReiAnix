package com.reianix.reianix_local.ui.collector

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reianix.reianix_local.data.collector.CollectorRewardSelection
import com.reianix.reianix_local.data.collector.ReiAnixCollectorRewardStore

@Composable
internal fun rememberCollectorRewards(): CollectorRewardSelection {
    val context=LocalContext.current
    val store=remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    val selection by store.state.collectAsStateWithLifecycle()
    return selection
}

@Composable
internal fun rememberCollectorRewardLevel(refresh:Boolean=false):Int {
    val context=LocalContext.current
    val store=remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    val level by store.level.collectAsStateWithLifecycle()
    LaunchedEffect(store,refresh) {
        if(refresh) {
            try { com.reianix.reianix_local.ReiAnixAppDependencies.from(context).collectorJourneyService.loadJourney() }
            catch(cancelled:kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(failure:Exception) { android.util.Log.w("CollectorRewards","Could not refresh rewards",failure) }
        }
    }
    return level
}

