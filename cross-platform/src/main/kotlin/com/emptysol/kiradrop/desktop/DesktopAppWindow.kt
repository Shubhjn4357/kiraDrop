package com.emptysol.kiradrop.desktop

import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GraphicsEnvironment
import java.awt.Image
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.datatransfer.StringSelection
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import javax.imageio.ImageIO
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * Native standalone desktop control window & system tray companion for kiraDrop Desktop.
 * Uses pure JDK Swing/AWT (zero external dependencies) styled in the shared Espresso Dark & Amber-Gold theme.
 */
object DesktopAppWindow {
    private val BG = Color(0x18, 0x15, 0x11)
    private val SURFACE = Color(0x23, 0x1F, 0x18)
    private val ACCENT = Color(0xE5, 0xC3, 0x84)
    private val ACCENT_INK = Color(0x1E, 0x16, 0x08)
    private val TEXT = Color(0xED, 0xE7, 0xDC)
    private val MUTED = Color(0xB6, 0xAA, 0x96)
    private val OK = Color(0x81, 0xC9, 0x95)
    private val OUTLINE = Color(0x47, 0x3D, 0x2F)

    fun showIfSupported(
        alias: String,
        localIp: String,
        port: Int,
        fingerprintShort: String,
        shareDir: File,
        onQuit: () -> Unit,
    ): Boolean {
        if (GraphicsEnvironment.isHeadless()) return false
        val localUrl = "http://127.0.0.1:$port"
        val lanUrl = "http://$localIp:$port"

        SwingUtilities.invokeLater {
            val appIcon = loadAppIcon()
            val frame = JFrame("kiraDrop — $alias").apply {
                defaultCloseOperation = WindowConstants.HIDE_ON_CLOSE
                minimumSize = Dimension(460, 420)
                size = Dimension(480, 450)
                isResizable = false
                setLocationRelativeTo(null)
                if (appIcon != null) iconImage = appIcon
                contentPane.background = BG
                layout = BorderLayout()
            }

            val root = JPanel().apply {
                background = BG
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                border = BorderFactory.createEmptyBorder(26, 26, 22, 26)
            }

            // Header row with icon + title + live status pill
            val header = JPanel(BorderLayout(14, 0)).apply {
                isOpaque = false
                maximumSize = Dimension(Int.MAX_VALUE, 64)
                alignmentX = JPanel.LEFT_ALIGNMENT
            }
            val iconLabel = JLabel(
                if (appIcon != null) ImageIcon(appIcon.getScaledInstance(48, 48, Image.SCALE_SMOOTH))
                else null
            )
            header.add(iconLabel, BorderLayout.WEST)

            val titleStack = JPanel().apply {
                isOpaque = false
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(JLabel("kiraDrop").apply {
                    foreground = TEXT
                    font = Font("SansSerif", Font.BOLD, 22)
                })
                add(JLabel("v${DesktopUpdater.APP_VERSION} · Local Wi-Fi Sharing & Mesh").apply {
                    foreground = MUTED
                    font = Font("SansSerif", Font.PLAIN, 12)
                })
            }
            header.add(titleStack, BorderLayout.CENTER)

            val pill = RoundedPanel(OK.darker().darker(), 999, Color(OK.red, OK.green, OK.blue, 95)).apply {
                layout = FlowLayout(FlowLayout.CENTER, 10, 5)
                add(JLabel("● Online").apply {
                    foreground = OK
                    font = Font("SansSerif", Font.BOLD, 12)
                })
            }
            val pillWrap = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 10)).apply {
                isOpaque = false
                add(pill)
            }
            header.add(pillWrap, BorderLayout.EAST)
            root.add(header)
            root.add(Box.createVerticalStrut(20))

            // Device & LAN Info card
            val infoCard = RoundedPanel(SURFACE, 18, OUTLINE).apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                border = BorderFactory.createEmptyBorder(16, 18, 16, 18)
                maximumSize = Dimension(Int.MAX_VALUE, 175)
                alignmentX = JPanel.LEFT_ALIGNMENT

                add(infoRow("Device name", alias))
                add(Box.createVerticalStrut(10))
                add(infoRow("LAN address", lanUrl, highlight = true))
                add(Box.createVerticalStrut(10))
                add(infoRow("Received folder", shareDir.absolutePath))
                add(Box.createVerticalStrut(10))
                add(infoRow("Identity fingerprint", fingerprintShort.uppercase()))
            }
            root.add(infoCard)
            root.add(Box.createVerticalStrut(18))

            val noteLabel = JLabel("Running natively in the background. Open the dashboard anytime or drop files over Wi-Fi.").apply {
                foreground = MUTED
                font = Font("SansSerif", Font.PLAIN, 12)
                alignmentX = JPanel.LEFT_ALIGNMENT
            }
            root.add(noteLabel)
            root.add(Box.createVerticalStrut(18))

            // Primary action buttons
            val primaryBtn = createButton("Open Dashboard", ACCENT, ACCENT_INK) {
                openUrl(localUrl)
            }
            val folderBtn = createButton("Open Folder", SURFACE, TEXT, OUTLINE) {
                runCatching {
                    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                        Desktop.getDesktop().open(shareDir)
                    }
                }
            }
            val copyBtn = createButton("Copy LAN URL", SURFACE, TEXT, OUTLINE) {}
            copyBtn.addActionListener {
                runCatching {
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(lanUrl), null)
                    copyBtn.text = "Copied!"
                    val t = javax.swing.Timer(1600) { copyBtn.text = "Copy LAN URL" }
                    t.isRepeats = false
                    t.start()
                }
            }

            val topActions = JPanel(FlowLayout(FlowLayout.LEFT, 10, 0)).apply {
                isOpaque = false
                alignmentX = JPanel.LEFT_ALIGNMENT
                maximumSize = Dimension(Int.MAX_VALUE, 44)
                add(primaryBtn)
                add(folderBtn)
                add(copyBtn)
            }
            root.add(topActions)
            root.add(Box.createVerticalGlue())

            // Footer row
            val footer = JPanel(BorderLayout()).apply {
                isOpaque = false
                alignmentX = JPanel.LEFT_ALIGNMENT
                maximumSize = Dimension(Int.MAX_VALUE, 36)
                border = BorderFactory.createEmptyBorder(12, 0, 0, 0)
            }
            footer.add(JLabel("Author: @Shubhjn4357 · Shubhjn4357/kiradrop").apply {
                foreground = MUTED
                font = Font("SansSerif", Font.PLAIN, 11)
            }, BorderLayout.WEST)

            val quitBtn = createButton("Quit", Color(0x36, 0x22, 0x20), Color(0xF2, 0x8B, 0x82), Color(0x5E, 0x33, 0x30)) {
                frame.dispose()
                onQuit()
            }
            quitBtn.preferredSize = Dimension(78, 30)
            footer.add(quitBtn, BorderLayout.EAST)
            root.add(footer)

            frame.add(root, BorderLayout.CENTER)

            // System tray support so closing the window keeps kiraDrop receiving files cleanly
            val trayInstalled = installSystemTray(
                frame = frame,
                appIcon = appIcon,
                localUrl = localUrl,
                shareDir = shareDir,
                onQuit = onQuit,
            )
            if (!trayInstalled) {
                frame.defaultCloseOperation = WindowConstants.EXIT_ON_CLOSE
            } else {
                frame.addWindowListener(object : WindowAdapter() {
                    override fun windowClosing(e: WindowEvent?) {
                        frame.isVisible = false
                    }
                })
            }

            frame.isVisible = true
        }
        return true
    }

    private fun installSystemTray(
        frame: JFrame,
        appIcon: Image?,
        localUrl: String,
        shareDir: File,
        onQuit: () -> Unit,
    ): Boolean {
        if (!SystemTray.isSupported()) return false
        return runCatching {
            val tray = SystemTray.getSystemTray()
            val iconImg = appIcon ?: createFallbackIcon()
            val menu = PopupMenu().apply {
                add(MenuItem("Show kiraDrop Window").apply {
                    addActionListener {
                        SwingUtilities.invokeLater {
                            frame.isVisible = true
                            frame.extendedState = JFrame.NORMAL
                            frame.toFront()
                        }
                    }
                })
                add(MenuItem("Open Web Dashboard").apply {
                    addActionListener { openUrl(localUrl) }
                })
                add(MenuItem("Open Received Folder").apply {
                    addActionListener {
                        runCatching {
                            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                                Desktop.getDesktop().open(shareDir)
                            }
                        }
                    }
                })
                addSeparator()
                add(MenuItem("Quit kiraDrop").apply {
                    addActionListener {
                        frame.dispose()
                        onQuit()
                    }
                })
            }
            val trayIcon = TrayIcon(iconImg, "kiraDrop Desktop", menu).apply {
                isImageAutoSize = true
                addActionListener {
                    SwingUtilities.invokeLater {
                        frame.isVisible = true
                        frame.extendedState = JFrame.NORMAL
                        frame.toFront()
                    }
                }
            }
            tray.add(trayIcon)
            true
        }.getOrDefault(false)
    }

    private fun openUrl(url: String) {
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
            }
        }
    }

    private fun infoRow(label: String, value: String, highlight: Boolean = false): JPanel =
        JPanel(BorderLayout(8, 2)).apply {
            isOpaque = false
            maximumSize = Dimension(Int.MAX_VALUE, 36)
            add(JLabel(label).apply {
                foreground = MUTED
                font = Font("SansSerif", Font.BOLD, 11)
            }, BorderLayout.NORTH)
            add(JLabel(value).apply {
                foreground = if (highlight) ACCENT else TEXT
                font = Font("Monospaced", Font.PLAIN, 12)
            }, BorderLayout.CENTER)
        }

    private fun createButton(
        label: String,
        bg: Color,
        fg: Color,
        borderColor: Color? = null,
        onClick: () -> Unit,
    ): JButton = JButton(label).apply {
        isFocusPainted = false
        isContentAreaFilled = false
        isOpaque = false
        foreground = fg
        background = bg
        font = Font("SansSerif", Font.BOLD, 12)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        preferredSize = Dimension(preferredSize.width.coerceAtLeast(116), 36)
        border = BorderFactory.createEmptyBorder(7, 14, 7, 14)
        setUI(object : javax.swing.plaf.basic.BasicButtonUI() {
            override fun paint(g: Graphics, c: javax.swing.JComponent) {
                val g2 = g.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                val shape = RoundRectangle2D.Float(0.5f, 0.5f, c.width - 1f, c.height - 1f, c.height.toFloat(), c.height.toFloat())
                g2.color = if (model.isPressed) bg.darker() else if (model.isRollover) bg.brighter() else bg
                g2.fill(shape)
                if (borderColor != null) {
                    g2.color = borderColor
                    g2.draw(shape)
                }
                g2.dispose()
                super.paint(g, c)
            }
        })
        addActionListener { onClick() }
    }

    private fun loadAppIcon(): Image? {
        val stream = DesktopAppWindow::class.java.classLoader.getResourceAsStream("kiradrop.png")
        if (stream != null) {
            return runCatching { stream.use { ImageIO.read(it) } }.getOrNull()
        }
        val candidates = listOf(File("packaging/kiradrop.png"), File("cross-platform/packaging/kiradrop.png"))
        val file = candidates.firstOrNull { it.isFile } ?: return createFallbackIcon()
        return runCatching { ImageIO.read(file) }.getOrNull() ?: createFallbackIcon()
    }

    private fun createFallbackIcon(): Image {
        val img = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(0x22, 0x1B, 0x11)
        g.fillRoundRect(0, 0, 64, 64, 18, 18)
        g.color = ACCENT
        g.fillOval(18, 22, 28, 28)
        g.fillPolygon(intArrayOf(32, 20, 44), intArrayOf(10, 30, 30), 3)
        g.dispose()
        return img
    }

    private class RoundedPanel(
        private val fill: Color,
        private val arc: Int,
        private val stroke: Color? = null,
    ) : JPanel() {
        init { isOpaque = false }
        override fun paintComponent(g: Graphics) {
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val r = RoundRectangle2D.Float(0.5f, 0.5f, width - 1f, height - 1f, arc.toFloat(), arc.toFloat())
            g2.color = fill
            g2.fill(r)
            if (stroke != null) {
                g2.color = stroke
                g2.draw(r)
            }
            g2.dispose()
            super.paintComponent(g)
        }
    }
}
