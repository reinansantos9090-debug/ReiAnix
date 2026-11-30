package com.reianix.reianix_local.ui.model

/**
 * Keeps the current visible window during a background SQLite page refresh only
 * if the requested filters and sort are unchanged. A new search/filter still
 * clears the old results immediately rather than showing unrelated titles.
 *
 * Retain the whole loaded window, even when it exceeds a normal search batch.
 */
internal object ReiAnixLibraryRefreshWindow {
    fun retainedPageIndex(
        previous: ReiAnixLibraryPagedUiState,
        pageSize: Int,
        query: String,
        genreKey: String?,
        sort: String,
        favoritesOnly: Boolean,
        watchingOnly: Boolean,
        completedOnly: Boolean,
    ): Int? {
        if (previous.status != ReiAnixLibraryLoadStatus.READY ||
            previous.animes.isEmpty() ||
            previous.loadedPage < 0 ||
            previous.pageSize != pageSize ||
            previous.query != query.trim() ||
            previous.genreKey != genreKey ||
            previous.sort != sort.trim().ifEmpty { "Mais recentes" } ||
            previous.favoritesOnly != favoritesOnly ||
            previous.watchingOnly != watchingOnly ||
            previous.completedOnly != completedOnly
        ) return null

        return if (pageSize == 0) 0 else previous.loadedPage
    }
}
