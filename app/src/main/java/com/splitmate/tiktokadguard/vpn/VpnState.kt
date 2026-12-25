package com.splitmate.tiktokadguard.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BlockedLogEntry(
    val domain: String,
    val timestamp: String
)

object VpnState {
    private const val MAX_LOGS = 40
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _blockedCount = MutableStateFlow(0L)
    val blockedCount: StateFlow<Long> = _blockedCount.asStateFlow()

    private val _allowedCount = MutableStateFlow(0L)
    val allowedCount: StateFlow<Long> = _allowedCount.asStateFlow()

    private val _recentBlocked = MutableStateFlow<List<BlockedLogEntry>>(emptyList())
    val recentBlocked: StateFlow<List<BlockedLogEntry>> = _recentBlocked.asStateFlow()

    fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    fun recordBlocked(domain: String) {
        _blockedCount.value = _blockedCount.value + 1
        val entry = BlockedLogEntry(
            domain = domain,
            timestamp = timeFormat.format(Date())
        )
        _recentBlocked.value = (listOf(entry) + _recentBlocked.value).take(MAX_LOGS)
    }

    fun recordAllowed() {
        _allowedCount.value = _allowedCount.value + 1
    }

    fun resetStats() {
        _blockedCount.value = 0
        _allowedCount.value = 0
        _recentBlocked.value = emptyList()
    }
}
