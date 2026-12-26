package io.github.kry4onok.mediahub.client.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kry4onok.mediahub.client.core.network.ExternalMediaDto
import io.github.kry4onok.mediahub.client.core.session.safeMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ExternalCatalogState(
    val query: String = "",
    val provider: String = "ANILIST",
    val type: String = "ANIME",
    val pending: Boolean = false,
    val searched: Boolean = false,
    val items: List<ExternalMediaDto> = emptyList(),
    val error: String? = null,
    val queryError: String? = null,
    val importedId: String? = null,
)

class ExternalCatalogViewModel(
    private val catalog: CatalogRepository,
    scope: CoroutineScope? = null,
) : ViewModel() {
    private val work = scope ?: viewModelScope
    private val mutable = MutableStateFlow(ExternalCatalogState())
    val state = mutable.asStateFlow()

    fun query(value: String) {
        if (!state.value.pending) {
            mutable.value =
                state.value.copy(query = value, importedId = null, items = emptyList(), searched = false, error = null, queryError = null)
        }
    }

    fun type(value: String?) {
        if (state.value.pending || value !in listOf("ANIME", "MOVIE", "SERIES")) return
        mutable.value =
            ExternalCatalogState(
                query = state.value.query,
                type = value!!,
                provider = if (value == "ANIME") "ANILIST" else "TMDB",
            )
    }

    fun search() {
        if (state.value.pending) return
        val before = state.value
        if (before.query.trim().length !in 2..100) {
            mutable.value =
                before.copy(
                    error = null,
                    queryError = "Введите от 2 до 100 символов",
                    items = emptyList(),
                    searched = false,
                    importedId = null,
                )
            return
        }
        mutable.value = before.copy(pending = true, items = emptyList(), error = null, queryError = null, importedId = null)
        work.launch {
            try {
                val items = catalog.externalSearch(before.provider, before.query.trim(), before.type)
                mutable.value = state.value.copy(items = items, searched = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutable.value = state.value.copy(error = failure.safeMessage())
            } finally {
                mutable.value = state.value.copy(pending = false)
            }
        }
    }

    fun importMedia(item: ExternalMediaDto) {
        if (state.value.pending || state.value.importedId != null || item !in state.value.items) return
        mutable.value = state.value.copy(pending = true, error = null)
        work.launch {
            try {
                val media = catalog.importMedia(item)
                catalog.clearCache()
                mutable.value = state.value.copy(importedId = media.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutable.value = state.value.copy(error = failure.safeMessage())
            } finally {
                mutable.value = state.value.copy(pending = false)
            }
        }
    }
}
