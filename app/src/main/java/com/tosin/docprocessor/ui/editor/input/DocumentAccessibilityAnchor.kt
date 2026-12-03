package com.tosin.docprocessor.ui.editor.input

import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * P5-T08: mounts a zero-size Android view that publishes a virtual
 * accessibility hierarchy for canvas-painted content.
 *
 * The print surface paints pages on a canvas, so there is no per-block Android
 * view to expose. This anchor becomes the accessibility parent for the whole
 * visible page set: TalkBack reads blocks in order, can activate a block to
 * focus it in the native editing surface, and gets copy/cut/paste plus page
 * navigation actions.
 *
 * The hierarchy is owned by [DocumentAccessibilityDelegate] and built lazily
 * from [actions], so it always reflects the current document revision.
 */
@Composable
fun DocumentAccessibilityAnchor(
    actions: DocumentAccessibilityDelegate.Actions,
    label: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = remember(context) {
        View(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            isFocusable = true
            contentDescription = label
        }
    }
    val delegate = remember(view) {
        DocumentAccessibilityDelegate(view).also { view.accessibilityDelegate = it }
    }
    delegate.actions = actions
    delegate.surfaceLabel = label

    val manager = remember(context) {
        context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    val accessibilityEnabled = manager?.isEnabled == true

    // The label carries page/block counts, so a page change re-announces.
    LaunchedEffect(label, accessibilityEnabled) {
        view.contentDescription = label
        delegate.invalidateHierarchy()
        if (accessibilityEnabled) delegate.announceDocument()
    }
    DisposableEffect(view) {
        onDispose { delegate.actions = null }
    }

    AndroidView(
        factory = { view },
        modifier = modifier.size(1.dp)
    )
}
