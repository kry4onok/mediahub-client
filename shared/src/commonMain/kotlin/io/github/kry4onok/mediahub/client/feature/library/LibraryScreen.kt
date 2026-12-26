package io.github.kry4onok.mediahub.client.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.AfterHoursCover
import io.github.kry4onok.mediahub.client.ui.components.ChoiceChips
import io.github.kry4onok.mediahub.client.ui.components.Heading
import io.github.kry4onok.mediahub.client.ui.components.Loading
import io.github.kry4onok.mediahub.client.ui.components.MediaCard
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton
import io.github.kry4onok.mediahub.client.ui.components.ScreenAction
import io.github.kry4onok.mediahub.client.ui.components.ScreenFrame
import io.github.kry4onok.mediahub.client.ui.components.libraryStatus
import io.github.kry4onok.mediahub.client.ui.components.mediaType
import io.github.kry4onok.mediahub.client.ui.isAppleUI

@Composable
fun LibraryScreen(
    vm: LibraryViewModel,
    quick: QuickProgressViewModel,
    revision: Long,
    blockedEntries: Set<String>,
    edit: (String) -> Unit,
    detail: (String) -> Unit,
    catalog: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val action by quick.state.collectAsStateWithLifecycle()
    var filters by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm, revision) { vm.reload() }
    val rows = state.rows
    val favorites = state.favorites
    val continuing = rows.firstOrNull { it.entry.status == "IN_PROGRESS" && it.media != null && it.entry.progress < it.media.totalUnits }
    ScreenFrame(
        if (isAppleUI) "Коллекция" else "MediaHub",
        toolbarActions =
            listOf(
                ScreenAction(
                    "Обновить",
                    !state.loading && !state.loadingMore,
                    vm::reload,
                ),
            ),
        actions = {
            ActionButton(onClick = vm::reload, enabled = !state.loading && !state.loadingMore) { Text("Обновить") }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!isAppleUI) item { Heading("Твоя следующая\nлюбимая серия.", "Личная коллекция") }
            if (!state.favoritesOnly && continuing != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Продолжить", style = MaterialTheme.typography.titleLarge)
                        AfterHoursCover(continuing.media!!.title)
                        LinearProgressIndicator(progress = { continuing.entry.progress.toFloat() / continuing.media.totalUnits })
                        Text(
                            "${continuing.entry.progress} из ${continuing.media.totalUnits} · " +
                                "осталось ${continuing.media.totalUnits - continuing.entry.progress}",
                        )
                        ProgressButton(
                            if (continuing.media.type == "MOVIE") "Завершить фильм" else "+1 серия",
                            action.pending,
                            !action.uncertain,
                        ) { quick.advance(continuing.entry, continuing.media) }
                        ActionButton(
                            onClick = { edit(continuing.entry.id) },
                            enabled = !action.pending && !action.uncertain,
                        ) { Text("Изменить запись") }
                    }
                }
            }
            action.error?.let { item { Notice(it, true, if (action.uncertain) "Проверить прогресс" else null, quick::reconcile) } }
            item {
                ChoiceChips(
                    listOf("all" to "Коллекция", "favorites" to "♥ Избранное"),
                    if (state.favoritesOnly) "favorites" else "all",
                    { vm.favoritesOnly(it == "favorites") },
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ActionButton(onClick = { filters = !filters }) { Text(if (filters) "Скрыть фильтры" else "Фильтры") }
                    if (!filters) ActionButton(onClick = vm::planned) { Text("В планах") }
                }
            }
            if (filters) {
                item {
                    ChoiceChips(
                        listOf(null to "Все типы", "ANIME" to "Аниме", "SERIES" to "Сериалы", "MOVIE" to "Фильмы"),
                        state.type,
                        vm::type,
                    )
                }
                if (!state.favoritesOnly) {
                    item {
                        ChoiceChips(
                            listOf(null to "Все статусы") + libraryStatuses.map { it to libraryStatus(it) },
                            state.status,
                            vm::filter,
                        )
                    }
                    item {
                        Text("Минимальная личная оценка")
                        ChoiceChips(
                            listOf(null to "Любая") + (1..10).map { it.toString() to "$it+" },
                            state.minimumRating?.toString(),
                            { vm.minimumRating(it?.toInt()) },
                        )
                    }
                }
                item { ActionButton(onClick = vm::reset) { Text("Сбросить фильтры") } }
            }
            if (!filters && (state.status != null || state.minimumRating != null || state.type != null)) {
                item {
                    Text(
                        "Фильтры: ${state.type?.let(::mediaType) ?: "все типы"} · ${state.status?.let(
                            ::libraryStatus,
                        ) ?: "все статусы"} · оценка ${state.minimumRating ?: "любая"}",
                    )
                }
            }
            if (state.loading) item { Loading("Загружаем коллекцию…") }
            state.error?.let { item { Notice(it, true, "Повторить", vm::reload) } }
            if (!state.loading && state.error == null && !state.hasMore && rows.isEmpty() && favorites.isEmpty()) {
                item {
                    Heading("Здесь пока пусто", "Найдите историю в каталоге или измените фильтры")
                    ActionButton(onClick = catalog) { Text("Открыть каталог") }
                }
            }
            if (!state.loading) {
                if (state.favoritesOnly) {
                    items(favorites, key = { it.mediaId }) { row ->
                        row.media?.let { MediaCard(it, { detail(row.mediaId) }) { Text("♥ В избранном") } }
                            ?: Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Heading("Название пока недоступно", "♥ В избранном · тип пока не удалось проверить")
                                Notice(row.error.orEmpty(), true, "Повторить загрузку названия", vm::reload)
                                ActionButton(onClick = { detail(row.mediaId) }) { Text("Открыть произведение") }
                            }
                    }
                } else {
                    items(rows, key = { it.entry.id }) { row ->
                        row.media?.let { media ->
                            MediaCard(media, { edit(row.entry.id) }, enabled = row.entry.id !in blockedEntries) {
                                Text("${libraryStatus(row.entry.status)} · ${row.entry.progress} из ${media.totalUnits}")
                                Text("Ваша оценка: ${row.entry.rating ?: "пока нет"}")
                                if (row.entry.progress < media.totalUnits) {
                                    ActionButton(
                                        onClick = { quick.advance(row.entry, media) },
                                        enabled = !action.pending && !action.uncertain,
                                    ) {
                                        Text(if (media.type == "MOVIE") "Завершить фильм" else "+1 серия")
                                    }
                                }
                                ActionButton(onClick = { detail(media.id) }) { Text("Подробнее / избранное") }
                            }
                        } ?: Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Heading("Название пока недоступно", "Запись сохранена; тип произведения пока не удалось проверить")
                            Text("${libraryStatus(row.entry.status)} · просмотрено частей: ${row.entry.progress}")
                            Text("Ваша оценка: ${row.entry.rating ?: "пока нет"}")
                            Notice(row.error.orEmpty(), true, "Повторить загрузку названия", vm::reload)
                            ActionButton(
                                onClick = { edit(row.entry.id) },
                                enabled = row.entry.id !in blockedEntries,
                            ) { Text("Открыть запись") }
                        }
                    }
                }
            }
            if (state.hasMore &&
                !state.loading
            ) {
                item { ActionButton(onClick = vm::loadMore, enabled = !state.loadingMore) { Text("Показать ещё") } }
            }
            if (state.loadingMore) item { Loading() }
        }
    }
}
