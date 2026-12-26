package io.github.kry4onok.mediahub.client.core.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class AppAppearance(
    val theme: ThemeMode = ThemeMode.DARK,
    val largeText: Boolean = false,
) {
    fun encode(): String = format.encodeToString(this)

    companion object {
        private val format = Json { ignoreUnknownKeys = true }

        fun decode(value: String?): AppAppearance =
            value?.let { runCatching { format.decodeFromString<AppAppearance>(it) }.getOrNull() } ?: AppAppearance()
    }
}

data class AppearanceState(
    val settings: AppAppearance,
    val pending: Boolean = false,
    val error: String? = null,
)

class AppearanceController(
    initial: AppAppearance,
    private val scope: CoroutineScope,
    private val persist: suspend (AppAppearance) -> Unit,
) {
    private val mutable = MutableStateFlow(AppearanceState(initial))
    val state = mutable.asStateFlow()

    fun theme(value: ThemeMode) = update { it.copy(theme = value) }

    fun largeText(value: Boolean) = update { it.copy(largeText = value) }

    fun reset() = update { AppAppearance() }

    private fun update(change: (AppAppearance) -> AppAppearance) {
        val before = mutable.value
        if (before.pending) return
        val next = change(before.settings)
        if (next == before.settings) {
            mutable.value = before.copy(error = null)
            return
        }
        mutable.value = before.copy(pending = true, error = null)
        scope.launch {
            try {
                persist(next)
                mutable.value = AppearanceState(next, pending = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.value = before.copy(error = "Не удалось сохранить настройки. Попробуйте ещё раз")
            } finally {
                mutable.value = mutable.value.copy(pending = false)
            }
        }
    }
}
