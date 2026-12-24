package com.example.core.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared cooperative controller allowing in-app buttons and the foreground service
 * notification to pause, resume, or cancel active transfers cleanly.
 */
object TransferController {
    private val globalPaused = AtomicBoolean(false)
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()

    private val _isGloballyPaused = MutableStateFlow(false)
    val isGloballyPaused: StateFlow<Boolean> = _isGloballyPaused.asStateFlow()

    fun resetForNewTransfer(transferId: String) {
        cancelledIds.remove(transferId)
        pausedIds.remove(transferId)
    }

    fun isPaused(transferId: String): Boolean = globalPaused.get() || pausedIds.contains(transferId)
    fun isCancelled(transferId: String): Boolean = cancelledIds.contains(transferId)

    fun togglePause(transferId: String): Boolean {
        return if (pausedIds.contains(transferId)) {
            pausedIds.remove(transferId)
            false
        } else {
            pausedIds.add(transferId)
            true
        }
    }

    fun pauseAll() {
        globalPaused.set(true)
        _isGloballyPaused.value = true
    }

    fun resumeAll() {
        globalPaused.set(false)
        pausedIds.clear()
        _isGloballyPaused.value = false
    }

    fun cancel(transferId: String) {
        cancelledIds.add(transferId)
        pausedIds.remove(transferId)
    }

    @Volatile
    var onCancelAllCallback: (() -> Unit)? = null

    fun cancelAll() {
        globalPaused.set(false)
        _isGloballyPaused.value = false
        pausedIds.clear()
        onCancelAllCallback?.invoke()
    }

    fun awaitIfPausedBlocking(transferId: String) {
        while (isPaused(transferId) && !isCancelled(transferId)) {
            try {
                Thread.sleep(150L)
            } catch (_: InterruptedException) {
                return
            }
        }
    }
}

/**
 * Lightweight bridge synchronizing the Quick Settings tile with FluxDropViewModel's server state.
 */
object ReceiveModeBus {
    private val _receiveActive = MutableStateFlow(true)
    val receiveActive: StateFlow<Boolean> = _receiveActive.asStateFlow()

    @Volatile
    var onToggleRequested: ((Boolean) -> Unit)? = null

    fun publishState(active: Boolean) {
        _receiveActive.value = active
    }

    fun requestToggle(active: Boolean) {
        _receiveActive.value = active
        onToggleRequested?.invoke(active)
    }
}
