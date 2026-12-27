package com.emptysol.kiradrop.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.emptysol.kiradrop.shared.platform.createPlatformBridge
import com.emptysol.kiradrop.shared.state.KiraDropStore
import com.emptysol.kiradrop.shared.ui.KiraDropApp

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val bridge = createPlatformBridge()
    val store = KiraDropStore(bridge)
    ComposeViewport("ComposeTarget") {
        KiraDropApp(
            store = store,
            platformName = bridge.platformName,
            supportsLocalServer = bridge.supportsLocalServer,
        )
    }
}
