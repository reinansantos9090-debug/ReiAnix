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
        // A confirmed empty result is also a loaded window. Background
        // catalog updates must not replace it with a first-page loading state.
        val confirmedEmpty = previous.animes.isEmpty() && previous.totalCount == 0 &&
            (previous.status == ReiAnixLibraryLoadStatus.EMPTY ||
                previous.status == ReiAnixLibraryLoadStatus.READY)
        val readyWindow = previous.status == ReiAnixLibraryLoadStatus.READY &&
            previous.animes.isNotEmpty()
        if ((!readyWindow && !confirmedEmpty) ||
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
