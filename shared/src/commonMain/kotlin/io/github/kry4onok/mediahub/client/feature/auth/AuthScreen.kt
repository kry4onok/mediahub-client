package io.github.kry4onok.mediahub.client.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.FormField
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton
import io.github.kry4onok.mediahub.client.ui.components.ScreenAction
import io.github.kry4onok.mediahub.client.ui.components.ScreenFrame
import io.github.kry4onok.mediahub.client.ui.components.SecurePasswordField
import io.github.kry4onok.mediahub.client.ui.isAppleUI

@Composable
fun AuthScreen(
    vm: AuthViewModel,
    sessionError: String?,
    settings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.registering) { scroll.scrollTo(0) }
    ScreenFrame("MediaHub", toolbarActions = listOf(ScreenAction("Подключение", !state.pending, settings)), actions = {
        ActionButton(onClick = settings, enabled = !state.pending) { Text("Подключение") }
    }) { modifier ->
        Column(
            modifier.imePadding().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (isAppleUI) {
                        if (state.registering) "Создать аккаунт" else "Вход в MediaHub"
                    } else {
                        if (state.registering) "Ваша следующая история" else "Рады видеть вас"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (state.registering) {
                        "Создайте аккаунт, чтобы собрать фильмы, сериалы и аниме в одном месте"
                    } else {
                        "Войдите, чтобы продолжить свою медиатеку"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Surface(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                        Text(
                            if (state.registering) "Уже зарегистрированы?" else "Первый раз в MediaHub?",
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        ActionButton(
                            onClick = {
                                focus.clearFocus()
                                keyboard?.hide()
                                vm.mode(!state.registering)
                            },
                            enabled = !state.pending,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (state.registering) "Уже есть аккаунт? Войти" else "Создать аккаунт", textAlign = TextAlign.Center) }
                    } else {
                        ProgressButton("Войти с этими данными", state.pending) { vm.loginExisting() }
                    }
                }
            }
        }
    }
}
