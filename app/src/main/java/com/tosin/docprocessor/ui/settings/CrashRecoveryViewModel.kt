package com.tosin.docprocessor.ui.settings

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * One-time "recovered from a crash" prompt state (WF-U14).
 *
 * The marker is a fatal report timestamp, so a later crash can show the prompt
 * again without ever replaying an already acknowledged one.
 */
@HiltViewModel
class CrashRecoveryViewModel @Inject constructor(
    private val preferences: SharedPreferences,
    crashReporter: CrashReporter
) : ViewModel() {

    private val _showPrompt = MutableStateFlow(false)
    val showPrompt: StateFlow<Boolean> = _showPrompt.asStateFlow()

    private var latestFatalTimestamp = 0L

    init {
        val latestFatal = runCatching { crashReporter.reports() }
            .getOrDefault(emptyList())
            .filter { it.kind == DiagnosticEvent.Kind.FATAL }
            .maxByOrNull { it.timestamp }
        if (latestFatal != null) {
            latestFatalTimestamp = latestFatal.timestamp
            val acknowledged = runCatching {
                preferences.getLong(KEY_ACKNOWLEDGED_FATAL, 0L)
            }.getOrDefault(0L)
            _showPrompt.value = latestFatalTimestamp > acknowledged
        }
    }

    fun dismiss() {
        if (_showPrompt.value && latestFatalTimestamp > 0L) {
            viewModelScope.launch {
                runCatching {
                    preferences.edit()
                        .putLong(KEY_ACKNOWLEDGED_FATAL, latestFatalTimestamp)
                        .apply()
                }
            }
        }
        _showPrompt.value = false
    }

    private companion object {
        const val KEY_ACKNOWLEDGED_FATAL = "acknowledged_fatal_timestamp"
    }
}
