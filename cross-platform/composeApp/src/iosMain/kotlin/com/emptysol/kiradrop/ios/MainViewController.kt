package com.emptysol.kiradrop.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.emptysol.kiradrop.shared.platform.createPlatformBridge
import com.emptysol.kiradrop.shared.state.KiraDropStore
import com.emptysol.kiradrop.shared.ui.KiraDropApp
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    val bridge = createPlatformBridge()
    val store = KiraDropStore(bridge)
    KiraDropApp(
        store = store,
        platformName = bridge.platformName,
        supportsLocalServer = true,
    )
}
