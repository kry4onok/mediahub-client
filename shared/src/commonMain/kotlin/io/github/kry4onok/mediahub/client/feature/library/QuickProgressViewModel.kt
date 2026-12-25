package io.github.kry4onok.mediahub.client.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kry4onok.mediahub.client.core.network.ApiFailure
import io.github.kry4onok.mediahub.client.core.network.EntryUpdateRequest
import io.github.kry4onok.mediahub.client.core.network.LibraryEntryDto
import io.github.kry4onok.mediahub.client.core.network.MediaDto
import io.github.kry4onok.mediahub.client.core.session.safeMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class QuickProgressState(
    val pending: Boolean = false,
    val uncertain: Boolean = false,
    val entryId: String? = null,
    val confirmed: LibraryEntryDto? = null,
    val error: String? = null,
)

class QuickProgressViewModel(
    private val library: LibraryRepository,
    scope: CoroutineScope? = null,
) : ViewModel() {
    private val work = scope ?: viewModelScope
    private val mutable = MutableStateFlow(QuickProgressState())
    val state = mutable.asStateFlow()

    fun advance(
        entry: LibraryEntryDto,
        media: MediaDto,
    ) {
        if (state.value.pending || state.value.uncertain || entry.progress >= media.totalUnits) return
        if (!library.beginQuickProgress(entry.id)) return
        val next = if (media.type == "MOVIE") media.totalUnits else entry.progress + 1
        mutable.value = QuickProgressState(pending = true, entryId = entry.id)
        work.launch {
            try {
                val saved =
                    library.update(
                        entry.id,
                        EntryUpdateRequest(
                            entry.version,
                            status = if (next == media.totalUnits) "COMPLETED" else "IN_PROGRESS",
                            progress = next,
                        ),
                    )
                mutable.value = state.value.copy(confirmed = saved)
            } catch (cancelled: CancellationException) {
                mutable.value = state.value.copy(uncertain = true, error = "Ответ потерян. Проверьте прогресс перед редактированием")
                throw cancelled
            } catch (failure: Exception) {
                val api = failure as? ApiFailure
                mutable.value =
                    state.value.copy(error = failure.safeMessage(), uncertain = api?.resultMayBeUnknown == true || api?.status == 409)
            } finally {
                if (!state.value.uncertain) library.endQuickProgress(entry.id)
                mutable.value = state.value.copy(pending = false)
            }
        }
    }

    fun reconcile() {
        val id = state.value.entryId ?: return
        if (state.value.pending || !state.value.uncertain) return
        mutable.value = state.value.copy(pending = true, error = null)
        work.launch {
            try {
                val entry = library.entry(id)
                library.changed()
                library.endQuickProgress(id)
                mutable.value = state.value.copy(confirmed = entry, uncertain = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val api = failure as? ApiFailure
                if (api?.status == 404 && api.code == "library_entry_not_found") {
                    library.endQuickProgress(id)
                    library.changed()
                    mutable.value = state.value.copy(uncertain = false)
                }
                mutable.value = state.value.copy(error = failure.safeMessage())
            } finally {
                mutable.value = state.value.copy(pending = false)
            }
        }
    }
}
