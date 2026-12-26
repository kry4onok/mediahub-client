package io.github.kry4onok.mediahub.client.feature.catalog

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.ui.components.AfterHoursHero
import io.github.kry4onok.mediahub.client.ui.components.ChoiceChips
import io.github.kry4onok.mediahub.client.ui.components.FormField
import io.github.kry4onok.mediahub.client.ui.components.Heading
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.Page
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton
import io.github.kry4onok.mediahub.client.ui.components.rating

@Composable
fun ExternalCatalogScreen(
    vm: ExternalCatalogViewModel,
    back: () -> Unit,
    open: (String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Page("Новые истории", back) {
        AfterHoursHero(
            "Больше, чем\nтвоя коллекция.",
            "Реальный поиск в AniList и TMDB. Импортируйте историю, затем добавьте её в свою коллекцию",
        )
        ChoiceChips(
            listOf("ANIME" to "Аниме / AniList", "MOVIE" to "Фильмы / TMDB", "SERIES" to "Сериалы / TMDB"),
            state.type,
            vm::type,
            enabled = !state.pending,
        )
        FormField(state.query, vm::query, "Название для внешнего поиска", error = state.queryError, enabled = !state.pending)
        ProgressButton("Найти во внешнем каталоге", state.pending) { vm.search() }
        state.error?.let { Notice(it, true) }
        if (state.searched && state.items.isEmpty() && !state.pending && state.error == null) {
            Heading("Ничего не найдено", "Попробуйте другое название")
        }
        state.importedId?.let { id ->
            Notice("История уже в каталоге. Теперь можно добавить прогресс или избранное")
            ProgressButton("Открыть импортированную историю", false) { open(id) }
        }
        state.items.forEach { item ->
            Heading(item.title, "${item.provider} · ${item.totalUnits?.let { "$it частей" } ?: "Количество частей ещё неизвестно"}")
            Text("Внешняя оценка: ${rating(item.externalRating)}")
            TextButton(
                onClick = { vm.importMedia(item) },
                enabled =
                    !state.pending && state.importedId == null && (item.totalUnits != null || item.provider == "TMDB"),
            ) {
                Text("Импортировать ${item.title}")
            }
        }
        Text("AniList · anilist.co / TMDB · themoviedb.org. Этот продукт использует TMDB API, но не одобрен и не сертифицирован TMDB.")
    }
}
