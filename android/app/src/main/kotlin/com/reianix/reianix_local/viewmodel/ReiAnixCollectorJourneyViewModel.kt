package com.reianix.reianix_local.viewmodel

import android.util.Log
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.collector.ReiAnixCollectorJourney
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReiAnixCollectorJourneyUiState(
    val journey: ReiAnixCollectorJourney? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val error: Int? = null,
)

@Keep
class ReiAnixCollectorJourneyViewModel(
    dependencies: ReiAnixAppDependencies,
) : ReiAnixViewModel<ReiAnixCollectorJourneyUiState>() {
    private val service = dependencies.collectorJourneyService
    private val mutableState = MutableStateFlow(ReiAnixCollectorJourneyUiState())
    override val uiState: StateFlow<ReiAnixCollectorJourneyUiState> = mutableState.asStateFlow()
    private var loadJob: Job? = null
    private var factsJob: Job? = null
    private var lastFactsAttempt = Long.MIN_VALUE

    fun refresh() {
        // Do not cancel and restart the same local query for every state emission.
        if (loadJob?.isActive == true || mutableState.value.isSaving) return
        loadJob = viewModelScope.launch {
            // Once data is visible, keep the screen stable while refreshing it.
            // The first load still exposes its loading state.
            val firstLoad = mutableState.value.journey == null
            if (firstLoad) {
                mutableState.value = mutableState.value.copy(isLoading = true, error = null)
            }
            try {
                val result = service.loadJourney()
                mutableState.value = mutableState.value.copy(
                    journey = result,
                    isLoading = false,
                    error = null,
                )
                refreshCatalogFacts()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Collector Journey refresh failed", error)
                mutableState.value = mutableState.value.copy(
                    isLoading = false,
                    error = R.string.more_journey_error,
                )
            }
        }
    }

    private fun refreshCatalogFacts() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (factsJob?.isActive == true || (lastFactsAttempt != Long.MIN_VALUE && now - lastFactsAttempt < 5 * 60 * 1000L)) return
        lastFactsAttempt = now
        factsJob = viewModelScope.launch {
            try {
                if (service.refreshMissingCatalogFacts() && !mutableState.value.isSaving) {
                    val result = service.loadJourney()
                    if (!mutableState.value.isSaving) mutableState.value = mutableState.value.copy(journey = result, error = null)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { Log.w(TAG, "Collector metadata refresh unavailable; keeping local progress", error) }
        }
    }

    fun selectActiveTitle(titleId: String) {
        if (mutableState.value.isSaving) return
        loadJob?.cancel()
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(isLoading = false, isSaving = true, error = null)
            try {
                val updated = service.setActiveTitle(titleId)
                mutableState.value = mutableState.value.copy(
                    journey = updated,
                    isSaving = false,
                    error = null,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Collector Journey title selection failed", error)
                mutableState.value = mutableState.value.copy(
                    isSaving = false,
                    error = R.string.collector_title_save_failed,
                )
            }
        }
    }

    companion object {
        private const val TAG = "ReiAnixCollectorJourney"
    }
}
