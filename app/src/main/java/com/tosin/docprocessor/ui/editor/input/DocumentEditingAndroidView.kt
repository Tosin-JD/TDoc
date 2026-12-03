package com.tosin.docprocessor.ui.editor.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun DocumentEditingAndroidView(
    host: DocumentEditingView.Host,
    displayText: CharSequence,
    selectionStart: Int,
    selectionEnd: Int,
    requestFocus: Boolean = false,
    isActive: Boolean = false,
    textSizePx: Float = 16f,
    textColor: Int = android.graphics.Color.DKGRAY,
    paintsOwnSelection: Boolean = true,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    val view = remember(context) { DocumentEditingView(context) }

    DisposableEffect(view) {
        view.host = host
        onDispose {
            view.host = null
        }
    }

    AndroidView(
        factory = { view },
        update = { current ->
            current.host = host
            current.displayText = displayText
            current.selectionStart = selectionStart
            current.selectionEnd = selectionEnd
            current.isActiveEditing = isActive
            current.paintsOwnSelection = paintsOwnSelection
            current.textSizePx = textSizePx
            current.textColor = textColor
            current.accessibilityLabel = contentDescription
            if (requestFocus && host.requestFocusWhenAttached() && !current.hasFocus()) {
                current.requestFocus()
                host.onFocusRequested()
            }
        },
        modifier = modifier.heightIn(min = 24.dp)
    )
}
