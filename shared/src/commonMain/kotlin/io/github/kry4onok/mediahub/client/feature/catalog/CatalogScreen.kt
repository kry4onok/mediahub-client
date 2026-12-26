package io.github.kry4onok.mediahub.client.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.AfterHoursHero
import io.github.kry4onok.mediahub.client.ui.components.ChoiceChips
import io.github.kry4onok.mediahub.client.ui.components.FormField
import io.github.kry4onok.mediahub.client.ui.components.Heading
import io.github.kry4onok.mediahub.client.ui.components.Loading
import io.github.kry4onok.mediahub.client.ui.components.MediaCard
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.ScreenAction
import io.github.kry4onok.mediahub.client.ui.components.ScreenFrame
import io.github.kry4onok.mediahub.client.ui.isAppleUI

@Composable
fun CatalogScreen(
    vm: CatalogViewModel,
    external: () -> Unit,
    open: (String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.reload() }
    ScreenFrame("Каталог", toolbarActions = listOf(ScreenAction("Обновить", !state.loading && !state.loadingMore, vm::reload)), actions = {
        ActionButton(onClick = vm::reload, enabled = !state.loading && !state.loadingMore) { Text("Обновить") }
    }) { modifier ->
        LazyColumn(modifier.imePadding(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!isAppleUI) {
                item {
                    AfterHoursHero(
                        "Найдите свою историю",
                        "Фильмы, сериалы и аниме — ваш следующий вечер начинается здесь",
                    )
                }
            }
            item { ActionButton(onClick = external) { Text(if (isAppleUI) "Найти новое произведение" else "Открыть AniList / TMDB") } }
            item { FormField(state.query, vm::search, "Поиск по названию") }
            item {
                ChoiceChips(
                    listOf(null to "Всё", "MOVIE" to "Фильмы", "SERIES" to "Сериалы", "ANIME" to "Аниме"),
                    state.type,
                    vm::filter,
                )
            }
            if (state.loading) item { Loading("Ищем в каталоге…") }
            state.error?.let { error -> item { Notice(error, true, "Повторить", if (state.items.isEmpty()) vm::reload else vm::loadMore) } }
            if (!state.loading &&
                state.error == null &&
                state.items.isEmpty()
            ) {
                item { Heading("Ничего не найдено", "Попробуйте другое название или измените фильтр") }
            }
            items(state.items, key = { it.id }) { media -> MediaCard(media, { open(media.id) }) }
            if (state.hasMore &&
                !state.loading
            ) {
                item { ActionButton(onClick = vm::loadMore, enabled = !state.loadingMore) { Text("Показать ещё") } }
            }
            if (state.loadingMore) item { Loading() }
        }
    }
}
