package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.formatting.ListLevelTemplate
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import java.util.UUID

/** Editor for a user-defined multilevel list template. */
@Composable
internal fun CustomListEditor(
    name: String,
    onNameChange: (String) -> Unit,
    isLegal: Boolean,
    onToggleLegal: () -> Unit,
    levelCount: Int,
    level: Int,
    onLevelCountChange: (Int) -> Unit,
    onLevelChange: (Int) -> Unit,
    formats: List<ListNumberFormat>,
    onFormatChange: (Int, ListNumberFormat) -> Unit,
    levelTexts: List<String>,
    onLevelTextChange: (Int, String) -> Unit,
    bullets: List<String>,
    onBulletChange: (Int, String) -> Unit,
    starts: List<String>,
    onStartChange: (Int, String) -> Unit,
    onApplyTemplate: (ListTemplate) -> Unit
) {
    ListSectionLabel("Custom multilevel template")
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.weight(2f)
        )
        TextButton(onClick = onToggleLegal) {
            Text(if (isLegal) "Legal on" else "Legal off")
        }
    }
    ButtonRow {
        OptionButton("− Levels", false) {
            val next = (levelCount - 1).coerceIn(1, ListTemplate.MAX_LEVELS)
            onLevelCountChange(next)
            onLevelChange(level.coerceAtMost(next - 1))
        }
        Text(
            text = "$levelCount levels",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        OptionButton("+ Levels", false) {
            onLevelCountChange((levelCount + 1).coerceIn(1, ListTemplate.MAX_LEVELS))
        }
        OptionButton("Level ${level + 1}", true) {
            onLevelChange((level + 1) % levelCount)
        }
    }
    ButtonRow {
        OptionButton(formatLabel(formats[level]), false) {
            onFormatChange(level, nextCustomFormat(formats[level]))
        }
        OutlinedTextField(
            value = levelTexts[level],
            onValueChange = { onLevelTextChange(level, it) },
            label = { Text("Level text") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
    ButtonRow {
        OutlinedTextField(
            value = bullets[level],
            onValueChange = { onBulletChange(level, it.take(2)) },
            label = { Text("Bullet") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = starts[level],
            onValueChange = { onStartChange(level, it.filter(Char::isDigit).take(4)) },
            label = { Text("Start") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = {
            onApplyTemplate(
                ListTemplate(
                    id = "custom:${UUID.randomUUID()}",
                    name = name.ifBlank { "Custom list" },
                    isLegal = isLegal,
                    levels = (0 until levelCount).map { index ->
                        ListLevelTemplate(
                            level = index,
                            format = formats[index],
                            levelText = levelTexts[index].ifBlank { null },
                            bulletChar = bullets[index].ifBlank { null },
                            start = starts[index].toIntOrNull()?.coerceAtLeast(1) ?: 1
                        )
                    }
                )
            )
        }) {
            Text("Apply custom")
        }
    }
}
