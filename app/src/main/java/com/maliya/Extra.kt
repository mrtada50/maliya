package com.maliya
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

object Lock {
    var picker = false
    private fun p(c: Context) = c.getSharedPreferences("security", Context.MODE_PRIVATE)
    fun enabled(c: Context) = p(c).getBoolean("lock", false)
    fun set(c: Context, on: Boolean) = p(c).edit().putBoolean("lock", on).apply()
    fun delay(c: Context) = p(c).getInt("delay", 0)
    fun setDelay(c: Context, minutes: Int) = p(c).edit().putInt("delay", minutes).apply()
    fun ask(c: Context, ok: () -> Unit) {
        BiometricPrompt.Builder(c).setTitle(c.getString(R.string.unlock))
            .setNegativeButton(c.getString(R.string.cancel), c.mainExecutor) { _, _ -> }
            .setAllowedAuthenticators(BIOMETRIC_STRONG).build()
            .authenticate(CancellationSignal(), c.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = ok()
                override fun onAuthenticationError(code: Int, text: CharSequence) = Toast.makeText(c, text, Toast.LENGTH_LONG).show()
            })
    }
}

@Composable fun DuesDialog(vm: MainViewModel, close: () -> Unit) {
    val list by vm.dues.collectAsState(emptyList())
    var kind by remember { mutableStateOf(Kind.OWED_ME) }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var id by remember { mutableStateOf(0L) }
    var category by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(0L) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val labels = mapOf(Kind.OWED_ME to R.string.owed_me, Kind.I_OWE to R.string.i_owe, Kind.PLANNED to R.string.planned)
    AlertDialog(onDismissRequest = close,
        confirmButton = { TextButton({
            val a = amount.toLongOrNull() ?: 0
            if (a > 0 && name.isNotBlank()) { vm.addDue(Due(id = id, kind = kind, name = name, amount = a, category = if (kind == Kind.PLANNED) category else "", date = if (kind == Kind.PLANNED) date else 0))
                name = ""; amount = ""; id = 0; category = ""; date = 0 }
        }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Row { Kind.entries.forEach { FilterChip(kind == it, { kind = it }, { Text(stringResource(labels.getValue(it))) }) } }
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) })
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(12) }, label = { Text(stringResource(R.string.amount)) })
            if (kind == Kind.PLANNED) {
                Row(Modifier.horizontalScroll(rememberScrollState())) { categories(context).forEach { c -> FilterChip(category == c, { category = c }, { Text(c) }) } }
                TextButton({
                    val now = java.time.LocalDate.now()
                    android.app.DatePickerDialog(context, { _, y, mo, day -> date = java.time.LocalDate.of(y, mo + 1, day).toEpochDay() }, now.year, now.monthValue - 1, now.dayOfMonth).show()
                }) { Text(if (date > 0) java.time.LocalDate.ofEpochDay(date).toString() else stringResource(R.string.expected_date)) }
            }
            Kind.entries.forEach { k ->
                Text(stringResource(labels.getValue(k)) + ": " + money(list.filter { !it.done && it.kind == k }.sumOf { it.amount }))
            }
            list.filter { !it.done }.forEach { d ->
                Text(stringResource(labels.getValue(d.kind)) + " • " + d.name + " • " + money(d.amount))
                if (d.date > 0) Text(d.category + " " + java.time.LocalDate.ofEpochDay(d.date))
                Row {
                    TextButton({ id = d.id; kind = d.kind; name = d.name; amount = d.amount.toString(); category = d.category; date = d.date }) { Text(stringResource(R.string.edit)) }
                    TextButton({ vm.settle(d) }) { Text(stringResource(R.string.settle)) }
                    TextButton({ vm.deleteDue(d) }) { Text(stringResource(R.string.delete)) }
                }
            }
        } })
}
