package com.maliya
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
        TextButton({ hidden = !hidden; p.edit().putBoolean("amounts", hidden).apply() }) { Text(stringResource(R.string.hide_amounts)) }
        homeOrder(c).filter { !p.getBoolean("hide_$it", false) }.forEach { key ->
            val value = when (key) {
                "balance" -> show(s.total)
                "available" -> show(s.available)
                "savings" -> show(s.savings)
                "today" -> "+" + show(income) + " / -" + show(expense)
                "net" -> show(income - expense)
                else -> ChronoUnit.DAYS.between(today, start.plusMonths(1)).toString()
            }
            Text(stringResource(titles.getValue(key)) + ": " + value,
                style = if (key == "balance") MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge)
        }
    } }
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
    AlertDialog(onDismissRequest = close,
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
