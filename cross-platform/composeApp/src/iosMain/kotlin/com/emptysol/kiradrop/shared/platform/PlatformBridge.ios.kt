package com.emptysol.kiradrop.shared.platform

import com.emptysol.kiradrop.ios.IosPlatformBridge

actual fun createPlatformBridge(): PlatformBridge = IosPlatformBridge()
