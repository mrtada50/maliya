package com.maliya
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val Green = Color(0xFF34D399)
val Red = Color(0xFFFB7185)
val Gold = Color(0xFFFFC857)
val AppColors = darkColorScheme(primary = Green, onPrimary = Color(0xFF04241B), primaryContainer = Color(0xFF0F5C48),
    onPrimaryContainer = Color.White, secondaryContainer = Color(0xFF1E3A4C), onSecondaryContainer = Color.White, tertiary = Gold,
    background = Color(0xFF0B1220), surface = Color(0xFF0B1220), surfaceVariant = Color(0xFF172235),
    surfaceContainer = Color(0xFF111A2B), surfaceContainerHigh = Color(0xFF172235), surfaceContainerHighest = Color(0xFF1C2940), error = Red)
val AppShapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp))

@Composable fun Actions(income: () -> Unit, batch: () -> Unit, reports: () -> Unit, dues: () -> Unit) {
    val items = listOf(R.string.quick_income to income, R.string.batch to batch, R.string.reports to reports, R.string.dues to dues)
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (title, action) ->
                val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                FilledTonalButton(action, Modifier.weight(1f).height(60.dp).bounce(source), interactionSource = source, shape = RoundedCornerShape(18.dp)) { Text(stringResource(title)) }
            }
        } }
    }
}

@Composable fun TxRow(t: Tx, trash: Boolean, color: Color, edit: () -> Unit, copy: () -> Unit, remove: () -> Unit,
    restore: () -> Unit, destroy: () -> Unit, voice: () -> Unit, history: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val tint = when (t.type) { Type.EXPENSE, Type.ADJUST_DOWN -> Red; Type.DEPOSIT, Type.WITHDRAW -> Gold; else -> Green }
    val sign = when (t.type) { Type.EXPENSE, Type.ADJUST_DOWN -> "- "; Type.DEPOSIT, Type.WITHDRAW -> ""; else -> "+ " }
    val title = t.category.ifBlank { stringResource(label(t.type)) }
    Card(Modifier.fillMaxWidth().animateContentSize()) { Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(tint.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
            Text(title.substringBefore(' ').let { if (it.isNotEmpty() && !it.first().isLetterOrDigit()) it else title.take(1) }, color = tint)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color)
            val info = listOf(stringResource(label(t.type)), stringResource(if (t.card) R.string.card else R.string.cash), t.note).filter { it.isNotBlank() }
            Text(info.joinToString(" • "), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text(java.text.DateFormat.getDateTimeInstance(3, 3).format(java.util.Date(t.at)), style = MaterialTheme.typography.labelSmall)
        }
        Text(sign + money(t.amount), color = tint, fontWeight = FontWeight.Bold)
        Box {
            TextButton({ menu = true; sure = false }) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
            DropdownMenu(menu, { menu = false }) {
                @Composable fun item(id: Int, action: () -> Unit) = DropdownMenuItem({ Text(stringResource(id)) }, { menu = false; action() })
                if (trash) {
                    item(R.string.restore, restore)
                    DropdownMenuItem({ Text(stringResource(if (sure) R.string.confirm else R.string.destroy)) }, { if (sure) { menu = false; destroy() } else sure = true })
                } else {
                    item(R.string.edit, edit); item(R.string.copy, copy); item(R.string.voice, voice); item(R.string.log, history); item(R.string.delete, remove)
                }
            }
        }
    } }
}
