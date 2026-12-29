package com.maliya
import android.app.Application
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import android.os.SystemClock
import androidx.compose.ui.Alignment
import android.widget.Toast
import androidx.room.withTransaction
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Db.get(app).dao()
    val all = dao.all()
    init { viewModelScope.launch { dao.all().collect { Widget.refresh(app) } } }
    init { viewModelScope.launch { dao.purge(System.currentTimeMillis() - 5 * 86_400_000L) } }
    private val db = Db.get(app)
    val dues = db.dues().all()
    fun addDue(d: Due) = viewModelScope.launch { db.dues().add(d) }
    fun deleteDue(d: Due) = viewModelScope.launch { db.dues().delete(d.id) }
    fun settle(d: Due) = viewModelScope.launch {
        db.withTransaction {
            if (db.dues().close(d.id) == 1) dao.add(Tx(type = if (d.kind == Kind.OWED_ME) Type.INCOME else Type.EXPENSE,
                amount = d.amount, category = d.category, note = d.name, at = System.currentTimeMillis()))
        }
    }
    var password by mutableStateOf("")
    fun export(uri: Uri, secret: Boolean) = viewModelScope.launch {
        runCatching { require(!secret || password.isNotEmpty()); Backup.write(getApplication(), uri, dao.list(), db.dues().list(), if (secret) password else "") }.also { toast(it.isSuccess) }
    }
    fun import(uri: Uri, merge: Boolean) = viewModelScope.launch {
        runCatching {
            val (list, due) = Backup.read(getApplication(), uri, password, merge)
            Ui.load(getApplication())
            if (!merge) voiceDir(getApplication()).deleteRecursively()
            val ids = mutableMapOf<Long, Long>()
            db.withTransaction {
                if (merge) {
                    val have = dao.list().map { it.copy(id = 0) }.toSet()
                    val haveDue = db.dues().list().map { it.copy(id = 0) }.toSet()
                    list.filter { it.copy(id = 0) !in have }.forEach { ids[it.id] = dao.insert(it.copy(id = 0)) }
                    db.dues().addAll(due.map { it.copy(id = 0) }.filter { it !in haveDue })
                } else {
                    db.audit().clear(); dao.clear(); dao.addAll(list); db.dues().clear(); db.dues().addAll(due)
                }
            }
            Backup.restoreVoices(getApplication(), uri, password, if (merge) ids else null)
        }.also { toast(it.isSuccess) }
    }
    private fun toast(ok: Boolean) = Toast.makeText(getApplication(), if (ok) R.string.done else R.string.failed, Toast.LENGTH_LONG).show()
    fun moveCategory(from: String, to: String, done: () -> Unit) = viewModelScope.launch { dao.move(from, to); done() }
    fun destroy(t: Tx) = viewModelScope.launch { dao.destroy(t.id); java.io.File(voiceDir(getApplication()), "${t.id}.ogg").delete() }
    fun renameSource(from: String, to: String) = viewModelScope.launch { dao.moveSource(from, to) }
    fun add(t: Tx) = viewModelScope.launch {
        db.withTransaction {
            val old = if (t.id != 0L) dao.find(t.id) else null
            dao.add(t)
            if (old != null && old != t) {
                val changed = listOfNotNull("type".takeIf { old.type != t.type }, "amount".takeIf { old.amount != t.amount },
                    "category".takeIf { old.category != t.category }, "note".takeIf { old.note != t.note }, "date".takeIf { old.at != t.at },
                    "necessary".takeIf { old.necessary != t.necessary }, "card".takeIf { old.card != t.card }).joinToString()
                db.audit().add(Audit(txId = t.id, oldData = old.toString(), newData = t.toString(), changed = changed, at = System.currentTimeMillis()))
            }
        }
    }
    fun history(id: Long) = db.audit().of(id)
    fun delete(t: Tx) = viewModelScope.launch { dao.setDeleted(t.id, System.currentTimeMillis()) }
    fun restore(t: Tx) = viewModelScope.launch { dao.setDeleted(t.id, null) }
}

object Shortcut { var type by mutableStateOf<String?>(null) }

class MainActivity : ComponentActivity() {
    private fun read(i: android.content.Intent) { i.getStringExtra("add")?.let { Shortcut.type = it; i.removeExtra("add") } }
    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); read(intent) }
    private var locked by mutableStateOf(false)
    private var left = 0L
    private fun unlock() = Lock.ask(this) { locked = false }
    override fun onStop() { super.onStop(); Widget.refresh(this); left = SystemClock.elapsedRealtime() }
    override fun onStart() {
        super.onStart()
        val secure = android.view.WindowManager.LayoutParams.FLAG_SECURE
        if (Lock.enabled(this)) window.addFlags(secure) else window.clearFlags(secure)
        val picker = Lock.picker && SystemClock.elapsedRealtime() - left < 120_000
        Lock.picker = false
        if (Lock.enabled(this) && !picker && (locked || (left > 0 && SystemClock.elapsedRealtime() - left >= Lock.delay(this) * 60_000L))) { locked = true; unlock() }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.load(this)
        read(intent)
        locked = Lock.enabled(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * Ui.font / 100f)) {
            if (locked) Surface(Modifier.fillMaxSize()) { Box(contentAlignment = Alignment.Center) {
                Button({ unlock() }) { Text(stringResource(R.string.unlock)) }
            } } else App()
            }
        } }
    }
}

fun label(t: Type) = when (t) {
    Type.OPENING -> R.string.opening; Type.INCOME -> R.string.income; Type.EXPENSE -> R.string.expense
    Type.ADJUST_UP -> R.string.adjust_up; Type.ADJUST_DOWN -> R.string.adjust_down
    Type.DEPOSIT -> R.string.deposit; Type.WITHDRAW -> R.string.withdraw
}
fun money(v: Long) = if (Ui.compact && v != 0L && v % 1000 == 0L) "%,d ألف د.ع".format(v / 1000) else "%,d د.ع".format(v)

@Composable fun App(vm: MainViewModel = viewModel()) {
    val all by vm.all.collectAsState(emptyList())
    var showDues by remember { mutableStateOf(false) }
    var goals by remember { mutableStateOf(false) }
    var reports by remember { mutableStateOf(false) }
    var onlyCard by remember { mutableStateOf(false) }
    var onlyOptional by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var onlyCash by remember { mutableStateOf(false) }
    var from by remember { mutableStateOf<java.time.LocalDate?>(null) }
    var to by remember { mutableStateOf<java.time.LocalDate?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var byAmount by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf<Long?>(null) }
    var history by remember { mutableStateOf<Long?>(null) }
    var min by remember { mutableStateOf("") }
    var max by remember { mutableStateOf("") }
    var onlyNeeded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Long?>(null) }
    var batch by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var trash by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Tx?>(null) }
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    val s = Ledger.summary(all.filter { it.deletedAt == null }.map { Entry(it.type, it.amount) })
    val shown = if (tab == 0) all.filter { it.deletedAt == null }.take(5) else all.filter { (it.deletedAt != null) == trash && (!onlyCard || it.card) && (filter.isEmpty() || it.category == filter) && (!onlyCash || !it.card) && (!onlyNeeded || (it.type == Type.EXPENSE && it.necessary)) && it.amount >= (min.toLongOrNull() ?: 0L) && it.amount <= (max.toLongOrNull() ?: Long.MAX_VALUE) &&
                java.time.Instant.ofEpochMilli(it.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { d -> (from?.let { f -> d >= f } ?: true) && (to?.let { l -> d <= l } ?: true) } && (!onlyOptional || (it.type == Type.EXPENSE && !it.necessary)) && (query.isBlank() || "${it.category} ${it.note} ${it.amount}".contains(query.trim(), true)) }.sortedByDescending { t -> if (byAmount) t.amount else t.at }
    Scaffold(bottomBar = { NavigationBar {
        listOf(R.string.home, R.string.transactions, R.string.budget, R.string.savings, R.string.settings).forEachIndexed { i, name ->
            NavigationBarItem(tab == i, { tab = i; trash = false }, { Text("●") }, label = { Text(stringResource(name)) })
        }
    } }, floatingActionButton = { Box {
        FloatingActionButton({ menu = true }) { Text("+") }
        DropdownMenu(menu, { menu = false }) {
            listOf(Type.EXPENSE, Type.INCOME, Type.DEPOSIT, Type.WITHDRAW).forEach { type ->
                DropdownMenuItem({ Text(stringResource(label(type))) },
                    { menu = false; editing = Tx(type = type, amount = 0, category = "", note = "", at = System.currentTimeMillis()) })
            }
        }
    } }) { pad ->
        if (tab == 2) Box(Modifier.padding(pad)) { BudgetScreen(all.filter { it.deletedAt == null }) }
        else if (tab == 3) Box(Modifier.padding(pad).padding(16.dp)) { GoalsDialog(all.filter { it.deletedAt == null }, s, { vm.add(it) }) {} }
        else if (tab == 4) Box(Modifier.padding(pad)) { SettingsScreen(vm) }
        else LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                if (tab == 0) {
                HomeCard(all, s)
                TextButton({ batch = true }) { Text(stringResource(R.string.batch)) }
                Button({ editing = Tx(type = Type.INCOME, amount = 0, category = "", note = "", at = System.currentTimeMillis()) }) { Text(stringResource(R.string.quick_income)) }
                TextButton({ reports = true }) { Text(stringResource(R.string.reports)) }
                TextButton({ showDues = true }) { Text(stringResource(R.string.dues)) }
                }
                if (tab == 1) {
                TextButton({ trash = !trash }) { Text(stringResource(if (trash) R.string.home else R.string.trash)) }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search)) })
                val context = LocalContext.current
                LazyRow { items(categories(context)) { c -> FilterChip(filter == c, { filter = if (filter == c) "" else c }, { Text(c) }) } }
                fun pick(set: (java.time.LocalDate) -> Unit) {
                    val now = java.time.LocalDate.now()
                    DatePickerDialog(context, { _, y, mo, d -> set(java.time.LocalDate.of(y, mo + 1, d)) }, now.year, now.monthValue - 1, now.dayOfMonth).show()
                }
                Row {
                    OutlinedTextField(min, { min = it.filter(Char::isDigit).take(12) }, Modifier.weight(1f), label = { Text(stringResource(R.string.min_amount)) })
                    OutlinedTextField(max, { max = it.filter(Char::isDigit).take(12) }, Modifier.weight(1f), label = { Text(stringResource(R.string.max_amount)) })
                }
                Row {
                    TextButton({ from = java.time.LocalDate.now(); to = from }) { Text(stringResource(R.string.today)) }
                    TextButton({
                        from = Ledger.monthStart(java.time.LocalDate.now(), context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getInt("startDay", 1))
                        to = from?.plusMonths(1)?.minusDays(1)
                    }) { Text(stringResource(R.string.current)) }
                }
                Text(stringResource(R.string.results, shown.size, money(shown.filter { it.type == Type.INCOME }.sumOf { it.amount }), money(shown.filter { it.type == Type.EXPENSE }.sumOf { it.amount })))
                Row {
                    TextButton({ pick { from = it } }) { Text(from?.toString() ?: stringResource(R.string.from)) }
                    TextButton({ pick { to = it } }) { Text(to?.toString() ?: stringResource(R.string.to)) }
                    TextButton({ from = null; to = null; min = ""; max = ""; query = ""; filter = ""; onlyCard = false; onlyCash = false; onlyOptional = false; onlyNeeded = false }) { Text(stringResource(R.string.clear)) }
                }
                if (all.isEmpty()) Button({ editing = Tx(type = Type.OPENING, amount = 0, category = "", note = "", at = System.currentTimeMillis()) }) { Text(stringResource(R.string.opening)) }
                if (trash) TextButton({
                    if (confirmEmpty) all.filter { it.deletedAt != null }.forEach { vm.destroy(it) }
                    confirmEmpty = !confirmEmpty
                }) { Text(stringResource(if (confirmEmpty) R.string.confirm else R.string.empty_trash)) }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(byAmount, { byAmount = !byAmount }, { Text(stringResource(R.string.by_amount)) })
                    FilterChip(onlyNeeded, { onlyNeeded = !onlyNeeded }, { Text(stringResource(R.string.needed)) })
                    FilterChip(onlyCash, { onlyCash = !onlyCash }, { Text(stringResource(R.string.cash)) })
                    FilterChip(onlyOptional, { onlyOptional = !onlyOptional }, { Text(stringResource(R.string.optional)) })
                    FilterChip(onlyCard, { onlyCard = !onlyCard }, { Text(stringResource(R.string.card)) })
                }
                }
            }
            items(shown, key = { it.id }) { t ->
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Column {
                        Text(stringResource(label(t.type)) + " • " + money(t.amount))
                        Text(listOf(t.category, t.note).filter { it.isNotBlank() }.joinToString(" - "), color = catColor(LocalContext.current, t.category))
                        Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(t.at)), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(if (t.card) R.string.card else R.string.cash) +
                            if (t.type == Type.EXPENSE && !t.necessary) " • " + stringResource(R.string.optional) else "", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                    if (trash) Text(stringResource(R.string.expires, (5 - (System.currentTimeMillis() - (t.deletedAt ?: 0)) / 86_400_000).coerceAtLeast(0)))
                    if (trash) TextButton({ vm.destroy(t) }) { Text(stringResource(R.string.destroy)) }
                    else TextButton({ editing = t.copy(id = 0, at = System.currentTimeMillis()) }) { Text(stringResource(R.string.copy)) }
                    if (!trash) TextButton({ history = t.id }) { Text(stringResource(R.string.log)) }
                    if (!trash) TextButton({ voice = t.id }) { Text(stringResource(R.string.voice)) }
                    if (!trash) TextButton({ editing = t }) { Text(stringResource(R.string.edit)) }
                    TextButton({ if (trash) vm.restore(t) else if (confirmDelete == t.id) vm.delete(t) else confirmDelete = t.id }) {
                        Text(stringResource(if (trash) R.string.restore else if (confirmDelete == t.id) R.string.confirm else R.string.delete))
                    }
                    }
                } }
            }
        }
    }
    if (goals) GoalsDialog(all.filter { it.deletedAt == null }, s, { vm.add(it) }) { goals = false }
    if (reports) ReportsDialog(all.filter { it.deletedAt == null }) { reports = false }
    LaunchedEffect(Shortcut.type) {
        Shortcut.type?.let { editing = Tx(type = Type.valueOf(it), amount = 0, category = "", note = "", at = System.currentTimeMillis()); Shortcut.type = null }
    }
    if (batch) BatchDialog({ vm.add(it) }) { batch = false }
    history?.let { id ->
        val rows by remember(id) { vm.history(id) }.collectAsState(emptyList())
        AlertDialog(onDismissRequest = { history = null }, confirmButton = { TextButton({ history = null }) { Text(stringResource(R.string.close)) } },
            text = { LazyColumn { items(rows) { a ->
                Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(a.at)) + "\n" + a.changed + "\n- " + a.oldData + "\n+ " + a.newData)
            } } })
    }
    voice?.let { VoiceDialog(it) { voice = null } }
    Onboarding { vm.add(it) }
    if (showDues) DuesDialog(vm) { showDues = false }
    if (adding || editing != null) {
        val others = all.filter { it.deletedAt == null && it.id != editing?.id }.map { Entry(it.type, it.amount) }
        val allocated = all.filter { it.deletedAt == null && it.id != editing?.id && it.category.isNotBlank() }
            .sumOf { if (it.type == Type.DEPOSIT) it.amount else if (it.type == Type.WITHDRAW) -it.amount else 0L }
        AddDialog(Ledger.summary(others), allocated, editing, { adding = false; editing = null }) { vm.add(it) }
    }
}

@Composable fun AddDialog(s: Summary, allocated: Long, old: Tx?, close: () -> Unit, save: (Tx) -> Unit) {
    val cats = categories(LocalContext.current)
    var type by remember { mutableStateOf(old?.type ?: Type.EXPENSE) }
    val last = uiPrefs(LocalContext.current)
    var cat by remember { mutableStateOf(old?.category?.ifBlank { null } ?: last.getString("cat", null)?.takeIf { it in cats } ?: cats[0]) }
    var amount by remember { mutableStateOf(old?.amount?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var error by remember { mutableStateOf(false) }
    var necessary by remember { mutableStateOf(old?.necessary ?: true) }
    var card by remember { mutableStateOf(if (old != null && old.amount > 0) old.card else last.getBoolean("card", false)) }
    var source by remember { mutableStateOf(if (old?.type == Type.INCOME) old.category else "") }
    var at by remember { mutableStateOf(old?.at ?: System.currentTimeMillis()) }
    val context = LocalContext.current
    fun pickDate() {
        val z = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
        DatePickerDialog(context, { _, y, mo, day ->
            TimePickerDialog(context, { _, h, min ->
                at = z.withYear(y).withDayOfMonth(1).withMonth(mo + 1).withDayOfMonth(day).withHour(h).withMinute(min).toInstant().toEpochMilli()
            }, z.hour, z.minute, true).show()
        }, z.year, z.monthValue - 1, z.dayOfMonth).show()
    }
    var part2 by remember { mutableStateOf("") }
    var cat2 by remember { mutableStateOf(cats.last()) }
    fun submit(stay: Boolean) {
            val a = amount.toLongOrNull() ?: 0L
            if (type == Type.INCOME && source.isNotBlank()) Ui.addSource(context, source.trim())
            if ((type != Type.EXPENSE || (part2.toLongOrNull() ?: 0L) < a) && Ledger.valid(Entry(type, a), if (type == Type.WITHDRAW && old?.category.isNullOrBlank()) s.copy(savings = s.savings - allocated) else s)) {
                val tx = (Tx(id = old?.id ?: 0, type = type, amount = a, category = when (type) { Type.EXPENSE -> cat; Type.DEPOSIT, Type.WITHDRAW -> if (old?.type == type) old.category else ""; Type.INCOME -> source.trim(); else -> "" }, note = note, at = at, necessary = necessary, card = card))
                val part = part2.toLongOrNull() ?: 0L
                if (type == Type.EXPENSE && (old?.id ?: 0L) == 0L && part in 1 until a) {
                    save(tx.copy(amount = a - part)); save(tx.copy(amount = part, category = cat2))
                } else save(tx)
                last.edit().putString("cat", cat).putBoolean("card", card).apply()
                error = false
                if (stay) { amount = ""; note = ""; part2 = "" } else close()
            } else error = true
    }
    AlertDialog(onDismissRequest = close,
        confirmButton = { TextButton({ submit(false) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            LazyRow { items(Type.entries) { FilterChip(type == it, { type = it }, { Text(stringResource(label(it))) }) } }
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (type == Type.EXPENSE) LazyRow { items(cats.toList()) { FilterChip(cat == it, { cat = it }, { Text(it) }) } }
            OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) })
            if (type == Type.INCOME) {
                OutlinedTextField(source, { source = it }, label = { Text(stringResource(R.string.source)) })
                LazyRow { items(Ui.sources(context)) { name -> FilterChip(source == name, { source = name }, { Text(name) }) } }
                if (source in Ui.sources(context)) TextButton({ Ui.removeSource(context, source); source = "" }) { Text(stringResource(R.string.delete)) }
            }
            Text(money(amount.toLongOrNull() ?: 0))
            LazyRow { items(listOf(1_000L, 5_000L, 25_000L, 50_000L)) { q -> TextButton({ amount = ((amount.toLongOrNull() ?: 0) + q).toString() }) { Text("+" + money(q)) } } }
            if (type == Type.EXPENSE && (old?.id ?: 0L) == 0L) {
                OutlinedTextField(part2, { part2 = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.split_part)) })
                if (part2.isNotEmpty()) LazyRow { items(cats.toList()) { FilterChip(cat2 == it, { cat2 = it }, { Text(it) }) } }
            }
            if ((old?.id ?: 0L) == 0L) TextButton({ submit(true) }) { Text(stringResource(R.string.save_more)) }
            TextButton({ at -= 86_400_000L }) { Text(stringResource(R.string.prev_day)) }
            TextButton({ pickDate() }) { Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at))) }
            Row {
                FilterChip(card, { card = !card }, { Text(stringResource(R.string.card)) })
                if (type == Type.EXPENSE) FilterChip(!necessary, { necessary = !necessary }, { Text(stringResource(R.string.optional)) })
            }
            if (error) Text(stringResource(R.string.invalid), color = MaterialTheme.colorScheme.error)
        } })
}
