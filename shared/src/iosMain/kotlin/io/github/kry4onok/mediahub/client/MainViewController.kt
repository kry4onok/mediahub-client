package io.github.kry4onok.mediahub.client

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kry4onok.mediahub.client.core.network.ServerAddress
import io.github.kry4onok.mediahub.client.core.session.IosSessionStore
import io.github.kry4onok.mediahub.client.core.settings.AppAppearance
import io.github.kry4onok.mediahub.client.core.settings.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController

fun createMainViewController(debug: Boolean): UIViewController =
    ComposeUIViewController(configure = {
        // The shared layout handles IME insets; keep the native host and toolbar fixed.
        onFocusBehavior = OnFocusBehavior.DoNothing
    }) {
        val container =
            remember {
                val preferences = NSUserDefaults.standardUserDefaults
                val fallback = if (debug) "http://localhost:8080" else "https://localhost:8443"
                val initial =
                    runCatching { preferences.stringForKey("mediahub.serverOrigin")?.let(ServerAddress::parse)?.origin }
                        .getOrNull()
                        ?.takeIf { debug || it.startsWith("https://") } ?: fallback
                ApplicationContainer(
                    IosSessionStore(),
                    initial,
                    debug,
                    initialAppearance = AppAppearance.decode(preferences.stringForKey("mediahub.appearance")),
                    saveAppearance = { value ->
                        withContext(Dispatchers.IO) { preferences.setObject(value.encode(), forKey = "mediahub.appearance") }
                    },
                ) { origin ->
                    withContext(Dispatchers.IO) { preferences.setObject(origin, forKey = "mediahub.serverOrigin") }
                }
            }
        val appearance by container.appearance.state.collectAsStateWithLifecycle()
        val controller = LocalUIViewController.current
        val style =
            when (appearance.settings.theme) {
                ThemeMode.SYSTEM -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
                ThemeMode.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
                ThemeMode.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
            }
        SideEffect {
            controller.overrideUserInterfaceStyle = style
            controller.view.window?.overrideUserInterfaceStyle = style
        }
        LaunchedEffect(controller, style) {
            // UIKit's standalone bars resolve Liquid Glass appearance from their window.
            // The first composition can run before SwiftUI attaches this controller.
            while (controller.view.window == null) withFrameNanos { }
            controller.view.window?.overrideUserInterfaceStyle = style
        }
        DisposableEffect(container) { onDispose { container.close() } }
        App(container)
    }
