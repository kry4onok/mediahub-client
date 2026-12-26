package io.github.kry4onok.mediahub.client

import io.github.kry4onok.mediahub.client.core.network.ApiClient
import io.github.kry4onok.mediahub.client.core.network.ServerAddress
import io.github.kry4onok.mediahub.client.core.network.platformHttpClient
import io.github.kry4onok.mediahub.client.core.session.ApiFactory
import io.github.kry4onok.mediahub.client.core.session.SessionController
import io.github.kry4onok.mediahub.client.core.session.SessionStore
import io.github.kry4onok.mediahub.client.core.settings.AppAppearance
import io.github.kry4onok.mediahub.client.core.settings.AppearanceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Platform supplies secure storage and ordinary connection preferences; UI and behavior are shared. */
class ApplicationContainer(
    store: SessionStore,
    initialAddress: String,
    val allowHttp: Boolean,
    initialAppearance: AppAppearance = AppAppearance(),
    saveAppearance: suspend (AppAppearance) -> Unit = {},
    saveAddress: suspend (String) -> Unit,
) : AutoCloseable {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val appearance = AppearanceController(initialAppearance, scope, saveAppearance)
    val apiFactory: ApiFactory = { address, token -> ApiClient(address, platformHttpClient()) { token } }
    val session = SessionController(ServerAddress.parse(initialAddress), store, apiFactory) { saveAddress(it.origin) }

    override fun close() {
        scope.cancel()
    }
}
