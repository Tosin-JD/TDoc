package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind

/** Size, position, wrap, anchor, crop and flip controls for pictures. */
@Composable
internal fun PictureGeometryFields(
    draft: PictureFormatDraft,
    onChange: (PictureFormatDraft) -> Unit,
    onReplaceImage: (() -> Unit)?
) {
    EnumDropdown(
        label = "Text wrap",
        values = PictureWrapKind.entries.toList(),
        selected = draft.wrapKind,
        labelFor = { it.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() } },
        onSelect = { onChange(draft.copy(wrapKind = it)) }
    )
    EnumDropdown(
        label = "Anchor",
        values = FrameAnchor.entries.toList(),
        selected = draft.anchor,
        labelFor = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
        onSelect = { onChange(draft.copy(anchor = it)) }
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Width (pt)", draft.width, { onChange(draft.copy(width = it)) }, Modifier.weight(1f))
        NumberField("Height (pt)", draft.height, { onChange(draft.copy(height = it)) }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("X (pt)", draft.positionX, { onChange(draft.copy(positionX = it)) }, Modifier.weight(1f))
        NumberField("Y (pt)", draft.positionY, { onChange(draft.copy(positionY = it)) }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Rotation (°)", draft.rotation, { onChange(draft.copy(rotation = it)) }, Modifier.weight(1f))
        NumberField("Z order", draft.zOrder, { onChange(draft.copy(zOrder = it)) }, Modifier.weight(1f))
    }

    SectionTitle("Crop and flip")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Left %", draft.cropLeft, { onChange(draft.copy(cropLeft = it)) }, Modifier.weight(1f))
        NumberField("Right %", draft.cropRight, { onChange(draft.copy(cropRight = it)) }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Top %", draft.cropTop, { onChange(draft.copy(cropTop = it)) }, Modifier.weight(1f))
        NumberField("Bottom %", draft.cropBottom, { onChange(draft.copy(cropBottom = it)) }, Modifier.weight(1f))
    }
    CheckboxRow("Flip horizontally", draft.flipHorizontal) {
        onChange(draft.copy(flipHorizontal = it))
    }
    CheckboxRow("Flip vertically", draft.flipVertical) {
        onChange(draft.copy(flipVertical = it))
    }

    onReplaceImage?.let {
        TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) {
            Text("Replace image")
        }
    }
}
