package com.emptysol.kiradrop.shared.platform

import com.emptysol.kiradrop.web.WebPlatformBridge

actual fun createPlatformBridge(): PlatformBridge = WebPlatformBridge()
