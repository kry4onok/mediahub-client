package io.github.kry4onok.mediahub.client.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.ChoiceChips
import io.github.kry4onok.mediahub.client.ui.components.Confirm
import io.github.kry4onok.mediahub.client.ui.components.FormField
import io.github.kry4onok.mediahub.client.ui.components.Heading
import io.github.kry4onok.mediahub.client.ui.components.Loading
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.Page
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton
import io.github.kry4onok.mediahub.client.ui.components.libraryStatus
import io.github.kry4onok.mediahub.client.ui.navigation.EditorExitGuard
import kotlinx.coroutines.launch

@Composable
fun EntryEditorScreen(
    vm: EntryEditorViewModel,
    blocked: Boolean,
    back: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val guard = remember(vm) { EditorExitGuard() }
    val work = rememberCoroutineScope()
    val discard by guard.state.collectAsStateWithLifecycle()
    val editable = !blocked && !state.pending && !state.uncertain && !state.conflict && !state.missing
    val exit = {
        if (guard.request(state.hasChanges, state.pending || state.loading, state.uncertain || state.conflict)) back()
    }
    NavigationBackHandler(state = rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true, onBackCompleted = exit)
    LaunchedEffect(vm) { vm.load() }
    LaunchedEffect(state.deleted) { if (state.deleted) back() }
    Page("Запись медиатеки", exit) {
        if (blocked) Notice("Прогресс обновляется. Вернитесь в коллекцию и проверьте результат перед редактированием")
        if (state.loading) Loading("Загружаем запись…")
        state.media?.let { Heading(it.title, "Ваш прогресс и личная оценка") }
        state.error?.let { Notice(it, error = true) }
        state.message?.let { Notice(it) }
        if (state.uncertain || state.conflict) {
            Notice(
                if (state.conflict) {
                    "Кто-то изменил запись. Загрузите актуальную версию — ваш ввод сохранится"
                } else {
                    "Ответ потерян: изменение могло сохраниться. Сначала проверим данные на сервере"
                },
            )
            ProgressButton("Проверить изменения", state.pending) { vm.reconcile() }
        }
        if (state.base != null && state.media != null) {
            Text("Статус")
            ChoiceChips(
                libraryStatuses.map { it to libraryStatus(it) },
                state.draft.status,
                { it?.let(vm::status) },
                enabled = editable,
            )
            FormField(
                state.draft.progress,
                vm::progress,
                "Просмотрено частей",
                state.progressError,
                "От 0 до ${state.media?.totalUnits}",
                editable,
                KeyboardType.Number,
            )
            FormField(
                state.draft.rating,
                vm::rating,
                "Ваша оценка",
                state.ratingError,
                "От 1 до 10. Пустое поле убирает оценку",
                editable,
                KeyboardType.Number,
            )
            ActionButton(onClick = { vm.rating("") }, enabled = editable && state.draft.rating.isNotBlank()) { Text("Убрать оценку") }
            ProgressButton("Сохранить изменения", state.pending, state.hasChanges && editable) { vm.save() }
            if (!state.hasChanges && !state.pending && state.message == null) Text("Все изменения сохранены")
            ActionButton(
                onClick = vm::requestDelete,
                enabled = editable,
                modifier = Modifier.fillMaxWidth(),
                destructive = true,
            ) { Text("Удалить из медиатеки") }
        } else if (!state.loading && state.error != null) {
            ActionButton(onClick = { vm.load() }) { Text("Повторить загрузку") }
        }
    }
    if (state.deleteDialog) {
        Confirm("Удалить запись?", "Прогресс и личная оценка будут удалены. Произведение останется в каталоге", "Удалить", {
            vm.confirmDelete()
        }, vm::cancelDelete, destructive = true)
    }
    if (discard) {
        AlertDialog(
            onDismissRequest = guard::dismiss,
            title = { Text("Несохранённые изменения") },
            text = {
                Text(
                    if (state.missing) {
                        "Запись удалена на сервере. Перед выходом перепишите нужные значения: сохранить их в эту запись уже нельзя"
                    } else if (state.uncertain || state.conflict) {
                        "Результат последнего запроса ещё не подтверждён. Останьтесь и проверьте данные или выйдите, потеряв ввод"
                    } else {
                        "Сохраните изменения перед выходом или отбросьте введённые значения"
                    },
                )
            },
            confirmButton = {
                ActionButton(onClick = {
                    guard.dismiss()
                    if (!state.uncertain && !state.conflict && !state.missing) {
                        val save = vm.save()
                        if (save != null) {
                            work.launch {
                                save.join()
                                val saved = vm.state.value
                                if (!saved.pending &&
                                    saved.error == null &&
                                    !saved.uncertain &&
                                    !saved.conflict &&
                                    !saved.hasChanges
                                ) {
                                    back()
                                }
                            }
                        }
                    }
                }) {
                    Text(
                        if (state.missing) {
                            "Остаться"
                        } else if (state.uncertain ||
                            state.conflict
                        ) {
                            "Остаться и проверить"
                        } else {
                            "Сохранить и выйти"
                        },
                    )
                }
            },
            dismissButton = {
                Column {
                    ActionButton(onClick = { if (guard.confirm()) back() }, destructive = true) { Text("Выйти без сохранения") }
                    ActionButton(onClick = guard::dismiss) { Text("Отмена") }
                }
            },
        )
    }
}
