package com.example.core.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.TrustedPeerEntity

/**
 * Publishes Favourite peers as Android Direct Share dynamic shortcuts
 * so users can send straight to trusted devices from the system share sheet.
 */
object ShareShortcutHelper {
    const val EXTRA_TARGET_FINGERPRINT = "kiradrop_target_fp"

    fun publishFavouriteShortcuts(context: Context, trustedPeers: List<TrustedPeerEntity>) {
        runCatching {
            val top = trustedPeers.take(4)
            val shortcuts = top.map { peer ->
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("kiradrop://pair?url=http://${peer.lastIp}:${peer.lastPort}&fp=${peer.fingerprint}")
                    putExtra(EXTRA_TARGET_FINGERPRINT, peer.fingerprint)
                }
                ShortcutInfoCompat.Builder(context, "fav_${peer.fingerprint.take(24)}")
                    .setShortLabel(peer.alias.take(18))
                    .setLongLabel("Send to ${peer.alias}")
                    .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                    .setIntent(intent)
                    .setCategories(setOf("com.emptysol.kiradrop.category.DIRECT_SHARE"))
                    .setLongLived(true)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }
}
