package io.github.kry4onok.mediahub.client.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kry4onok.mediahub.client.core.network.LibraryEntryDto
import io.github.kry4onok.mediahub.client.core.network.MediaDto
import io.github.kry4onok.mediahub.client.core.session.safeMessage
import io.github.kry4onok.mediahub.client.feature.catalog.CatalogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryRow(
    val entry: LibraryEntryDto,
    val media: MediaDto? = null,
    val error: String? = null,
)

data class FavoriteRow(
    val mediaId: String,
    val media: MediaDto? = null,
    val error: String? = null,
)

data class LibraryState(
    val favoritesOnly: Boolean = false,
    val favorites: List<FavoriteRow> = emptyList(),
    val type: String? = null,
    val status: String? = null,
    val minimumRating: Int? = null,
    val rows: List<LibraryRow> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
)

class LibraryViewModel(
    private val library: LibraryRepository,
    private val catalog: CatalogRepository,
    scope: CoroutineScope? = null,
) : ViewModel() {
    private val work = scope ?: viewModelScope
    private val mutable = MutableStateFlow(LibraryState())
    val state = mutable.asStateFlow()
    private var request: Job? = null
    private var generation = 0L
    private var offset = 0

    fun favoritesOnly(value: Boolean) {
        mutable.update { it.copy(favoritesOnly = value, status = null, minimumRating = null) }
        reload()
    }

    fun type(value: String?) {
        if (value != null && value !in setOf("ANIME", "MOVIE", "SERIES")) return
        mutable.update { it.copy(type = value) }
        reload()
    }

    fun planned() {
        mutable.update { it.copy(favoritesOnly = false, status = "PLANNED", type = null, minimumRating = null) }
        reload()
    }

    fun reset() {
        mutable.update { it.copy(status = null, minimumRating = null, type = null, favoritesOnly = false) }
        reload()
    }

    fun filter(status: String?) {
        mutable.update { it.copy(status = status) }
        reload()
    }

    fun minimumRating(value: Int?) {
        if (value != null && value !in 1..10) return
        mutable.update { it.copy(minimumRating = value) }
        reload()
    }

    fun reload() = load(false)

    fun loadMore() {
        if (!state.value.loading && !state.value.loadingMore && state.value.hasMore) load(true)
    }

    private fun load(more: Boolean) {
        request?.cancel()
        val current = ++generation
        val status = state.value.status
        val minimumRating = state.value.minimumRating
        val favoritesOnly = state.value.favoritesOnly
        val type = state.value.type
        if (!more) {
            offset = 0
            catalog.clearCache()
        }
        mutable.update {
            it.copy(
                loading = !more,
                loadingMore = more,
                error = null,
                rows = if (more) it.rows else emptyList(),
                favorites = if (more) it.favorites else emptyList(),
                hasMore = more && it.hasMore,
            )
        }
        request =
            work.launch {
                try {
                    var hasNext: Boolean
                    var found: Boolean
                    do {
                        if (favoritesOnly) {
                            val page = library.favorites(offset)
                            val resolved =
                                coroutineScope {
                                    page
                                        .map { favorite ->
                                            async {
                                                try {
                                                    FavoriteRow(favorite.mediaId, catalog.media(favorite.mediaId))
                                                } catch (cancelled: CancellationException) {
                                                    throw cancelled
                                                } catch (failure: Exception) {
                                                    FavoriteRow(favorite.mediaId, error = failure.safeMessage())
                                                }
                                            }
                                        }.awaitAll()
                                }
                            if (current != generation) return@launch
                            offset += page.size
                            hasNext = page.size == 20
                            found = resolved.any { type == null || it.media?.type == type }
                            val matching = resolved.filter { type == null || it.media == null || it.media.type == type }
                            mutable.update {
                                it.copy(favorites = (it.favorites + matching).distinctBy { row -> row.mediaId }, hasMore = hasNext)
                            }
                        } else {
                            val page = library.list(status, offset, minimumRating)
                            val resolved =
                                coroutineScope {
                                    page
                                        .map { entry ->
                                            async {
                                                try {
                                                    LibraryRow(entry, catalog.media(entry.mediaId))
                                                } catch (cancelled: CancellationException) {
                                                    throw cancelled
                                                } catch (failure: Exception) {
                                                    LibraryRow(entry, error = failure.safeMessage())
                                                }
                                            }
                                        }.awaitAll()
                                }
                            if (current != generation) return@launch
                            offset += page.size
                            hasNext = page.size == 20
                            found = resolved.any { type == null || it.media?.type == type }
                            val matching = resolved.filter { type == null || it.media == null || it.media.type == type }
                            mutable.update {
                                it.copy(rows = (it.rows + matching).distinctBy { row -> row.entry.id }, hasMore = hasNext)
                            }
                        }
                    } while (type != null && hasNext && !found)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (current == generation) mutable.update { it.copy(error = failure.safeMessage()) }
                } finally {
                    if (current == generation) mutable.update { it.copy(loading = false, loadingMore = false) }
                }
            }
    }
}
