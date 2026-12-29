package com.maliya
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private fun date(t: Tx) = Instant.ofEpochMilli(t.at).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable fun ReportsDialog(list: List<Tx>, close: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val today = LocalDate.now()
    val start = Ledger.monthStart(today, prefs.getInt("startDay", 1))
    val end = start.plusMonths(1)
    fun between(a: LocalDate, b: LocalDate) = list.filter { date(it) >= a && date(it) < b }
    val month = between(start, end)
    var day by remember { mutableStateOf(today) }
    fun sum(l: List<Tx>, type: Type) = l.filter { it.type == type }.sumOf { it.amount }
    AlertDialog(onDismissRequest = close, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.today to between(today, today.plusDays(1)), R.string.week to between(today.minusDays(6), today.plusDays(1)), R.string.current to month, R.string.previous to between(start.minusMonths(1), start)).forEach { (title, l) ->
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                val income = sum(l, Type.INCOME); val expense = sum(l, Type.EXPENSE)
                Text(stringResource(R.string.income) + ": " + money(income))
                Text(stringResource(R.string.expense) + ": " + money(expense))
                Text(stringResource(R.string.net) + ": " + money(income - expense))
            }
            val spent = sum(month.filter { date(it) <= today }, Type.EXPENSE)
            val elapsed = ChronoUnit.DAYS.between(start, today).toInt() + 1
            Text(stringResource(R.string.daily) + ": " + money(spent / elapsed))
            Ledger.forecast(spent, elapsed, ChronoUnit.DAYS.between(start, end).toInt())?.let {
                Text(stringResource(R.string.forecast) + ": " + money(it))
                Text(stringResource(if (elapsed < 7) R.string.low else if (elapsed < 15) R.string.medium else R.string.good))
            }
            val total = sum(month, Type.EXPENSE)
            month.filter { it.type == Type.EXPENSE && it.category.isNotBlank() }.groupBy { it.category }
                .mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }.forEach { (cat, v) ->
                    Text("$cat: ${money(v)} (${v * 100 / total}%)")
                    LinearProgressIndicator(progress = { v.toFloat() / total }, Modifier.fillMaxWidth())
                }
            val optional = sum(month.filter { !it.necessary }, Type.EXPENSE)
            if (total > 0) Text(stringResource(R.string.split_need, money(total - optional), money(optional), optional * 100 / total))
            Text(stringResource(R.string.history), style = MaterialTheme.typography.titleMedium)
            (0L..5L).forEach { i ->
                val from = start.minusMonths(i)
                val rows = list.filter { date(it) < from.plusMonths(1) }
                if (rows.isNotEmpty()) {
                    val balance = Ledger.summary(rows.map { Entry(it.type, it.amount) }).total
                    Text("$from: " + money(balance))
                    val top = maxOf(1L, Ledger.summary(list.filter { it.type != Type.EXPENSE && it.type != Type.ADJUST_DOWN }.map { Entry(it.type, it.amount) }).total)
                    LinearProgressIndicator(progress = { (balance.toFloat() / top).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                }
            }
            val prev = between(start.minusMonths(1), start)
            val before = sum(prev, Type.EXPENSE)
            if (before > 0) Text(stringResource(R.string.change, (total - before) * 100 / before))
            val income = sum(month, Type.INCOME)
            if (income > 0) Text(stringResource(R.string.saving_rate, (sum(month, Type.DEPOSIT) - sum(month, Type.WITHDRAW)) * 100 / income))
            val incomes = (0L..5L).map { sum(between(start.minusMonths(it), end.minusMonths(it)), Type.INCOME) }.filter { it > 0 }
            if (incomes.isNotEmpty()) Text(stringResource(R.string.avg_income) + ": " + money(incomes.sum() / incomes.size))
            val byCat = month.filter { it.type == Type.EXPENSE }.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
            byCat.maxByOrNull { it.value }?.let { Text(stringResource(R.string.top) + ": " + it.key) }
            byCat.forEach { (cat, v) ->
                val old = sum(prev.filter { it.category == cat }, Type.EXPENSE)
                if (old > 0 && v > old * 3 / 2) Text(stringResource(R.string.unusual) + ": " + cat + " " + money(old) + " → " + money(v))
            }
            month.groupBy { listOf(it.type, it.amount, it.category, date(it)) }.values.filter { it.size > 1 }.forEach {
                Text(stringResource(R.string.duplicate, it.size) + " " + money(it[0].amount) + " (" + date(it[0]) + ")")
            }
            val expenses = month.filter { it.type == Type.EXPENSE }
            if (expenses.isNotEmpty()) {
                Text(stringResource(R.string.count_avg, expenses.size, money(total / expenses.size)))
                Text(stringResource(R.string.largest), style = MaterialTheme.typography.titleMedium)
                expenses.sortedByDescending { it.amount }.take(3).forEach { Text(money(it.amount) + " " + it.category + " " + it.note) }
            }
            val week = (6L downTo 0L).map { today.minusDays(it) }.map { d -> d to sum(list.filter { date(it) == d }, Type.EXPENSE) }
            val peak = week.maxOf { it.second }
            if (peak > 0) week.forEach { (d, v) ->
                Text("$d: ${money(v)}")
                LinearProgressIndicator(progress = { v.toFloat() / peak }, Modifier.fillMaxWidth())
            }
            val adjustments = month.filter { it.type == Type.ADJUST_UP || it.type == Type.ADJUST_DOWN }
            if (adjustments.isNotEmpty()) Text(stringResource(R.string.adjust_log), style = MaterialTheme.typography.titleMedium)
            adjustments.forEach { Text(date(it).toString() + " " + stringResource(label(it.type)) + " " + money(it.amount) + " " + it.note) }
            val year = list.filter { date(it).year == today.year }
            Text(stringResource(R.string.year) + ": " + stringResource(R.string.income) + " " + money(sum(year, Type.INCOME)) + "، " + stringResource(R.string.expense) + " " + money(sum(year, Type.EXPENSE)))
            expenses.groupBy { date(it).dayOfWeek }.maxByOrNull { e -> e.value.sumOf { it.amount } }?.let {
                Text(stringResource(R.string.weekday) + ": " + it.key.getDisplayName(TextStyle.FULL, Locale.getDefault()))
            }
            var closed by remember { mutableStateOf(prefs.getString("n:close:$start", null)) }
            val report = "$today | +${money(sum(month, Type.INCOME))} | -${money(total)} | ${money(Ledger.summary(list.filter { date(it) < end }.map { Entry(it.type, it.amount) }).total)}" +
                month.filter { it.type == Type.EXPENSE }.groupBy { it.category }.entries.joinToString("") { e -> "\n${e.key}: ${money(e.value.sumOf { it.amount })}" }
            TextButton({ prefs.edit().putString("n:close:$start", report).apply(); closed = report }) { Text(stringResource(R.string.close_month)) }
            closed?.let { Text(it) }
            val six = (5L downTo 0L).map { i -> start.minusMonths(i) to between(start.minusMonths(i), end.minusMonths(i)) }
            val high = six.maxOf { maxOf(sum(it.second, Type.INCOME), sum(it.second, Type.EXPENSE)) }
            if (high > 0) six.forEach { (m, l) ->
                Text("$m")
                listOf(Type.INCOME, Type.EXPENSE).forEach { type ->
                    val v = sum(l, type)
                    Text(stringResource(label(type)) + " " + money(v))
                    LinearProgressIndicator(progress = { v.toFloat() / high }, Modifier.fillMaxWidth(),
                        color = if (type == Type.INCOME) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                }
            }
            val thisWeek = sum(between(today.minusDays(6), today.plusDays(1)), Type.EXPENSE)
            val lastWeek = sum(between(today.minusDays(13), today.minusDays(6)), Type.EXPENSE)
            Text(stringResource(R.string.weeks, money(thisWeek), money(lastWeek)))
            val context = LocalContext.current
            val summary = stringResource(R.string.income) + ": " + money(sum(month, Type.INCOME)) + "\n" + stringResource(R.string.expense) + ": " + money(total)
            TextButton({
                context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "$start\n$summary"), null))
            }) { Text(stringResource(R.string.share)) }
            val byCard = sum(month.filter { it.card }, Type.EXPENSE)
            Text(stringResource(R.string.cash) + ": " + money(total - byCard) + "، " + stringResource(R.string.card) + ": " + money(byCard))
            val quiet = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= today }.count { d -> month.none { it.type == Type.EXPENSE && date(it) == d } }
            Text(stringResource(R.string.quiet_days, quiet))
            // calendar, Saturday first
            Row { listOf(6, 7, 1, 2, 3, 4, 5).forEach {
                Text(DayOfWeek.of(it).getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f))
            } }
            val blanks = List<LocalDate?>((start.dayOfWeek.value + 1) % 7) { null }
            val days = generateSequence(start) { it.plusDays(1) }.takeWhile { it < end }.toList()
            (blanks + days).chunked(7).forEach { week ->
                Row { (0..6).forEach { i ->
                    val d = week.getOrNull(i)
                    val rows = month.filter { date(it) == d }
                    val average = sum(month, Type.EXPENSE) / ChronoUnit.DAYS.between(start, today).plus(1)
                    val spentDay = sum(rows, Type.EXPENSE)
                    val mark = (if (spentDay > average * 2) "▲" else if (rows.isNotEmpty()) "•" else "") + (if (sum(rows, Type.INCOME) > 0) "+" else "")
                    Text(d?.let { "${it.dayOfMonth}$mark" } ?: "", Modifier.weight(1f).clickable(enabled = d != null) { day = d!! }.padding(vertical = 8.dp))
                } }
            }
            Text(day.toString(), style = MaterialTheme.typography.titleMedium)
            month.filter { date(it) == day }.forEach { Text(stringResource(label(it.type)) + " • " + money(it.amount) + " " + it.category) }
        } })
}
