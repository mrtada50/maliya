package com.maliya
import android.Manifest
import android.app.*
import android.content.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.time.*
import java.util.concurrent.TimeUnit
import androidx.work.*
import androidx.work.ListenableWorker.Result

@Composable fun GoalsDialog(list: List<Tx>, s: Summary, add: (Tx) -> Unit, close: () -> Unit) {
    val p = LocalContext.current.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var goals by remember { mutableStateOf(p.all.keys.filter { it.startsWith("g:") }.sorted()) }
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var shown by remember { mutableStateOf("") }
    fun saved(goal: String) = list.filter { it.category == goal }
        .sumOf { if (it.type == Type.DEPOSIT) it.amount else if (it.type == Type.WITHDRAW) -it.amount else 0L }
    Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.goal_name)) })
            OutlinedTextField(target, { target = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.target)) })
            TextButton({
                val t = target.toLongOrNull() ?: 0
                if (t > 0 && name.isNotBlank()) {
                    p.edit().putLong("g:${name.trim()}", t).apply()
                    goals = (goals + "g:${name.trim()}").distinct(); name = ""; target = ""
                }
            }) { Text(stringResource(R.string.save)) }
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.amount)) })
            Text(stringResource(R.string.savings) + ": " + money(s.savings))
            goals.forEach { k ->
                val goal = k.removePrefix("g:")
                val have = saved(goal)
                val want = p.getLong(k, 1)
                Text("$goal: ${money(have)} / ${money(want)} (${have * 100 / want}%)")
                if (have >= want) Text(stringResource(R.string.completed))
                else Text(stringResource(R.string.left_amount, money(want - have)))
                LinearProgressIndicator(progress = { (have.toFloat() / want).coerceIn(0f, 1f) })
                if (have == 0L) TextButton({ p.edit().remove(k).apply(); goals = goals - k }) { Text(stringResource(R.string.delete)) }
                val paused = remember(tick) { p.getLong("p:$goal", 0) == 1L }
                val due = remember(tick) { p.getLong("d:$goal", 0) }
                if (due > 0) {
                    val date = LocalDate.ofEpochDay(due)
                    val months = maxOf(1L, java.time.temporal.ChronoUnit.MONTHS.between(LocalDate.now(), date))
                    Text(date.toString())
                    if (have < want) Text(stringResource(R.string.per_month, money((want - have) / months)))
                }
                Row {
                    TextButton({
                        val now = LocalDate.now()
                        android.app.DatePickerDialog(context, { _, y, mo, d -> p.edit().putLong("d:$goal", LocalDate.of(y, mo + 1, d).toEpochDay()).apply(); tick++ },
                            now.year, now.monthValue - 1, now.dayOfMonth).show()
                    }) { Text(stringResource(R.string.target_date)) }
                    TextButton({ p.edit().putLong("p:$goal", if (paused) 0 else 1).apply(); tick++ }) { Text(stringResource(if (paused) R.string.resume else R.string.pause)) }
                }
                Row {
                    TextButton({ shown = if (shown == goal) "" else goal }) { Text(stringResource(R.string.log)) }
                    if (have > 0) TextButton({ add(Tx(type = Type.WITHDRAW, amount = have, category = goal, note = "", at = System.currentTimeMillis())) }) { Text(stringResource(R.string.return_all)) }
                }
                val finished = remember(tick) { p.getLong("f:$goal", 0) == 1L }
                val fixed = remember(tick) { p.getLong("m:$goal", 0) }
                if (finished) Text(stringResource(R.string.finished))
                else Row {
                    TextButton({
                        if (have > 0) add(Tx(type = Type.WITHDRAW, amount = have, category = goal, note = "", at = System.currentTimeMillis()))
                        p.edit().putLong("f:$goal", 1).apply(); tick++
                    }) { Text(stringResource(R.string.finish)) }
                    TextButton({ p.edit().putLong("m:$goal", amount.toLongOrNull() ?: 0).apply(); tick++ }) { Text(stringResource(R.string.set_fixed)) }
                    if (fixed > 0 && !paused) TextButton({
                        if (Ledger.valid(Entry(Type.DEPOSIT, fixed), s)) add(Tx(type = Type.DEPOSIT, amount = fixed, category = goal, note = "", at = System.currentTimeMillis()))
                    }) { Text("+ " + money(fixed)) }
                }
                if (shown == goal) list.filter { it.category == goal && (it.type == Type.DEPOSIT || it.type == Type.WITHDRAW) }.forEach {
                    Text(java.text.DateFormat.getDateInstance().format(java.util.Date(it.at)) + " " + stringResource(label(it.type)) + " " + money(it.amount))
                }
                Row { listOf(Type.DEPOSIT, Type.WITHDRAW).filter { (!paused && !finished) || it != Type.DEPOSIT }.forEach { type ->
                    TextButton({
                        val a = amount.toLongOrNull() ?: 0
                        if (Ledger.valid(Entry(type, a), s) && (type == Type.DEPOSIT || a <= have)) {
                            add(Tx(type = type, amount = a, category = goal, note = "", at = System.currentTimeMillis()))
                            amount = ""
                        }
                    }) { Text(stringResource(label(type))) }
                } }
            }
        }
}

private fun prefs(c: Context) = c.getSharedPreferences("reminder", Context.MODE_PRIVATE)

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val c = applicationContext
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("daily", c.getString(R.string.reminder), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(c, "daily").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(c.getString(R.string.remind_text)).setContentIntent(open).setAutoCancel(true).build())
        return Result.success()
    }
}

object Reminder {
    fun schedule(c: Context) {
        val work = WorkManager.getInstance(c)
        val hour = prefs(c).getInt("hour", -1)
        if (hour !in 0..23) { work.cancelUniqueWork("daily"); return }
        val now = ZonedDateTime.now()
        var next = LocalDate.now().atTime(hour, prefs(c).getInt("minute", 0).coerceIn(0, 59)).atZone(ZoneId.systemDefault())
        if (next <= now) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS).build()
        work.enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }
}

@Composable fun ReminderSetting() {
    val c = LocalContext.current
    var hour by remember { mutableStateOf(prefs(c).getInt("hour", -1).takeIf { it >= 0 }?.toString() ?: "") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    OutlinedTextField(hour, {
        hour = it.filter(Char::isDigit).take(2)
        prefs(c).edit().putInt("hour", hour.toIntOrNull() ?: -1).apply()
        Reminder.schedule(c)
    }, label = { Text(stringResource(R.string.hour)) })
    var minute by remember { mutableStateOf(prefs(c).getInt("minute", 0).toString()) }
    OutlinedTextField(minute, {
        minute = it.filter(Char::isDigit).take(2)
        prefs(c).edit().putInt("minute", minute.toIntOrNull() ?: 0).apply()
        Reminder.schedule(c)
    }, label = { Text(stringResource(R.string.minute)) })
    TextButton({ hour = ""; prefs(c).edit().remove("hour").apply(); Reminder.schedule(c) }) { Text(stringResource(R.string.reminder_off)) }
    TextButton({ permission.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(stringResource(R.string.reminder)) }
}
