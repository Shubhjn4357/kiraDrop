package com.example.core.protocol

/**
 * Pure Kotlin (KMP commonMain-ready) LocalSend v2 + FluxDrop protocol constants.
 * Compatible with LocalSend v2 clients on Android, iOS, Windows, macOS, Linux, and Web.
 */
object FluxProtocol {
    const val PROTOCOL_VERSION = "2.0"
    const val APP_BRAND = "kiraDrop"
    val APP_VERSION: String get() = com.example.BuildConfig.VERSION_NAME
    const val REPO_HANDLE = "@Shubhjn4357"
    const val DEFAULT_GITHUB_REPO = "Shubhjn4357/kiradrop"

    // LocalSend v2 standard multicast address (stays inside 224.0.0.0/24 for Android compatibility)
    const val MULTICAST_GROUP = "224.0.0.167"
    const val DEFAULT_PORT = 53317

    // REST API v2 paths
    const val PATH_INFO = "/api/localsend/v2/info"
    const val PATH_REGISTER = "/api/localsend/v2/register"
    const val PATH_PREPARE_UPLOAD = "/api/localsend/v2/prepare-upload"
    const val PATH_UPLOAD = "/api/localsend/v2/upload"
    const val PATH_CANCEL = "/api/localsend/v2/cancel"

    // FluxDrop extended Web Drop portal & mesh paths
    const val PATH_WEB_ROOT = "/"
    const val PATH_WEB_FILES = "/api/fluxdrop/files"
    const val PATH_WEB_DOWNLOAD = "/api/fluxdrop/download"
    const val PATH_WEB_DOWNLOAD_ALL = "/api/fluxdrop/download-all"
    const val PATH_MESH_CHAT = "/api/kiradrop/mesh-chat"
    const val PATH_WEBRTC_SIGNAL = "/api/kiradrop/signal"
    const val PATH_SHARED_FOLDER_LIST = "/api/kiradrop/shared-folder"
    const val PATH_SHARED_FOLDER_DOWNLOAD = "/api/kiradrop/shared-folder/download"

    // Offline LAN mesh chat multicast port (separate from LocalSend v2 discovery port)
    const val MESH_CHAT_PORT = 53318
    const val WALKIE_LIVE_PORT = 53319
    const val MESH_MAX_TTL = 3

    // mDNS / DNS-SD service types
    const val NSD_TYPE_FLUXDROP = "_fluxdrop._tcp."
    const val NSD_TYPE_LOCALSEND = "_localsend._tcp."

    // Timing constants
    const val ANNOUNCEMENT_INTERVAL_MS = 12_000L
    const val PEER_STALE_TIMEOUT_MS = 60_000L
    const val TRANSFER_BUFFER_SIZE = 64 * 1024 // 64 KB high-throughput buffer
}

enum class DevicePlatform(val protocolValue: String, val displayLabel: String) {
    MOBILE("mobile", "Android / Phone"),
    TABLET("mobile", "Tablet"),
    DESKTOP("desktop", "Windows / macOS"),
    WEB("web", "Web Browser"),
    HEADLESS("headless", "Node / Server");

    companion object {
        fun fromProtocol(value: String?, model: String? = null): DevicePlatform {
            val lowerModel = model.orEmpty().lowercase()
            return when (value?.lowercase()) {
                "web" -> WEB
                "desktop" -> DESKTOP
                "headless" -> HEADLESS
                "mobile" -> if ("tab" in lowerModel || "ipad" in lowerModel) TABLET else MOBILE
                else -> when {
                    "win" in lowerModel || "mac" in lowerModel || "linux" in lowerModel -> DESKTOP
                    "web" in lowerModel || "browser" in lowerModel -> WEB
                    else -> MOBILE
                }
            }
        }
    }
}

enum class DiscoveryChannel(val label: String) {
    MULTICAST("LocalSend v2"),
    NSD("mDNS / iDrop"),
    HTTP_REGISTER("LAN Direct"),
    MANUAL("Manual IP"),
    WEB_PORTAL("Web Drop"),
    WEBRTC("WebRTC P2P"),
}
