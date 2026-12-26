package io.github.kry4onok.mediahub.client.feature.auth

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.AfterHoursHero
import io.github.kry4onok.mediahub.client.ui.components.FormField
import io.github.kry4onok.mediahub.client.ui.components.Heading
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.Page
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton
import io.github.kry4onok.mediahub.client.ui.components.SecurePasswordField

@Composable
fun AuthScreen(
    vm: AuthViewModel,
    sessionError: String?,
    settings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var help by remember { mutableStateOf(false) }
    Page("MediaHub") {
        AfterHoursHero("Твоя медиатека", "Твои фильмы, сериалы и аниме. Твоя следующая любимая история.")
        Spacer(Modifier.height(8.dp))
        Heading(
            if (state.registering) "Ваша следующая история" else "Рады видеть вас",
            if (state.registering) {
                "Создайте аккаунт, чтобы собрать фильмы, сериалы и аниме в одном месте"
            } else {
                "Войдите, чтобы продолжить свою медиатеку"
            },
        )
        if (sessionError != null) Notice(sessionError, error = true)
        if (state.registering) FormField(state.name, vm::name, "Имя", state.nameError, enabled = !state.pending)
        FormField(state.email, vm::email, "Email", state.emailError, enabled = !state.pending, keyboard = KeyboardType.Email)
        SecurePasswordField(
            vm.passwordInput,
            "Пароль",
            state.passwordError,
            if (state.registering) "От 8 символов, до 72 байт UTF-8" else null,
            enabled = !state.pending,
        )
        state.error?.let { Notice(it, error = true) }
        if (state.recovery == AuthRecovery.NONE) {
            ProgressButton(if (state.registering) "Создать аккаунт" else "Войти", state.pending) { vm.submit() }
            ActionButton(onClick = {
                vm.mode(!state.registering)
            }, enabled = !state.pending) { Text(if (state.registering) "Уже есть аккаунт? Войти" else "Создать аккаунт") }
        } else {
            ProgressButton("Войти с этими данными", state.pending) { vm.loginExisting() }
        }
        ActionButton(onClick = { help = true }, enabled = !state.pending) { Text("Помощь со входом") }
    }
    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            title = { Text("Помощь со входом") },
            text = { Text("Проверь email и пароль. Если приложение не может подключиться, проверь соединение в настройках.") },
            confirmButton = {
                ActionButton(onClick = {
                    help = false
                    settings()
                }) { Text("Настройки подключения") }
            },
            dismissButton = { ActionButton(onClick = { help = false }) { Text("Закрыть") } },
        )
    }
}
