@file:OptIn(ExperimentalMaterial3Api::class)

package android.suhareb.teacher.desk.ui

import android.suhareb.teacher.desk.ui.theme.TdColors
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties

data class Opt(val value: String, val label: String = value)

fun List<String>.toOpts(): List<Opt> = map { Opt(it) }

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Read-only field that opens a menu of options (replacement for an HTML <select>). */
@Composable
fun Dropdown(
    label: String,
    value: String,
    options: List<Opt>,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
) {
    var expanded by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.value == value }?.label ?: if (value.isBlank()) placeholder else value
    Box(modifier) {
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(4.dp)).clickable { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (options.isEmpty()) {
                DropdownMenuItem(text = { Text("No options available") }, onClick = { expanded = false }, enabled = false)
            }
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(o.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = { onChange(o.value); expanded = false },
                )
            }
        }
    }
}

/** Text field with a suggestion list (replacement for an <input list="..."> + <datalist>). */
@Composable
fun SuggestField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val filtered = remember(value, suggestions) {
        suggestions.filter { it.isNotBlank() && !it.equals(value, ignoreCase = true) && it.contains(value, ignoreCase = true) }.take(8)
    }
    Box(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
            singleLine = singleLine,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        )
        DropdownMenu(
            expanded = focused && filtered.isNotEmpty(),
            onDismissRequest = { focused = false },
            properties = PopupProperties(focusable = false),
        ) {
            filtered.forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = { onValueChange(s); focused = false })
            }
        }
    }
}

@Composable
fun ConfirmHost(request: ConfirmRequest?, onDismiss: () -> Unit) {
    if (request == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(request.title) },
        text = { Text(request.message) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); request.onConfirm() }) {
                Text(
                    request.confirmLabel,
                    color = if (request.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun AlertHost(message: String?, onDismiss: () -> Unit) {
    if (message == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

@Composable
fun BusyOverlay(message: String?) {
    if (message == null) return
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Card(shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Text(message)
            }
        }
    }
}

/** Dialog wrapper with a title, scrolling body and Cancel / confirm buttons. */
@Composable
fun FormDialog(
    title: String,
    subtitle: String? = null,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium, color = tint)
        }
    }
}

@Composable
fun FilledAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, modifier = modifier, enabled = enabled, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TonalAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick, modifier = modifier, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun DangerAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, modifier = modifier, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
    ) { Text(text) }
}

@Composable
fun HScroll(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

// ------------------------------------------------------------------ chart

class ChartPoint(val label: String, val value: Double, val detail: String)

/**
 * Line chart, 0–100 %. Draws grid lines, a dashed red 50 % pass line, the purple curve and
 * green / red points (above / below 50 %). Tap a point to select it.
 */
@Composable
fun PerformanceChart(
    points: List<ChartPoint>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean,
) {
    val measurer = rememberTextMeasurer()
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val good = if (dark) TdColors.GoodDark else TdColors.GoodLight
    val bad = if (dark) TdColors.BadDark else TdColors.BadLight
    val warn = if (dark) TdColors.WarnDark else TdColors.WarnLight
    val labelStyle = TextStyle(fontSize = 10.sp, color = axisColor)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .pointerInput(points) {
                detectTapGestures { tap ->
                    if (points.isEmpty()) return@detectTapGestures
                    val left = 40.dp.toPx()
                    val right = 16.dp.toPx()
                    val plotW = size.width - left - right
                    var best = -1
                    var bestDist = Float.MAX_VALUE
                    points.indices.forEach { i ->
                        val x = if (points.size == 1) left + plotW / 2 else left + i * plotW / (points.size - 1)
                        val d = Math.abs(x - tap.x)
                        if (d < bestDist) { bestDist = d; best = i }
                    }
                    if (best >= 0 && bestDist < 48.dp.toPx()) onSelect(best) else onSelect(null)
                }
            },
    ) {
        val left = 40.dp.toPx()
        val right = 16.dp.toPx()
        val top = 12.dp.toPx()
        val bottom = 24.dp.toPx()
        val plotW = size.width - left - right
        val plotH = size.height - top - bottom
        fun xAt(i: Int) = if (points.size == 1) left + plotW / 2 else left + i * plotW / (points.size - 1)
        fun yAt(v: Double) = top + ((100 - v.coerceIn(0.0, 100.0)) * plotH / 100).toFloat()

        listOf(0, 20, 40, 60, 80, 100).forEach { v ->
            val y = yAt(v.toDouble())
            drawLine(axisColor.copy(alpha = 0.15f), Offset(left, y), Offset(size.width - right, y))
            val layout = measurer.measure("$v%", labelStyle)
            drawText(layout, topLeft = Offset(left - 6.dp.toPx() - layout.size.width, y - layout.size.height / 2f))
        }
        drawLine(axisColor.copy(alpha = 0.7f), Offset(left, top), Offset(left, top + plotH), strokeWidth = 1.5f)
        drawLine(axisColor.copy(alpha = 0.55f), Offset(left, top + plotH), Offset(size.width - right, top + plotH), strokeWidth = 1.5f)

        val thresholdY = yAt(50.0)
        drawLine(
            Color(0xFFEF4444), Offset(left, thresholdY), Offset(size.width - right, thresholdY),
            strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f)),
        )

        if (points.size > 1) {
            val path = Path()
            points.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(xAt(i), yAt(p.value)) else path.lineTo(xAt(i), yAt(p.value))
            }
            drawPath(path, TdColors.Chart, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        points.forEachIndexed { i, p ->
            val c = when {
                p.value > 50 -> good
                p.value < 50 -> bad
                else -> warn
            }
            val r = if (i == selected) 8.dp.toPx() else 5.dp.toPx()
            drawCircle(c, r, Offset(xAt(i), yAt(p.value)))
            if (i == selected) drawCircle(Color.White, 3.dp.toPx(), Offset(xAt(i), yAt(p.value)))
            if (points.size <= 12) {
                val layout = measurer.measure((i + 1).toString(), labelStyle)
                drawText(layout, topLeft = Offset(xAt(i) - layout.size.width / 2f, top + plotH + 4.dp.toPx()))
            }
        }
    }
}
