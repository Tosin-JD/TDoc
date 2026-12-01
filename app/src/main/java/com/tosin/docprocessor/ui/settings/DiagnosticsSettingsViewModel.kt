package com.tosin.docprocessor.ui.settings

import androidx.lifecycle.ViewModel
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.exportToText
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * Read-only view of local diagnostic reports (WF-U14).
 *
 * Sharing is deliberately a two-step event: the screen asks for consent, then
 * calls [exportReportsText] and hands the payload to the host's share gateway.
 * There is no remote reporting sink today, so no remote opt-in toggle exists.
 */
@HiltViewModel
class DiagnosticsSettingsViewModel @Inject constructor(
    private val crashReporter: CrashReporter
) : ViewModel() {

    private val _reports = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val reports: StateFlow<List<DiagnosticEvent>> = _reports.asStateFlow()

    init {
        // A bounded local file read; synchronous load keeps first composition deterministic.
        refresh()
    }

    fun refresh() {
        _reports.value = runCatching { crashReporter.reports() }.getOrDefault(emptyList())
    }

    fun clear() {
        runCatching { crashReporter.clear() }
        refresh()
    }

    /** Redacted JSON-lines payload; empty string when no reports/export failed. */
    fun exportReportsText(): String = runCatching { crashReporter.exportToText() }.getOrDefault("")
}
