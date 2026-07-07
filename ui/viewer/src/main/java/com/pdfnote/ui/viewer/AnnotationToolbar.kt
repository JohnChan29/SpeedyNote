package com.pdfnote.ui.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.pdfnote.annotations.ToolType

@Composable
fun AnnotationToolbar(
    currentTool: ToolType,
    currentColor: Long,
    onToolSelected: (ToolType) -> Unit,
    onColorSelected: (Long) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit
) {
    val colors = listOf(
        0xFF000000, // Black
        0xFFFF0000, // Red
        0xFF2196F3, // Blue
        0xFF4CAF50, // Green
        0xFFFFEB3B, // Yellow
        0xFFFF9800, // Orange
        0xFF9C27B0, // Purple
        0xFFE91E63, // Pink
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tool buttons
            ToolButton(
                icon = Icons.Default.Edit,
                label = "画笔",
                isSelected = currentTool == ToolType.PEN,
                onClick = { onToolSelected(ToolType.PEN) }
            )

            ToolButton(
                icon = Icons.Default.Highlight,
                label = "高亮",
                isSelected = currentTool == ToolType.HIGHLIGHTER,
                onClick = { onToolSelected(ToolType.HIGHLIGHTER) }
            )

            ToolButton(
                icon = Icons.Default.TextFields,
                label = "文本",
                isSelected = currentTool == ToolType.TEXT,
                onClick = { onToolSelected(ToolType.TEXT) }
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Color picker
            colors.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(
                            width = if (currentColor == color) 3.dp else 1.dp,
                            color = if (currentColor == color)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onColorSelected(color) }
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Undo/Redo
            IconButton(onClick = onUndo, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Undo,
                    contentDescription = "撤销",
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(onClick = onRedo, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Redo,
                    contentDescription = "重做",
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Save/Close
            IconButton(onClick = onSave, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "保存",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = { onToolSelected(ToolType.SELECT) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "关闭",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected)
            MaterialTheme.colorScheme.primaryContainer
        else
            Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = if (isSelected)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
