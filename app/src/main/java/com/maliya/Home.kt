package com.maliya
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.temporal.ChronoUnit

val homeKeys = listOf("balance", "available", "savings", "today", "net", "days")
fun homeOrder(c: Context) = (uiPrefs(c).getString("order", null)?.split(",") ?: homeKeys)
private val titles = mapOf("balance" to R.string.balance, "available" to R.string.available, "savings" to R.string.savings,
    "today" to R.string.today, "net" to R.string.net, "days" to R.string.days_title)

@Composable fun HomeCard(all: List<Tx>, s: Summary) {
    val c = LocalContext.current
    val p = uiPrefs(c)
    var hidden by remember { mutableStateOf(p.getBoolean("amounts", false)) }
    fun show(v: Long) = if (hidden) "••••" else money(v)
    val today = LocalDate.now()
    val todays = all.filter { it.deletedAt == null && Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate() == today }
    val income = todays.filter { it.type == Type.INCOME }.sumOf { it.amount }
    val expense = todays.filter { it.type == Type.EXPENSE }.sumOf { it.amount }
    val start = Ledger.monthStart(today, c.getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("startDay", 1))
    val row = homeOrder(c).filter { !p.getBoolean("hide_$it", false) }
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF0F9D7A), Color(0xFF155E75), Color(0xFF312E81))), RoundedCornerShape(28.dp))) {
        Column(Modifier.padding(22.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.balance), Modifier.weight(1f), color = Color.White.copy(alpha = 0.8f))
                TextButton({ hidden = !hidden; p.edit().putBoolean("amounts", hidden).apply() }) { Text(if (hidden) "🙈" else "👁") }
            }
            if ("balance" in row) {
                if (hidden) Text("••••", color = Color.White, style = MaterialTheme.typography.displaySmall)
                else AnimatedMoney(s.total, MaterialTheme.typography.displaySmall, Color.White)
            }
        }
    }
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        row.filter { it != "balance" }.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { key ->
                val value = when (key) {
                    "available" -> show(s.available)
                    "savings" -> show(s.savings)
                    "today" -> "+" + show(income) + "\n-" + show(expense)
                    "net" -> show(income - expense)
                    else -> ChronoUnit.DAYS.between(today, start.plusMonths(1)).toString()
                }
                Card(Modifier.weight(1f)) { Column(Modifier.padding(14.dp)) {
                    Text(stringResource(titles.getValue(key)), style = MaterialTheme.typography.labelMedium)
                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                } }
            }
        } }
    }
}

@Composable fun HomeSettings() {
    val c = LocalContext.current
    val p = uiPrefs(c)
    var order by remember { mutableStateOf(homeOrder(c)) }
    order.forEachIndexed { i, key ->
        var on by remember(key) { mutableStateOf(!p.getBoolean("hide_$key", false)) }
        Row {
            Switch(on, { on = it; p.edit().putBoolean("hide_$key", !it).apply() })
            Text(stringResource(titles.getValue(key)), Modifier.weight(1f))
            if (i > 0) TextButton({
                order = order.toMutableList().also { java.util.Collections.swap(it, i, i - 1) }
                p.edit().putString("order", order.joinToString(",")).apply()
            }) { Text("↑") }
        }
    }
}

@Composable fun BatchDialog(save: (Tx) -> Unit, close: () -> Unit) {
    val cats = categories(LocalContext.current)
    var cat by remember { mutableStateOf(cats[0]) }
    var type by remember { mutableStateOf(Type.EXPENSE) }
    var amount by remember { mutableStateOf("") }
    var items by remember { mutableStateOf(listOf<Tx>()) }
    AppSheet(onDismissRequest = close,
        confirmButton = { TextButton({
            items.forEach(save)
            close()
        }) { Text(stringResource(R.string.save) + " (${items.size})") } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.amount)) })
            Row { listOf(Type.EXPENSE, Type.INCOME).forEach { FilterChip(type == it, { type = it }, { Text(stringResource(label(it))) }) } }
            if (type == Type.EXPENSE) cats.forEach { FilterChip(cat == it, { cat = it }, { Text(it) }) }
            TextButton({ amount.toLongOrNull()?.takeIf { it > 0 }?.let { items = items + Tx(type = type, amount = it, category = if (type == Type.EXPENSE) cat else "", note = "", at = System.currentTimeMillis()); amount = "" } }) { Text("+") }
            items.forEachIndexed { i, item -> Row {
                Text(stringResource(label(item.type)) + " " + item.category + " " + money(item.amount), Modifier.weight(1f))
                TextButton({ items = items.filterIndexed { n, _ -> n != i } }) { Text(stringResource(R.string.delete)) }
            } }
        } })
}
