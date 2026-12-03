package com.tosin.docprocessor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.hilt.navigation.compose.hiltViewModel
import com.tosin.docprocessor.domain.document.IncomingIntentPolicy
import com.tosin.docprocessor.ui.AppRoot
import com.tosin.docprocessor.ui.theme.TDocTheme
import com.tosin.docprocessor.ui.theme.ThemeViewModel
import com.tosin.docprocessor.ui.theme.resolveThemeMode
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /**
     * URIs an external app asked us to open. Held in state (not re-read from
     * `intent`) so `onNewIntent` while the activity is alive still reaches the
     * composable tree; [incomingGeneration] changes on every request so the
     * same URI shared twice still reopens.
     */
    private val incoming = mutableStateOf<IncomingIntentPolicy.Request?>(null)
    private val incomingGeneration = mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incoming.value = incomingRequest(intent)
        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val themeMode by themeViewModel.themeMode.collectAsState()
            val systemInDarkTheme = isSystemInDarkTheme()
            val darkTheme = resolveThemeMode(themeMode, systemInDarkTheme)
            val request = incoming.value
            val generation = incomingGeneration.longValue

            TDocTheme(darkTheme = darkTheme) {
                AppRoot(
                    incomingUri = request?.primaryUri?.let(Uri::parse),
                    incomingGeneration = generation,
                    queuedUris = request?.remainingUris?.map(Uri::parse).orEmpty()
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A warm activity (recents, share-sheet reuse) keeps its composition;
        // updating state is what makes the newly shared document open.
        val request = incomingRequest(intent)
        incoming.value = request
        incomingGeneration.longValue += 1
    }

    /** Maps the intent to URIs via the shared, unit-tested policy. */
    private fun incomingRequest(intent: Intent?): IncomingIntentPolicy.Request? {
        if (intent == null) return null
        val extras = when (intent.action) {
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> streamExtras(intent)
            else -> emptyList()
        }
        return IncomingIntentPolicy.resolve(
            action = intent.action,
            dataString = intent.data?.toString(),
            streamExtras = extras
        ).takeIf { it.isOpenable }
    }

    /** `EXTRA_STREAM` is a single URI for SEND and a list for SEND_MULTIPLE. */
    @Suppress("DEPRECATION")
    private fun streamExtras(intent: Intent): List<String?> {
        val single = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        if (single != null) return listOf(single.toString())
        val many = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        return many?.map { it.toString() } ?: emptyList()
    }
}
