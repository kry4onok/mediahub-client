package io.github.kry4onok.mediahub.client.feature.library

import io.github.kry4onok.mediahub.client.core.network.EntryUpdateRequest
import io.github.kry4onok.mediahub.client.core.network.LibraryEntryDto
import io.github.kry4onok.mediahub.client.core.session.SessionController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class LibraryRepository(
    private val session: SessionController,
) {
    private val lease = session.lease()
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()

    fun changed() {
        changes.update { it + 1 }
    }

    suspend fun favorites(offset: Int = 0) = session.request(lease) { favorites(offset) }

    suspend fun favorite(id: String) = session.request(lease) { favorite(id) }

    suspend fun setFavorite(
        id: String,
        selected: Boolean,
    ) {
        session.request(lease) { setFavorite(id, selected) }
        changed()
    }

    suspend fun list(
        status: String?,
        offset: Int,
        minimumRating: Int? = null,
    ): List<LibraryEntryDto> = session.request(lease) { library(status = status, minimumRating = minimumRating, offset = offset) }

    suspend fun entry(id: String): LibraryEntryDto = session.request(lease) { getEntry(id) }

    suspend fun byMedia(id: String): LibraryEntryDto? = session.request(lease) { findEntryByMedia(id) }

    suspend fun add(id: String): LibraryEntryDto = session.request(lease) { addEntry(id) }.also { changed() }

    suspend fun update(
        id: String,
        request: EntryUpdateRequest,
    ): LibraryEntryDto =
        session
            .request(lease) {
                updateEntry(id, request)
            }.also { changed() }

    suspend fun delete(id: String) {
        session.request(lease) { deleteEntry(id) }
        changed()
    }
}
