package com.tosin.docprocessor.ui.editor.input

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.InputType
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.view.KeyEvent
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.content.Context.INPUT_METHOD_SERVICE
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
import kotlin.math.ceil

/**
 * Native document text-input surface.
 *
 * This class is an isolated integration seam. It owns Android IME/editor
 * behavior while domain text, selection and layout remain outside Android
 * framework types.
 */
class DocumentEditingView(context: Context) : View(context) {

    interface Host {
        fun onActivated() = Unit
        fun onFocusChanged(hasFocus: Boolean) = Unit
        fun requestFocusWhenAttached(): Boolean = false
        fun onFocusRequested() = Unit
        fun textBeforeCaret(limit: Int): CharSequence
        fun textAfterCaret(limit: Int): CharSequence
        fun selectedText(): CharSequence
        fun commitText(text: CharSequence, newCursor: Int)
        fun setComposingText(text: CharSequence, newCursor: Int)
        fun setComposingRegion(start: Int, end: Int)
        fun deleteBeforeCaret(length: Int)
        fun deleteAfterCaret(length: Int)
        fun enterKey()
        fun setSelection(start: Int, end: Int)
        fun moveSelectionRelative(dx: Int, dy: Int)
        fun extendSelectionRelative(dx: Int, dy: Int) = moveSelectionRelative(dx, dy)
        fun selectAll() = Unit
        fun moveToLineBoundary(forward: Boolean) = Unit
        fun onDoubleTap(offset: Int) = setSelection(offset, offset)
        fun onLongPress(offset: Int) = setSelection(offset, offset)
        fun finishComposition()

        /** Dispatches a mapped hardware-key action; return true when consumed. */
        fun onKeyAction(action: DocumentKeyAction): Boolean = false
    }

    var host: Host? = null
    var displayText: CharSequence = ""
        set(value) {
            // The Compose wrapper re-applies state on every recomposition;
            // skipping identical text keeps measure/invalidate churn down.
            if (field.toString() == value.toString()) return
            field = value
            updateAccessibilityDescription()
            invalidate()
            requestLayout()
        }

    var selectionStart: Int = 0
        set(value) {
            if (field == value) return
            field = value
            updateAccessibilityDescription()
            invalidate()
        }

    var selectionEnd: Int = 0
        set(value) {
            if (field == value) return
            field = value
            updateAccessibilityDescription()
            invalidate()
        }

    var textSizePx: Float = 16f * resources.displayMetrics.density
        set(value) {
            field = value
            textPaint.textSize = value
            invalidate()
            requestLayout()
        }
    var textColor: Int = 0xFF202124.toInt()
        set(value) {
            field = value
            textPaint.color = value
            invalidate()
        }

    /** Optional label for surfaces whose painted text is not the full content. */
    var accessibilityLabel: String? = null
        set(value) {
            field = value
            updateAccessibilityDescription()
        }

    /**
     * When present, caret/selection painting is driven by authoritative layout
     * geometry instead of the local flat-text offsets.
     */
    var selectionOverlaySource: NativeSelectionOverlaySource? = null
        set(value) {
            field = value
            invalidate()
        }

    /**
     * Whether this surface is the element currently being edited. Mobile and
     * print layouts stack one invisible host per block, so the collapsed caret
     * must only paint for the active host — otherwise every block shows a
     * phantom caret at its end-of-text offset.
     */
    var isActiveEditing: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /**
     * When false, an external overlay owns selection/caret paint (the mobile
     * selection registry or the print canvas draws glyph-aligned geometry
     * from the real layout). This view still owns the IME session, touch
     * hit-testing and accessibility; only its approximate flat-layout
     * selection/caret drawing is skipped.
     */
    var paintsOwnSelection: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = textSizePx
        color = textColor
    }
    private val caretPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A73E8.toInt()
        strokeWidth = resources.displayMetrics.density * 1.5f
        style = Paint.Style.FILL
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x553F83F8
        style = Paint.Style.FILL
    }
    private val horizontalInset = 0f
    private val verticalInset = 3f * resources.displayMetrics.density
    private var touchAnchor: Int? = null
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var touchMoved = false
    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                host?.onDoubleTap(offsetForTouch(e.x, e.y))
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                host?.onLongPress(offsetForTouch(e.x, e.y))
            }
        }
    )

    private fun updateAccessibilityDescription() {
        contentDescription = accessibilityLabel ?: DocumentAccessibilityPolicy.surfaceDescription(
            text = displayText.toString(),
            selectionStart = selectionStart,
            selectionEnd = selectionEnd
        )
    }

    /**
     * Exposes the native surface as an editable text node so TalkBack can read
     * the paragraph, announce the caret/selection and drive character/line
     * movement (P5-T08). The host remains the owner of every model mutation.
     */
    private val editingAccessibilityDelegate = object : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(
            host: View,
            info: AccessibilityNodeInfoCompat
        ) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = android.widget.EditText::class.java.name
            info.text = displayText
            info.isEditable = true
            info.isFocusable = true
            info.isClickable = true
            info.contentDescription = contentDescription
            info.setTextSelection(
                selectionStart.coerceIn(0, displayText.length),
                selectionEnd.coerceIn(0, displayText.length)
            )
            info.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            info.addAction(AccessibilityNodeInfoCompat.ACTION_FOCUS)
            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_SELECTION)
            info.addAction(
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_NEXT_AT_MOVEMENT_GRANULARITY
            )
            info.addAction(
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY
            )
        }

        override fun performAccessibilityAction(
            view: View,
            action: Int,
            args: android.os.Bundle?
        ): Boolean {
            when (action) {
                AccessibilityNodeInfoCompat.ACTION_CLICK,
                AccessibilityNodeInfoCompat.ACTION_FOCUS -> {
                    requestFocus()
                    host?.onActivated()
                    return true
                }

                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_SELECTION.id -> {
                    val start = args?.getInt(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,
                        selectionStart
                    ) ?: selectionStart
                    val end = args?.getInt(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,
                        selectionEnd
                    ) ?: selectionEnd
                    val activeHost = host
                    if (activeHost != null) {
                        activeHost.setSelection(start, end)
                        // The host echoes authoritative offsets back through the
                        // setters; mirror immediately for instant TalkBack output.
                        selectionStart = start
                        selectionEnd = end
                    }
                    return true
                }

                AccessibilityNodeInfoCompat.ACTION_NEXT_AT_MOVEMENT_GRANULARITY,
                AccessibilityNodeInfoCompat.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY -> {
                    val forward =
                        action == AccessibilityNodeInfoCompat.ACTION_NEXT_AT_MOVEMENT_GRANULARITY
                    val granularity = args?.getInt(
                        AccessibilityNodeInfoCompat.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT,
                        AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_CHARACTER
                    ) ?: AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_CHARACTER
                    moveByGranularity(forward, granularity)
                    return true
                }
            }
            return super.performAccessibilityAction(view, action, args)
        }
    }

    private fun moveByGranularity(forward: Boolean, granularity: Int) {
        val sign = if (forward) 1 else -1
        when (granularity) {
            AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_LINE ->
                host?.moveSelectionRelative(0, sign)

            AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_PAGE ->
                host?.moveSelectionRelative(0, sign * 10)

            AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_PARAGRAPH,
            AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_CHARACTER,
            AccessibilityNodeInfoCompat.MOVEMENT_GRANULARITY_WORD -> {
                // The native host exposes character stepping; paragraph/word
                // granularity falls back to character movement rather than
                // leaving TalkBack without an action.
                host?.moveSelectionRelative(sign, 0)
            }
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        ViewCompat.setImportantForAccessibility(
            this,
            ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_YES
        )
        ViewCompat.setAccessibilityDelegate(this, editingAccessibilityDelegate)
        updateAccessibilityDescription()
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = textLayout((width - horizontalInset * 2).toInt().coerceAtLeast(1))
        canvas.save()
        canvas.translate(horizontalInset, verticalInset)
        if (paintsOwnSelection) {
            val overlay = selectionOverlaySource?.overlay()
            if (overlay != null) {
                overlay.selectionRects.forEach { rect ->
                    canvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, selectionPaint)
                }
                overlay.caretRect?.let { rect ->
                    val x = (rect.left + rect.right) / 2f
                    val top = rect.top
                    val bottom = if (rect.bottom > rect.top) rect.bottom else rect.top + textPaint.textSize
                    canvas.drawRect(
                        x - caretPaint.strokeWidth / 2f,
                        top,
                        x + caretPaint.strokeWidth / 2f,
                        bottom,
                        caretPaint
                    )
                }
            } else {
                val start = selectionStart.coerceIn(0, displayText.length)
                val end = selectionEnd.coerceIn(0, displayText.length)
                if (start != end) {
                    val firstLine = layout.getLineForOffset(minOf(start, end))
                    val lastLine = layout.getLineForOffset(maxOf(start, end))
                    for (line in firstLine..lastLine) {
                        val lineStart = maxOf(minOf(start, end), layout.getLineStart(line))
                        val lineEnd = minOf(maxOf(start, end), layout.getLineEnd(line))
                        val left = layout.getPrimaryHorizontal(lineStart)
                        val right = layout.getPrimaryHorizontal(lineEnd)
                        canvas.drawRect(
                            minOf(left, right),
                            layout.getLineTop(line).toFloat(),
                            maxOf(left, right).coerceAtLeast(left + 2f),
                            layout.getLineBottom(line).toFloat(),
                            selectionPaint
                        )
                    }
                }
                if (start == end && isActiveEditing) {
                    val line = layout.getLineForOffset(start)
                    val caretX = layout.getPrimaryHorizontal(start)
                    canvas.drawRect(
                        caretX - caretPaint.strokeWidth / 2f,
                        layout.getLineTop(line).toFloat(),
                        caretX + caretPaint.strokeWidth / 2f,
                        layout.getLineBottom(line).toFloat(),
                        caretPaint
                    )
                }
            }
        }
        layout.draw(canvas)
        canvas.restore()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val contentWidth = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED -> ceil(textPaint.measureText(displayText.toString())).toInt()
            else -> (MeasureSpec.getSize(widthMeasureSpec) - horizontalInset * 2).toInt().coerceAtLeast(1)
        }
        val desiredHeight = (textLayout(contentWidth).height + verticalInset * 2).toInt()
        val measuredHeight = resolveSize(desiredHeight, heightMeasureSpec)
        val measuredWidth = resolveSize(
            contentWidth + (horizontalInset * 2).toInt(),
            widthMeasureSpec
        )
        setMeasuredDimension(measuredWidth, measuredHeight)
    }

    private fun textLayout(availableWidth: Int): StaticLayout =
        StaticLayout.Builder.obtain(
            displayText,
            0,
            displayText.length,
            textPaint,
            (availableWidth - horizontalInset * 2).toInt().coerceAtLeast(1)
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                host?.onActivated()
                requestFocus()
                touchAnchor = offsetForTouch(event.x, event.y)
                touchStartX = event.x
                touchStartY = event.y
                touchMoved = false
                return true
            }

            android.view.MotionEvent.ACTION_MOVE -> {
                val anchor = touchAnchor ?: return true
                val slop = 8f * resources.displayMetrics.density
                if (!touchMoved &&
                    (kotlin.math.abs(event.x - touchStartX) > slop ||
                            kotlin.math.abs(event.y - touchStartY) > slop)
                ) touchMoved = true
                if (touchMoved) host?.setSelection(anchor, offsetForTouch(event.x, event.y))
                return true
            }

            android.view.MotionEvent.ACTION_UP -> {
                if (!touchMoved) {
                    val offset = offsetForTouch(event.x, event.y)
                    host?.setSelection(offset, offset)
                }
                touchAnchor = null
                (context.getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager)
                    ?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                return true
            }

            android.view.MotionEvent.ACTION_CANCEL -> {
                touchAnchor = null
                touchMoved = false
                return true
            }
        }
        return true
    }

    private fun offsetForTouch(x: Float, y: Float): Int {
        val layout = textLayout((width - horizontalInset * 2).toInt().coerceAtLeast(1))
        val line = layout.getLineForVertical((y - verticalInset).toInt().coerceAtLeast(0))
        return layout.getOffsetForHorizontal(line, x - horizontalInset)
            .coerceIn(0, displayText.length)
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE
        outAttrs.initialSelStart = selectionStart
        outAttrs.initialSelEnd = selectionEnd
        return DocumentInputConnection(this)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val action = DocumentKeyController.mapKeyDown(
            keyCode = keyCode,
            isShiftPressed = event.isShiftPressed,
            isCtrlPressed = event.isCtrlPressed,
            isMetaPressed = event.isMetaPressed
        )
        if (action != null && host?.onKeyAction(action) == true) return true

        if (event.isCtrlPressed) {
            when (keyCode) {
                KeyEvent.KEYCODE_A -> {
                    host?.selectAll()
                    return true
                }

                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    host?.moveSelectionRelative(-1, 0)
                    return true
                }

                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    host?.moveSelectionRelative(1, 0)
                    return true
                }
            }
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val dx = if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1
                else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else 0
                val dy = if (keyCode == KeyEvent.KEYCODE_DPAD_UP) -1
                else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) 1 else 0
                if (event.isShiftPressed) host?.extendSelectionRelative(dx, dy)
                else host?.moveSelectionRelative(dx, dy)
                true
            }

            KeyEvent.KEYCODE_MOVE_HOME,
            KeyEvent.KEYCODE_MOVE_END -> {
                if (event.isShiftPressed) host?.extendSelectionRelative(
                    if (keyCode == KeyEvent.KEYCODE_MOVE_HOME) -1 else 1,
                    0
                ) else host?.moveToLineBoundary(keyCode == KeyEvent.KEYCODE_MOVE_END)
                true
            }

            KeyEvent.KEYCODE_DEL -> {
                host?.deleteBeforeCaret(1)
                true
            }

            KeyEvent.KEYCODE_FORWARD_DEL -> {
                host?.deleteAfterCaret(1)
                true
            }

            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                host?.enterKey()
                true
            }

            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onFocusChanged(
        gainFocus: Boolean,
        direction: Int,
        previouslyFocusedRect: android.graphics.Rect?
    ) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        host?.onFocusChanged(gainFocus)
        if (gainFocus) {
            ViewCompat.requestApplyInsets(this)
        }
    }

    private class DocumentInputConnection(
        private val view: DocumentEditingView
    ) : BaseInputConnection(view, true) {

        override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
            view.host?.commitText(text, newCursorPosition)
            return true
        }

        override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
            view.host?.setComposingText(text, newCursorPosition)
            return true
        }

        override fun setComposingRegion(start: Int, end: Int): Boolean {
            view.host?.setComposingRegion(start, end)
            return true
        }

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence =
            view.host?.textBeforeCaret(n) ?: ""

        override fun getTextAfterCursor(n: Int, flags: Int): CharSequence =
            view.host?.textAfterCaret(n) ?: ""

        override fun getSelectedText(flags: Int): CharSequence =
            view.host?.selectedText() ?: ""

        override fun setSelection(start: Int, end: Int): Boolean {
            view.host?.setSelection(start, end)
            view.selectionStart = start
            view.selectionEnd = end
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            if (beforeLength > 0) view.host?.deleteBeforeCaret(beforeLength)
            if (afterLength > 0) view.host?.deleteAfterCaret(afterLength)
            return true
        }

        override fun finishComposingText(): Boolean {
            view.host?.finishComposition()
            return super.finishComposingText()
        }

        override fun performContextMenuAction(id: Int): Boolean =
            super.performContextMenuAction(id)
    }
}
