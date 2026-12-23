package io.github.kry4onok.mediahub.client.feature.auth

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kry4onok.mediahub.client.core.network.ApiFailure
import io.github.kry4onok.mediahub.client.core.session.safeMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthRecovery { NONE, LOGIN_CREATED_ACCOUNT, LOGIN_TO_CHECK }

data class AuthState(
    val registering: Boolean = false,
    val email: String = "",
    val name: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val nameError: String? = null,
    val error: String? = null,
    val pending: Boolean = false,
    val recovery: AuthRecovery = AuthRecovery.NONE,
)

class AuthViewModel(
    private val repository: AuthRepository,
    registering: Boolean = false,
    scope: CoroutineScope? = null,
) : ViewModel() {
    private val work = scope ?: viewModelScope
    private val mutable = MutableStateFlow(AuthState(registering = registering))
    val state = mutable.asStateFlow()

    // One in-memory source for secure text. No Saver or SavedStateHandle.
    val passwordInput = TextFieldState()

    init {
        work.launch {
            snapshotFlow { passwordInput.text.toString() }.drop(1).collect {
                mutable.update { form -> form.copy(passwordError = null) }
            }
        }
    }

    fun email(value: String) {
        if (!state.value.pending) mutable.update { it.copy(email = value, emailError = null) }
    }

    fun password(value: String) {
        if (!state.value.pending) {
            passwordInput.edit { replace(0, length, value) }
            mutable.update { it.copy(passwordError = null) }
        }
    }

    fun name(value: String) {
        if (!state.value.pending) mutable.update { it.copy(name = value, nameError = null) }
    }

    fun mode(registering: Boolean) {
        if (!state.value.pending && state.value.recovery == AuthRecovery.NONE) {
            mutable.update {
                it.copy(registering = registering, error = null, emailError = null, passwordError = null, nameError = null)
            }
        }
    }

    fun submit(): Job? = if (state.value.recovery == AuthRecovery.NONE) send(false) else null

    fun loginExisting(): Job? = send(true)

    private fun send(loginOnly: Boolean): Job? {
        if (state.value.pending) return null
        val form = state.value
        val password = passwordInput.text.toString()
        val registering = form.registering && !loginOnly
        val errors =
            form.copy(
                emailError = AuthValidation.email(form.email),
                passwordError = AuthValidation.password(password),
                nameError = if (registering) AuthValidation.name(form.name) else null,
                error = null,
            )
        mutable.value = errors
        if (errors.emailError != null || errors.passwordError != null || errors.nameError != null) return null
        mutable.update { it.copy(pending = true) }
        return work.launch {
            var registered = false
            try {
                if (registering) {
                    repository.register(form.email, password, form.name)
                    registered = true
                }
                repository.login(form.email, password)
                passwordInput.edit { replace(0, length, "") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val recovery =
                    when {
                        registered -> AuthRecovery.LOGIN_CREATED_ACCOUNT
                        loginOnly &&
                            form.recovery == AuthRecovery.LOGIN_TO_CHECK &&
                            (failure as? ApiFailure)?.code == "invalid_credentials" -> AuthRecovery.NONE
                        registering && (failure as? ApiFailure)?.resultMayBeUnknown == true -> AuthRecovery.LOGIN_TO_CHECK
                        else -> state.value.recovery
                    }
                mutable.update {
                    it.copy(
                        error =
                            when {
                                registered -> "Аккаунт создан. Вход не завершён — попробуйте войти"
                                loginOnly && form.recovery == AuthRecovery.LOGIN_TO_CHECK && recovery == AuthRecovery.NONE ->
                                    "Вход не выполнен. Проверьте данные или явно повторите регистрацию; предыдущий результат неизвестен"
                                recovery == AuthRecovery.LOGIN_TO_CHECK -> "Ответ о регистрации потерян. Попробуйте войти с этими данными"
                                (failure as? ApiFailure)?.code == "invalid_credentials" -> "Проверьте email и пароль"
                                else -> failure.safeMessage()
                            },
                        recovery = recovery,
                        emailError =
                            when ((failure as? ApiFailure)?.code) {
                                "email_already_exists" -> "Этот email уже зарегистрирован — войдите"
                                "invalid_email" -> "Проверьте адрес email: сервер не принимает этот домен или формат"
                                else -> it.emailError
                            },
                        passwordError =
                            if ((failure as? ApiFailure)?.code ==
                                "invalid_password"
                            ) {
                                "Пароль не соответствует требованиям сервера"
                            } else {
                                it.passwordError
                            },
                        nameError = if ((failure as? ApiFailure)?.code == "invalid_display_name") "Проверьте имя" else it.nameError,
                    )
                }
            } finally {
                mutable.update { it.copy(pending = false) }
            }
        }
    }
}
