package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.InsertObjectKind

/** Insert picker backing the toolbar's picture/object button (WF-I5, I15–I24). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsertObjectSheet(
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onInsertObject: (InsertObjectKind) -> Unit,
    onPictureFormat: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("Insert", style = MaterialTheme.typography.titleMedium)
            SheetAction(Icons.Default.PhotoLibrary, "Image from gallery", onPickImage)
            SheetAction(Icons.Default.CameraAlt, "Take photo", onTakePhoto)
            if (onPictureFormat != null) {
                SheetAction(Icons.Default.Image, "Picture format", onPictureFormat)
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text("Shapes", style = MaterialTheme.typography.titleSmall)
            listOf(
                InsertObjectKind.SHAPE_RECTANGLE to "Rectangle",
                InsertObjectKind.SHAPE_ELLIPSE to "Ellipse",
                InsertObjectKind.SHAPE_LINE to "Line",
                InsertObjectKind.SHAPE_ARROW to "Arrow",
                InsertObjectKind.SHAPE_FREEFORM to "Freeform"
            ).forEach { (kind, label) ->
                SheetAction(null, label) { onInsertObject(kind) }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text("Objects", style = MaterialTheme.typography.titleSmall)
            listOf(
                InsertObjectKind.TEXT_BOX to "Text box",
                InsertObjectKind.WORD_ART to "WordArt",
                InsertObjectKind.CHART to "Chart",
                InsertObjectKind.SMART_ART to "SmartArt diagram",
                InsertObjectKind.ICON to "Icon",
                InsertObjectKind.EQUATION to "Equation",
                InsertObjectKind.MEDIA to "Audio / video"
            ).forEach { (kind, label) ->
                SheetAction(null, label) { onInsertObject(kind) }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector?, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
