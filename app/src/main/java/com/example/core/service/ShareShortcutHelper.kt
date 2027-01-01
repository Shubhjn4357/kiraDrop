package com.example.core.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.data.TrustedPeerEntity

/**
 * Publishes Favourite peers as Android Direct Share dynamic shortcuts
 * with monogram avatar icons so users can send straight to trusted devices.
 */
object ShareShortcutHelper {
    const val EXTRA_TARGET_FINGERPRINT = "kiradrop_target_fp"

    private val AVATAR_COLORS = intArrayOf(
        0xFF7B5A18.toInt(),
        0xFF006A67.toInt(),
        0xFF1A5FB4.toInt(),
        0xFF1B7A46.toInt(),
        0xFF6345A8.toInt(),
    )

    fun publishFavouriteShortcuts(
        context: Context,
        trustedPeers: List<TrustedPeerEntity>,
        useHttps: Boolean = false,
    ) {
        runCatching {
            val scheme = if (useHttps) "https" else "http"
            val top = trustedPeers.take(4)
            val shortcuts = top.mapIndexed { idx, peer ->
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse(
                        "kiradrop://pair?url=${Uri.encode("$scheme://${peer.lastIp}:${peer.lastPort}")}&fp=${Uri.encode(peer.fingerprint)}",
                    )
                    putExtra(EXTRA_TARGET_FINGERPRINT, peer.fingerprint)
                }
                ShortcutInfoCompat.Builder(context, "fav_${peer.fingerprint.take(24)}")
                    .setShortLabel(peer.alias.take(18))
                    .setLongLabel("Send to ${peer.alias}")
                    .setIcon(IconCompat.createWithAdaptiveBitmap(buildMonogramBitmap(peer.alias, idx)))
                    .setIntent(intent)
                    .setCategories(setOf("com.emptysol.kiradrop.category.DIRECT_SHARE"))
                    .setLongLived(true)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }

    private fun buildMonogramBitmap(alias: String, index: Int): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AVATAR_COLORS[index % AVATAR_COLORS.size]
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
        val initials = alias
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "KD" }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFCF8F0.toInt()
            textSize = if (initials.length > 1) 46f else 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(initials, size / 2f, baseline, textPaint)
        return bmp
    }
}
