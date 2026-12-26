package io.github.kry4onok.mediahub.client.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import com.mohamedrejeb.calf.ui.toggle.AdaptiveSwitch
import io.github.kry4onok.mediahub.client.core.network.UserDto
import io.github.kry4onok.mediahub.client.core.settings.AppearanceController
import io.github.kry4onok.mediahub.client.core.settings.ThemeMode
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.ChoiceChips
import io.github.kry4onok.mediahub.client.ui.components.Confirm
import io.github.kry4onok.mediahub.client.ui.components.FormField
import io.github.kry4onok.mediahub.client.ui.components.MediaSymbol
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.Page
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton

@Composable
fun ProfileScreen(
    vm: ProfileViewModel,
    user: UserDto,
    appearance: AppearanceController,
    settings: () -> Unit,
    logout: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val preferences by appearance.state.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    Page("Профиль") {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { MediaSymbol("profile") }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(user.displayName, style = MaterialTheme.typography.headlineMedium)
                Text("Ваш аккаунт", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SettingsSection("Аккаунт") {
            FormField(state.name, vm::name, "Имя", state.nameError, enabled = !state.pending)
            state.error?.let { Notice(it, error = true) }
            state.message?.let { Notice(it) }
            if (state.uncertain) {
                Notice("Ответ о сохранении потерян. Сначала проверим имя на сервере")
                ProgressButton("Проверить изменения", state.pending) { vm.reconcile() }
            } else {
                ProgressButton("Сохранить имя", state.pending, state.name.trim() != user.displayName) { vm.save() }
            }
        }
        SettingsSection("Настройки приложения") {
            Text("Тема оформления", style = MaterialTheme.typography.titleSmall)
            ChoiceChips(
                listOf("SYSTEM" to "Системная", "LIGHT" to "Светлая", "DARK" to "Тёмная"),
                preferences.settings.theme.name,
                { value -> value?.let { appearance.theme(ThemeMode.valueOf(it)) } },
                enabled = !preferences.pending,
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Увеличенный текст", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Крупнее во всём приложении",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AdaptiveSwitch(
                    checked = preferences.settings.largeText,
                    onCheckedChange = appearance::largeText,
                    enabled = !preferences.pending,
                    modifier =
                        Modifier.semantics {
                            contentDescription = "Увеличить текст"
                            // Calf draws its own gesture-driven switch on iOS 26+.
                            // Expose an activation action to VoiceOver as well as touch.
                            onClick {
                                if (preferences.pending) {
                                    false
                                } else {
                                    appearance.largeText(!preferences.settings.largeText)
                                    true
                                }
                            }
                        },
                )
            }
            preferences.error?.let { Notice(it, error = true) }
            ActionButton(onClick = appearance::reset, enabled = !preferences.pending, modifier = Modifier.fillMaxWidth()) {
                Text("Сбросить оформление")
            }
        }
        SettingsSection("Дополнительно") {
            ActionButton(onClick = settings, enabled = !state.pending, modifier = Modifier.fillMaxWidth()) { Text("Настройки подключения") }
            ActionButton(onClick = { showAbout = true }, modifier = Modifier.fillMaxWidth()) { Text("Об приложении") }
        }
        ActionButton(onClick = { confirmLogout = true }, enabled = !state.pending, destructive = true, modifier = Modifier.fillMaxWidth()) {
            Text("Выйти из аккаунта")
        }
    }
    if (confirmLogout) {
        Confirm("Выйти из аккаунта?", "Медиатека останется на сервере. Для доступа потребуется снова войти", "Выйти", {
            confirmLogout = false
            logout()
        }, { confirmLogout = false }, destructive = true)
    }
    if (showAbout) {
        AdaptiveAlertDialog(
            onDismiss = { showAbout = false },
            onConfirm = { showAbout = false },
            title = "Об приложении",
            confirmText = "Понятно",
            text =
                "MediaHub — твоя коллекция фильмов, сериалов и аниме\n\n" +
                    "Источники данных\nАниме: AniList · anilist.co\nФильмы и сериалы: TMDB · themoviedb.org\n\n" +
                    "Этот продукт использует TMDB API, но не одобрен и не сертифицирован TMDB.",
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
