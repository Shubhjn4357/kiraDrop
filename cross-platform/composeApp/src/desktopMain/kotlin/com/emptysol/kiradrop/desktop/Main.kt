package com.emptysol.kiradrop.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.emptysol.kiradrop.shared.state.KiraDropStore
import com.emptysol.kiradrop.shared.ui.KiraDropApp
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.SystemTray
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import javax.imageio.ImageIO
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    DesktopLogger.init()
    try {
        val preferredPort = args.firstOrNull { it.startsWith("--port=") }?.substringAfter("=")?.toIntOrNull()
        val alias = args.firstOrNull { it.startsWith("--alias=") }?.substringAfter("=")?.takeIf { it.isNotBlank() }
        val noGui = args.any { it == "--no-gui" || it == "--headless" }
        val smokeTest = args.any { it == "--smoke-test" }

        val bridge = DesktopPlatformBridge(
            defaultAlias = alias ?: (System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: "kiraDrop Desktop"),
            overridePort = preferredPort,
        )
        val store = KiraDropStore(bridge)

        if (smokeTest || noGui) {
            store.start()
            Thread.sleep(300)
            val port = store.activePort.value
            val fp = store.fingerprint.value
            val probe = URI("http://127.0.0.1:$port/api/localsend/v2/info").toURL().openConnection() as HttpURLConnection
            probe.connectTimeout = 3000
            probe.readTimeout = 3000
            val code = probe.responseCode
            val body = probe.inputStream.bufferedReader().use { it.readText() }
            probe.disconnect()
            if (smokeTest) {
                bridge.stopServices()
                if (code != 200 || !body.contains(fp.take(12))) {
                    error("Smoke test failed: HTTP $code")
                }
                DesktopLogger.info("Smoke test OK (HTTP $code on port $port)")
                exitProcess(0)
            }
            DesktopLogger.info("kiraDrop Desktop headless node running on http://${store.localIp.value}:$port")
            Thread.currentThread().join()
            return
        }

        if (GraphicsEnvironment.isHeadless()) {
            DesktopLogger.info("Headless environment detected — running server only.")
            store.start()
            Thread.currentThread().join()
            return
        }

        val traySupported = runCatching { SystemTray.isSupported() }.getOrDefault(false)
        val appIconPainter = runCatching {
            val stream = DesktopPlatformBridge::class.java.classLoader.getResourceAsStream("kiradrop.png")
                ?: listOf(File("packaging/kiradrop.png"), File("cross-platform/packaging/kiradrop.png")).firstOrNull { it.isFile }?.inputStream()
            stream?.use { ImageIO.read(it) }?.toComposeImageBitmap()?.let { BitmapPainter(it) }
        }.getOrNull()

        application(exitProcessOnExit = true) {
            var windowVisible by remember { mutableStateOf(true) }
            val windowState = rememberWindowState(size = DpSize(980.dp, 700.dp))

            if (traySupported && appIconPainter != null) {
                Tray(
                    icon = appIconPainter,
                    tooltip = "kiraDrop · ${store.settings.value.deviceAlias}",
                    onAction = { windowVisible = true },
                    menu = {
                        Item("Show kiraDrop", onClick = { windowVisible = true })
                        Item("Open Received Folder", onClick = { store.openFolder(store.settings.value.saveFolder) })
                        Separator()
                        Item("Quit", onClick = {
                            bridge.stopServices()
                            exitApplication()
                        })
                    },
                )
            }

            if (windowVisible) {
                Window(
                    onCloseRequest = {
                        if (traySupported) {
                            windowVisible = false
                        } else {
                            bridge.stopServices()
                            exitApplication()
                        }
                    },
                    state = windowState,
                    title = "kiraDrop",
                    icon = appIconPainter,
                ) {
                    window.minimumSize = Dimension(420, 620)
                    KiraDropApp(
                        store = store,
                        platformName = bridge.platformName,
                        supportsLocalServer = true,
                    )
                }
            }
        }
    } catch (t: Throwable) {
        DesktopLogger.error("Fatal startup error", t)
        exitProcess(1)
    }
}

private object DesktopLogger {
    val logFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".kiradrop").apply { mkdirs() }
        File(dir, "desktop.log")
    }

    fun init() {
        runCatching {
            if (logFile.exists() && logFile.length() > 512 * 1024) {
                val backup = File(logFile.parentFile, "desktop.log.prev")
                if (backup.exists()) backup.delete()
                logFile.renameTo(backup)
            }
            logFile.appendText("\n=== kiraDrop Desktop v${DesktopUpdater.APP_VERSION} started ${java.time.Instant.now()} | Java ${System.getProperty("java.version")} | OS ${System.getProperty("os.name")} ===\n")
        }
    }

    fun info(msg: String) {
        println(msg)
        runCatching { logFile.appendText("[INFO] $msg\n") }
    }

    fun error(msg: String, t: Throwable? = null) {
        System.err.println(msg)
        t?.printStackTrace(System.err)
        runCatching {
            val sw = java.io.StringWriter()
            t?.printStackTrace(java.io.PrintWriter(sw))
            logFile.appendText("[ERROR] $msg\n$sw\n")
        }
    }
}
