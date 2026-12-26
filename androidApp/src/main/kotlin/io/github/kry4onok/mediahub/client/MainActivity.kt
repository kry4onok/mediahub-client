package io.github.kry4onok.mediahub.client

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kry4onok.mediahub.client.core.network.ServerAddress
import io.github.kry4onok.mediahub.client.core.session.AndroidSessionStore
import io.github.kry4onok.mediahub.client.core.settings.AppAppearance
import io.github.kry4onok.mediahub.client.feature.settings.ServerConnectionScreen
import io.github.kry4onok.mediahub.client.feature.settings.ServerConnectionViewModel
import io.github.kry4onok.mediahub.client.ui.components.ActionButton
import io.github.kry4onok.mediahub.client.ui.components.Heading
import io.github.kry4onok.mediahub.client.ui.components.Notice
import io.github.kry4onok.mediahub.client.ui.components.Page
import io.github.kry4onok.mediahub.client.ui.components.ProgressButton
import io.github.kry4onok.mediahub.client.ui.theme.MediaHubTheme
import io.github.kry4onok.mediahub.client.ui.theme.isDarkAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

class MainActivity : ComponentActivity() {
    private val model by viewModels<AndroidApplicationModel>()
    private var granted by mutableStateOf(false)
    private var denied by mutableStateOf(false)
    private val requestNetwork =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { accepted ->
            granted = accepted
            denied =
                !accepted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        updatePermission()
        setContent { AndroidContent(model.container) }
    }

    override fun onResume() {
        super.onResume()
        updatePermission()
    }

    private fun updatePermission() {
        granted =
            Build.VERSION.SDK_INT < 37 ||
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    }

    @Composable
    private fun AndroidContent(container: ApplicationContainer) {
        val session by container.session.state.collectAsStateWithLifecycle()
        val appearance by container.appearance.state.collectAsStateWithLifecycle()
        val dark = isDarkAppearance(appearance.settings)
        SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        var settings by remember { mutableStateOf(false) }
        if (!granted && isLocal(session.address.origin)) {
            MediaHubTheme(appearance.settings) {
                if (settings) {
                    val vm =
                        viewModel(
                            key = "local-network-connection",
                        ) { ServerConnectionViewModel(container.session, container.apiFactory, container.allowHttp) }
                    ServerConnectionScreen(vm) { settings = false }
                } else {
                    Page("MediaHub") {
                        Heading("Подключение к компьютеру", "Для локального сервера нужен доступ к локальной сети")
                        if (denied) {
                            Notice(
                                "Доступ не разрешён. Повторите запрос или разрешите локальную сеть в настройках приложения",
                                error = true,
                            )
                        }
                        ProgressButton("Разрешить доступ", false) { requestNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }
                        if (denied) {
                            ActionButton(onClick = {
                                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                            }) { Text("Настройки приложения") }
                        }
                        ActionButton(onClick = { settings = true }) { Text("Выбрать другой сервер") }
                    }
                }
            }
        } else {
            App(container)
        }
    }
}

class AndroidApplicationModel(
    application: Application,
) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("mediahub.connection", Application.MODE_PRIVATE)
    private val fallback = if (BuildConfig.DEBUG) "http://10.0.2.2:8080" else "https://localhost:8443"
    private val initial =
        runCatching { preferences.getString("origin", null)?.let(ServerAddress::parse)?.origin }
            .getOrNull()
            ?.takeIf { BuildConfig.DEBUG || it.startsWith("https://") } ?: fallback
    val container =
        ApplicationContainer(
            AndroidSessionStore(application),
            initial,
            BuildConfig.DEBUG,
            initialAppearance = AppAppearance.decode(preferences.getString("appearance", null)),
            saveAppearance = { value ->
                withContext(Dispatchers.IO) { check(preferences.edit().putString("appearance", value.encode()).commit()) }
            },
        ) { origin ->
            withContext(Dispatchers.IO) { check(preferences.edit().putString("origin", origin).commit()) }
        }

    override fun onCleared() {
        container.close()
    }
}

private fun isLocal(origin: String): Boolean {
    val host =
        runCatching { URI(origin).host }
            .getOrNull()
            .orEmpty()
            .lowercase()
            .removePrefix("[")
            .removeSuffix("]")
    val parts = host.split('.').map { it.toIntOrNull() }
    return host == "localhost" ||
        host == "::1" ||
        host.endsWith(".local") ||
        parts.firstOrNull() in listOf(10, 127) ||
        (parts.getOrNull(0) == 192 && parts.getOrNull(1) == 168) ||
        (parts.getOrNull(0) == 172 && parts.getOrNull(1) in 16..31)
}
