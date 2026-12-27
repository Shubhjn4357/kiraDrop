package com.emptysol.kiradrop.shared.platform

import com.emptysol.kiradrop.desktop.DesktopPlatformBridge

actual fun createPlatformBridge(): PlatformBridge = DesktopPlatformBridge()
