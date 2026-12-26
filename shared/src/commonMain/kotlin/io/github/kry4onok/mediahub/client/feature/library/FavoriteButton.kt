package io.github.kry4onok.mediahub.client.feature.library

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.Notice

@Composable
fun FavoriteButton(vm: FavoriteViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.load() }
    state.error?.let { Notice(it, error = true) }
    ActionButton(onClick = { if (state.uncertain || !state.loaded) vm.load() else vm.toggle() }, enabled = !state.pending) {
        Text(
            when {
                state.pending -> "Проверяем избранное…"
                state.uncertain || !state.loaded -> "Проверить избранное"
                state.selected -> "♥ В избранном · убрать"
                else -> "♡ В избранное"
            },
        )
    }
}
