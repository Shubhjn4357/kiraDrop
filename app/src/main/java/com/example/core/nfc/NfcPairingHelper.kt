package com.example.core.nfc

import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Build

/**
 * Zero-dependency offline NFC helper for reading and writing `kiradrop://pair` NDEF URI tags.
 */
object NfcPairingHelper {

    fun isAvailable(context: Context): Boolean =
        runCatching { NfcAdapter.getDefaultAdapter(context) != null }.getOrDefault(false)

    fun isEnabled(context: Context): Boolean =
        runCatching { NfcAdapter.getDefaultAdapter(context)?.isEnabled == true }.getOrDefault(false)

    fun extractPairingLink(intent: Intent): String? {
        intent.dataString?.takeIf { it.startsWith("kiradrop://pair", ignoreCase = true) }?.let { return it }
        if (intent.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return null
        val messages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, android.os.Parcelable::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        } ?: return null
        messages.filterIsInstance<NdefMessage>().forEach { msg ->
            extractUriFromMessage(msg)?.let { return it }
        }
        return null
    }

    fun readPairingTag(tag: Tag): String? = runCatching {
        val ndef = Ndef.get(tag) ?: return@runCatching null
        val msg = ndef.cachedNdefMessage ?: run {
            ndef.connect()
            try { ndef.ndefMessage } finally { runCatching { ndef.close() } }
        }
        msg?.let(::extractUriFromMessage)
    }.getOrNull()

    fun writePairingTag(tag: Tag, pairingUri: String): Result<Unit> = runCatching {
        val record = NdefRecord.createUri(pairingUri)
        val message = NdefMessage(arrayOf(record))
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            ndef.connect()
            try {
                check(ndef.isWritable) { "This NFC tag is read-only" }
                check(ndef.maxSize >= message.byteArrayLength) { "NFC tag storage is too small" }
                ndef.writeNdefMessage(message)
            } finally {
                runCatching { ndef.close() }
            }
        } else {
            val formatable = NdefFormatable.get(tag) ?: error("Tag does not support NDEF format")
            formatable.connect()
            try {
                formatable.format(message)
            } finally {
                runCatching { formatable.close() }
            }
        }
    }

    private fun extractUriFromMessage(msg: NdefMessage): String? {
        msg.records.forEach { rec ->
            val uriStr = rec.toUri()?.toString()
            if (!uriStr.isNullOrBlank() && uriStr.startsWith("kiradrop://pair", ignoreCase = true)) {
                return uriStr
            }
        }
        return null
    }
}
