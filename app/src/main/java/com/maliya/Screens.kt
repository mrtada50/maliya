package com.maliya
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.*
import org.json.*

private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
private val number = KeyboardOptions(keyboardType = KeyboardType.Number)

@Composable fun BudgetScreen(list: List<Tx>) {
    val p = prefs(LocalContext.current)
    val start = Ledger.monthStart(LocalDate.now(), p.getInt("startDay", 1))
    val from = start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val to = start.plusMonths(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val month = list.filter { it.at >= from && it.at < to }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(start.toString(), style = MaterialTheme.typography.titleLarge)
        var version by remember { mutableStateOf(0) }
        var memo by remember { mutableStateOf(p.getString("n:$start", "") ?: "") }
        OutlinedTextField(memo, { memo = it; p.edit().putString("n:$start", it).apply() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.month_note)) })
        TextButton({
            val old = "b:${start.minusMonths(1)}:"
            val edit = p.edit()
            p.all.filterKeys { it.startsWith(old) }.forEach { (k, v) -> edit.putLong("b:$start:" + k.removePrefix(old), v as Long) }
            edit.apply(); version++
        }) { Text(stringResource(R.string.copy_budget)) }
        listOf(Type.INCOME, Type.EXPENSE).forEach { type ->
            Text(stringResource(label(type)) + ": " + money(month.filter { it.type == type }.sumOf { it.amount }))
        }
        TextButton({
            val prevFrom = start.minusMonths(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val edit = p.edit()
            list.filter { it.type == Type.EXPENSE && it.category.isNotBlank() && it.at >= prevFrom && it.at < from }.groupBy { it.category }
                .forEach { (cat, rows) -> edit.putLong("b:$start:$cat", rows.sumOf { it.amount }) }
            edit.apply(); version++
        }) { Text(stringResource(R.string.from_spending)) }
        TextButton({
            val edit = p.edit()
            p.all.keys.filter { it.startsWith("b:$start:") }.forEach { edit.remove(it) }
            edit.apply(); version++
        }) { Text(stringResource(R.string.clear_budget)) }
        var changes by remember { mutableStateOf(0) }
        val planned = remember(changes, version) { p.all.filterKeys { it.startsWith("b:$start:") }.filterValues { (it as Long) > 0 } }
        val allocated = planned.values.sumOf { it as Long }
        val used = month.filter { it.type == Type.EXPENSE && "b:$start:${it.category}" in planned }.sumOf { it.amount }
        if (allocated > 0) Text(stringResource(R.string.totals, money(allocated), money(used), money(allocated - used)))
        categories(LocalContext.current).forEach { cat ->
            key(cat, version) {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val k = "b:$start:$cat"
                var limit by remember { mutableStateOf(p.getLong(k, 0).takeIf { it > 0 }?.toString() ?: "") }
                val spent = month.filter { it.type == Type.EXPENSE && it.category == cat }.sumOf { it.amount }
                val max = limit.toLongOrNull() ?: 0
                OutlinedTextField(limit, {
                    limit = it.filter(Char::isDigit).take(12)
                    p.edit().putLong(k, limit.toLongOrNull() ?: 0).apply(); changes++
                }, Modifier.fillMaxWidth(), label = { Text(cat + " - " + stringResource(R.string.limit)) }, keyboardOptions = number)
                Text(stringResource(R.string.spent) + ": " + money(spent) + if (max > 0) " / " + money(max) + " (" + (spent * 100 / max) + "%)" else "")
                if (max > 0 && spent > max) Text(stringResource(R.string.over) + ": " + money(spent - max), color = MaterialTheme.colorScheme.error)
                if (max > 0) LinearProgressIndicator(progress = { (spent.toFloat() / max).coerceAtMost(1f) }, Modifier.fillMaxWidth(),
                    color = if (spent > max) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                } }
            }
        }
    }
}

@Composable fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val p = prefs(context)
    var day by remember { mutableStateOf(p.getInt("startDay", 1).toString()) }
    var pending by remember { mutableStateOf<Uri?>(null) }
    var secret by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { uri -> vm.export(uri, secret) } }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(day, {
            day = it.filter(Char::isDigit).take(2)
            day.toIntOrNull()?.takeIf { d -> d in 1..28 }?.let { d -> p.edit().putInt("startDay", d).apply() }
        }, label = { Text(stringResource(R.string.month)) }, keyboardOptions = number)
        var lock by remember { mutableStateOf(Lock.enabled(context)) }
        Row {
            Switch(lock, { on -> Lock.ask(context) { Lock.set(context, on); lock = on } })
            Text(stringResource(R.string.fingerprint))
        }
        var manage by remember { mutableStateOf(false) }
        Button({ manage = true }) { Text(stringResource(R.string.manage_cats)) }
        if (manage) CategoriesDialog(context, vm) { manage = false }
        Row {
            listOf(85, 100, 115, 130).forEach { size -> FilterChip(Ui.font == size, { Ui.font = size; Ui.save(context) }, { Text("$size%") }) }
        }
        FilterChip(Ui.compact, { Ui.compact = !Ui.compact; Ui.save(context) }, { Text(stringResource(R.string.compact)) })
        Header(R.string.sec_look)
        ExtraSettings()
        val rows by vm.all.collectAsState(emptyList())
        var actual by remember { mutableStateOf("") }
        OutlinedTextField(actual, { actual = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.actual)) }, keyboardOptions = number)
        actual.toLongOrNull()?.let { real ->
            val diff = real - Ledger.summary(rows.filter { it.deletedAt == null }.map { Entry(it.type, it.amount) }).total
            if (diff != 0L) {
                Text(stringResource(R.string.difference, money(diff)))
                Button({
                    vm.add(Tx(type = if (diff > 0) Type.ADJUST_UP else Type.ADJUST_DOWN, amount = kotlin.math.abs(diff), category = "",
                        note = context.getString(R.string.actual), at = System.currentTimeMillis()))
                    actual = ""
                }) { Text(stringResource(R.string.confirm_adjust)) }
            }
        }
        Header(R.string.reminder)
        ReminderSetting()
        Text(stringResource(R.string.about, context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""))
        OutlinedTextField(vm.password, { vm.password = it }, label = { Text(stringResource(R.string.password)) },
            visualTransformation = PasswordVisualTransformation(), singleLine = true)
        var delay by remember { mutableStateOf(Lock.delay(context)) }
        Row {
            listOf(0, 1, 5).forEach { min -> FilterChip(delay == min, { Lock.ask(context) { Lock.setDelay(context, min); delay = min } },
                { Text(stringResource(R.string.minutes, min)) }) }
        }
        Button({ secret = vm.password.isNotEmpty(); Lock.picker = true; export.launch("maliya-${LocalDate.now()}.json") }) { Text(stringResource(R.string.export)) }
        Button({ Lock.picker = true; importer.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.import_data)) }
    }
    pending?.let { uri ->
        AlertDialog(onDismissRequest = { pending = null }, text = {
            val count = remember(uri) { runCatching { Backup.count(context, uri, vm.password) }.getOrNull() }
            Text(if (count == null) stringResource(R.string.failed) else stringResource(R.string.preview, count.first, count.second))
        },
            confirmButton = { Row {
                TextButton({ vm.import(uri, true); pending = null }) { Text(stringResource(R.string.merge)) }
                TextButton({ vm.import(uri, false); pending = null }) { Text(stringResource(R.string.replace_all)) }
            } },
            dismissButton = { TextButton({ pending = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

object Backup {
    fun write(c: Context, uri: Uri, list: List<Tx>, due: List<Due>, password: String) {
        val rows = JSONArray()
        list.forEach {
            rows.put(JSONObject().put("id", it.id).put("type", it.type.name).put("amount", it.amount)
                .put("category", it.category).put("note", it.note).put("at", it.at).put("deletedAt", it.deletedAt ?: 0L).put("necessary", it.necessary).put("card", it.card))
        }
        val budgets = JSONObject(prefs(c).all)
        val json = (JSONObject().put("version", 1).put("voice", voices(c)).put("tx", rows).put("settings", budgets)
                .put("dues", JSONArray(due.map { d -> JSONObject().put("id", d.id).put("kind", d.kind.name).put("name", d.name).put("amount", d.amount).put("done", d.done).put("category", d.category).put("date", d.date) })).toString()).toByteArray()
        val bytes = if (password.isEmpty()) json else Crypto.seal(json, password)
        c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
    }
    private fun voices(c: Context) = JSONObject().apply {
        if (uiPrefs(c).getBoolean("backup_voice", false))
            voiceDir(c).listFiles()?.forEach { put(it.name, android.util.Base64.encodeToString(it.readBytes(), android.util.Base64.NO_WRAP)) }
    }
    fun restoreVoices(c: Context, uri: Uri, password: String, ids: Map<Long, Long>?) {
        val root = JSONObject(String(Crypto.open(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, password)))
        val voice = root.optJSONObject("voice") ?: return
        voice.keys().forEach { name ->
            val old = name.removeSuffix(".ogg").toLongOrNull() ?: return@forEach
            val id = if (ids == null) old else ids[old] ?: return@forEach
            java.io.File(voiceDir(c), "$id.ogg").writeBytes(android.util.Base64.decode(voice.getString(name), android.util.Base64.NO_WRAP))
        }
    }
    fun count(c: Context, uri: Uri, password: String): Pair<Int, Int> {
        val root = JSONObject(String(Crypto.open(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, password)))
        return root.getJSONArray("tx").length() to (root.optJSONArray("dues")?.length() ?: 0)
    }
    fun read(c: Context, uri: Uri, password: String, merge: Boolean): Pair<List<Tx>, List<Due>> {
        val root = JSONObject(String(Crypto.open(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, password)))
        require(root.getInt("version") == 1)
        val rows = root.getJSONArray("tx")
        val list = List(rows.length()) { i ->
            val o = rows.getJSONObject(i)
            Tx(o.getLong("id"), Type.valueOf(o.getString("type")), o.getLong("amount").also { require(it > 0) },
                o.getString("category"), o.getString("note"), o.getLong("at"), o.getLong("deletedAt").takeIf { it > 0 },
                o.optBoolean("necessary", true), o.optBoolean("card", false))
        }
        val array = root.optJSONArray("dues") ?: JSONArray()
        val due = List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Due(o.getLong("id"), Kind.valueOf(o.getString("kind")), o.getString("name"), o.getLong("amount"), o.getBoolean("done"), o.optString("category"), o.optLong("date"))
        }
        val s = root.getJSONObject("settings")
        val edit = prefs(c).edit()
        if (!merge) edit.clear()
        s.keys().forEach {
            if (merge && prefs(c).contains(it)) return@forEach
            if (it.startsWith("n:")) edit.putString(it, s.getString(it))
            else if (it == "startDay" || it == "font" || it == "compact") edit.putInt(it, s.getInt(it))
            else edit.putLong(it, s.getLong(it))
        }
        edit.apply()
        return list to due
    }
}
