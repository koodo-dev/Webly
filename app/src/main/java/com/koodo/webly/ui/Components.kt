package com.koodo.webly.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.koodo.webly.R

val PALETTE: List<Int> = WeblyDesign.sitePalette

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = WeblyDesign.page, end = 20.dp, top = 20.dp, bottom = WeblyDesign.small),
    )
}

@Composable
fun PageHeading(title: Int, subtitle: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.page, vertical = WeblyDesign.tile)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineLarge)
        Text(
            stringResource(subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Small rounded square with a tinted icon (used to lead rows and group titles). */
@Composable
fun IconBubble(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary, size: Int = 36) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.32f).dp)).background(tint.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.55f).dp)) }
}

/** A titled card that groups related settings. */
@Composable
fun SettingsGroup(title: String, icon: ImageVector? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = WeblyDesign.page, vertical = WeblyDesign.small)) {
        Row(Modifier.padding(start = WeblyDesign.chip, end = 4.dp, bottom = WeblyDesign.small), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(WeblyDesign.compactIcon))
                Spacer(Modifier.width(WeblyDesign.small))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = WeblyDesign.shadow,
            modifier = Modifier.fillMaxWidth(),
        ) { Column(Modifier.padding(vertical = WeblyDesign.chip), content = content) }
    }
}

@Composable
fun RowDivider() = HorizontalDivider(Modifier.padding(horizontal = WeblyDesign.tile), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier.clip(WeblyDesign.pill).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    tag: String? = null,
    icon: ImageVector? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { IconBubble(icon); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(WeblyDesign.gap))
        Switch(checked = checked, onCheckedChange = onChange, modifier = if (tag != null) Modifier.testTag(tag) else Modifier)
    }
}

/** A row that shows the current choice and opens a menu with all choices. */
@Composable
fun <T> ChoiceRow(
    title: String,
    value: T,
    options: List<T>,
    label: @Composable (T) -> String,
    icon: ImageVector? = null,
    onChange: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = true }
                .padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) { IconBubble(icon); Spacer(Modifier.width(14.dp)) }
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                label(value),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(WeblyDesign.pill).background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = WeblyDesign.gap, vertical = WeblyDesign.chip),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.align(Alignment.TopEnd)) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(label(o)) }, onClick = { open = false; onChange(o) })
            }
        }
    }
}

@Composable
fun ColorRow(title: String, color: Int, icon: ImageVector? = null, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { IconBubble(icon); Spacer(Modifier.width(14.dp)) }
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Swatch(color, selected = false, size = 30)
    }
    if (open) ColorPickerDialog(title, color, onDismiss = { open = false }) { onChange(it); open = false }
}

@Composable
fun Swatch(color: Int, selected: Boolean, size: Int = 36, onClick: (() -> Unit)? = null) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPalette(selected: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small), verticalArrangement = Arrangement.spacedBy(WeblyDesign.small)) {
        PALETTE.forEach { c -> Swatch(c, selected = c == selected) { onPick(c) } }
    }
}

/** Compact single-row palette (scrolls sideways). */
@Composable
fun ColorPaletteRow(selected: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = WeblyDesign.chip),
        horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small),
    ) {
        PALETTE.forEach { c -> Swatch(c, selected = c == selected, size = 30) { onPick(c) } }
    }
}

@Composable
fun ColorPickerDialog(title: String, initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var current by remember { mutableStateOf(initial) }
    var hex by remember { mutableStateOf(String.format("#%06X", initial and 0xFFFFFF)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                ColorPalette(current) { current = it; hex = String.format("#%06X", it and 0xFFFFFF) }
                Spacer(Modifier.size(WeblyDesign.gap))
                OutlinedTextField(
                    value = hex,
                    onValueChange = { v ->
                        hex = v
                        parseHexColor(v)?.let { current = it }
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.hex_color)) },
                    leadingIcon = { Swatch(current, selected = false, size = 24) },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPick(current) }) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

fun parseHexColor(s: String): Int? {
    val h = s.trim().removePrefix("#")
    if (h.length != 6 && h.length != 8) return null
    val v = h.toLongOrNull(16) ?: return null
    return if (h.length == 6) (0xFF000000 or v).toInt() else v.toInt()
}

@Composable
fun SiteIcon(bitmap: Bitmap?, size: Int, modifier: Modifier = Modifier) {
    if (bitmap != null) {
        Image(
            bitmap.asImageBitmap(), contentDescription = null,
            modifier = modifier.size(size.dp).clip(RoundedCornerShape((size * 0.22f).dp)),
        )
    } else {
        Box(modifier.size(size.dp).clip(RoundedCornerShape((size * 0.22f).dp)).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}
