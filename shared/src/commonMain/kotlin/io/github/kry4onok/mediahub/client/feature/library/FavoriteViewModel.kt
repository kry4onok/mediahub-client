package io.github.kry4onok.mediahub.client.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kry4onok.mediahub.client.core.network.ApiFailure
import io.github.kry4onok.mediahub.client.core.session.safeMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FavoriteState(
    val selected: Boolean = false,
    val loaded: Boolean = false,
    val pending: Boolean = false,
    val uncertain: Boolean = false,
    val error: String? = null,
)

class FavoriteViewModel(
    private val id: String,
    private val library: LibraryRepository,
    scope: CoroutineScope? = null,
) : ViewModel() {
    private val work = scope ?: viewModelScope
    private val mutable = MutableStateFlow(FavoriteState())
    val state = mutable.asStateFlow()

    fun load() {
        if (state.value.pending) return
        mutable.value = state.value.copy(pending = true, error = null)
        work.launch {
            try {
                val favorite = library.favorite(id)
                mutable.value = state.value.copy(selected = favorite.favorite, loaded = true, uncertain = false)
                library.changed()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutable.value = state.value.copy(error = failure.safeMessage())
            } finally {
                mutable.value = state.value.copy(pending = false)
            }
        }
    }

    fun toggle() {
        if (!state.value.loaded || state.value.pending || state.value.uncertain) return
        val selected = !state.value.selected
        mutable.value = state.value.copy(pending = true, error = null)
        work.launch {
            try {
                library.setFavorite(id, selected)
                mutable.value = state.value.copy(selected = selected)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutable.value =
                    state.value.copy(error = failure.safeMessage(), uncertain = (failure as? ApiFailure)?.resultMayBeUnknown == true)
            } finally {
                mutable.value = state.value.copy(pending = false)
            }
        }
    }
}
