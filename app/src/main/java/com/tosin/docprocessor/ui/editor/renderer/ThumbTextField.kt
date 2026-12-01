package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import com.tosin.docprocessor.domain.editor.CaretDirection
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * BasicTextField with a large, low caret grip and draggable range endpoints.
 *
 * WF-C11/C13 notes:
 *  - Compose's own selection handles and floating toolbar are suppressed
 *    ([LocalTextSelectionColors] handle colour is transparent and
 *    [LocalTextToolbar] is a no-op) so [ThumbTextField]'s thumb-friendly
 *    handles and the app-level [com.tosin.docprocessor.ui.components.SelectionToolbar]
 *    are the only selection UI — no double handles or duplicate menus.
 *  - Long-press word selection, double-tap and the platform magnifier come
 *    free from `BasicTextField`; selections are reported through
 *    [onSelectionChange]/[onValueChange].
 *  - When a handle drag leaves the field vertically, [onHandleDragPosition]
 *    reports the finger position in root coordinates so a parent
 *    `SelectionDragController` can continue the selection into neighbouring
 *    blocks (WF-C13). [onHandleDragEnd] fires on release/cancel.
 */
@Composable
fun ThumbTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = TextStyle.Default,
    cursorColor: Color,
    decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit = { it() },
    showHandles: Boolean = true,
    onSelectionChange: ((TextFieldValue) -> Unit)? = null,
    onEnterKey: ((TextFieldValue) -> Boolean)? = null,
    onBoundaryDelete: ((TextFieldValue, backward: Boolean) -> Boolean)? = null,
    onHandleDragPosition: ((position: Offset, endpoint: Int) -> Unit)? = null,
    onHandleDragEnd: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    onTextLayoutResult: ((TextLayoutResult, Rect) -> Unit)? = null,
    onNavigationKey: ((TextFieldValue, CaretDirection) -> Boolean)? = null,
    onSelectAll: (() -> Unit)? = null,
    selectionBackgroundOverride: Color? = null,
    caretColorOverride: Color? = null
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var fieldSize by remember { mutableStateOf(Offset.Zero) }
    var textBounds by remember { mutableStateOf(Rect.Zero) }
    var focused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val handleSizeDp = 72.dp
    val handleSize = with(density) { handleSizeDp.toPx() }
    val start = value.selection.min
    val end = value.selection.max
    val collapsed = start == end

    // Hide Compose's drag handles (ours replace them) and the platform
    // floating toolbar (the app-level SelectionToolbar replaces it).
    val platformSelectionColors = LocalTextSelectionColors.current
    val selectionColors = if (showHandles) {
        TextSelectionColors(
            handleColor = Color.Transparent,
            backgroundColor = selectionBackgroundOverride
                ?: platformSelectionColors.backgroundColor
        )
    } else {
        platformSelectionColors
    }

    Box(
        modifier = modifier
    ) {
        CompositionLocalProvider(
            LocalTextSelectionColors provides selectionColors,
            LocalTextToolbar provides NoOpTextToolbar
        ) {
            BasicTextField(
                value = value,
                onValueChange = {
                    // Report selection-only changes (caret moves, handle drags,
                    // select-all) through onSelectionChange; text/composition
                    // edits are committed via onValueChange instead so pending
                    // caret formatting is consumed by the edit, not cleared
                    // before it (TODO6).
                    val selectionOnly = it.annotatedString == value.annotatedString &&
                            it.composition == value.composition
                    if (selectionOnly) onSelectionChange?.invoke(it)
                    onValueChange(it)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionLeft ->
                                onNavigationKey?.invoke(value, CaretDirection.LEFT) == true

                            Key.DirectionRight ->
                                onNavigationKey?.invoke(value, CaretDirection.RIGHT) == true

                            Key.DirectionUp ->
                                onNavigationKey?.invoke(value, CaretDirection.UP) == true

                            Key.DirectionDown ->
                                onNavigationKey?.invoke(value, CaretDirection.DOWN) == true

                            Key.Enter -> {
                                if (event.isShiftPressed) false else onEnterKey?.invoke(value) == true
                            }

                            Key.Backspace -> {
                                value.selection.collapsed &&
                                        onBoundaryDelete?.invoke(value, true) == true
                            }

                            Key.Delete -> {
                                value.selection.collapsed &&
                                        onBoundaryDelete?.invoke(value, false) == true
                            }

                            Key.A -> {
                                val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
                                if (ctrlOrMeta && onSelectAll != null) {
                                    onSelectAll()
                                    true
                                } else {
                                    false
                                }
                            }

                            else -> false
                        }
                    }
                    .onGloballyPositioned {
                        textBounds = it.boundsInRoot()
                        layout?.let { current -> onTextLayoutResult?.invoke(current, textBounds) }
                    }
                    .onFocusChanged {
                        focused = it.isFocused
                        onFocusChanged?.invoke(it.isFocused)
                    },
                textStyle = textStyle,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(caretColorOverride ?: cursorColor),
                onTextLayout = {
                    layout = it
                    fieldSize = Offset(it.size.width.toFloat(), it.size.height.toFloat())
                    onTextLayoutResult?.invoke(it, textBounds)
                },
                decorationBox = decorationBox
            )
        }

        val textLayout = layout
        // When a parent SelectionDragController is wired (shared SelectionHandleOverlay),
        // let the shared overlay render the unclipped, thumb-friendly handles.
        if (textLayout != null && focused && showHandles && onHandleDragPosition == null) {
            // The layout result can lag one frame behind `value` while text changes;
            // clamp to the text the layout actually contains, not the field value.
            val maxOffset = minOf(value.text.length, textLayout.layoutInput.text.length)
            val offsets = if (collapsed) listOf(value.selection.end to 0) else listOf(start to -1, end to 1)
            offsets.forEach { (textOffset, endpoint) ->
                val safeOffset = textOffset.coerceIn(0, maxOffset)
                val caret = textLayout.getCursorRect(safeOffset)
                val left = caret.left.coerceIn(0f, fieldSize.x)
                val top = caret.bottom
                val gestureModifier = Modifier
                    .size(handleSizeDp)
                    .pointerInput(value.text, endpoint) {
                        detectDragGestures(
                            onDrag = { change, _ ->
                                change.consume()
                                // Finger position in field coordinates: the
                                // handle origin sits at (left - handleSize/2,
                                // caret.bottom) and the target y is pinned to
                                // the middle of the caret line.
                                val fingerField = Offset(
                                    left - handleSize / 2f + change.position.x,
                                    top + change.position.y
                                )
                                // WF-C13: once the finger leaves the field
                                // vertically, hand the gesture to the
                                // cross-element selection controller instead
                                // of clamping inside this field.
                                val outside = fingerField.y < -handleSize * 0.5f ||
                                        fingerField.y > fieldSize.y + handleSize * 0.5f
                                if (outside && onHandleDragPosition != null) {
                                    onHandleDragPosition(textBounds.topLeft + fingerField, endpoint)
                                } else {
                                    val fieldX = left - handleSize / 2f + change.position.x
                                    val fieldY = top - caret.height / 2f
                                    val target = textLayout.getOffsetForPosition(Offset(fieldX, fieldY))
                                        .coerceIn(0, value.text.length)
                                    val nextSelection = when {
                                        collapsed -> androidx.compose.ui.text.TextRange(target)
                                        endpoint == -1 -> androidx.compose.ui.text.TextRange(target, end)
                                        else -> androidx.compose.ui.text.TextRange(start, target)
                                    }
                                    onValueChange(value.copy(selection = nextSelection))
                                }
                            },
                            onDragEnd = { onHandleDragEnd?.invoke() },
                            onDragCancel = { onHandleDragEnd?.invoke() }
                        )
                    }
                    .semantics {
                        contentDescription =
                            if (collapsed) "Move cursor" else if (endpoint == -1) "Adjust selection start" else "Adjust selection end"
                    }

                Box(
                    modifier = Modifier.offset {
                        IntOffset((left - handleSize / 2f).roundToInt(), top.roundToInt())
                    }.then(gestureModifier),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        Modifier
                            .offset(y = 2.dp)
                            .width(4.dp)
                            .height(20.dp)
                            .background(cursorColor, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
    }
}

/**
 * Suppresses the platform floating text toolbar inside [ThumbTextField]; the
 * app-level selection toolbar provides Copy/Cut/Paste/Select-all instead.
 */
private object NoOpTextToolbar : TextToolbar {
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) = Unit

    override fun hide() = Unit

    override val status: TextToolbarStatus
        get() = TextToolbarStatus.Hidden
}
