package com.maliya
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource

private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

fun categories(c: Context): List<String> {
    val keys = prefs(c).all.keys
    val added = keys.filter { it.startsWith("c:") }.map { it.drop(2) }.sorted()
    return (c.resources.getStringArray(R.array.cats).toList() + added).distinct().filter { "x:$it" !in keys }
}

private val palette = listOf(Color.Unspecified, Color(0xFFEF9A9A), Color(0xFFA5D6A7), Color(0xFF90CAF9), Color(0xFFFFE082), Color(0xFFCE93D8))
fun catColor(c: Context, name: String) = palette[prefs(c).getLong("k:$name", 0).toInt().coerceIn(0, palette.lastIndex)]

fun removeCategory(c: Context, from: String, to: String) {
    val p = prefs(c)
    val edit = p.edit().remove("c:$from").putLong("x:$from", 1)
    p.all.keys.filter { it.startsWith("b:") && it.endsWith(":$from") }.forEach { old ->
        val target = old.dropLast(from.length) + to
        edit.putLong(target, p.getLong(target, 0) + p.getLong(old, 0)).remove(old)
    }
    edit.apply()
}

@Composable fun CategoriesDialog(c: Context, vm: MainViewModel, close: () -> Unit) {
    var tick by remember { mutableStateOf(0) }
    var list by remember { mutableStateOf(categories(c)) }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = close, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            val from = removing
            if (from == null) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.category)) })
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("🍞", "🏠", "🚗", "💊", "👶", "👕", "📱", "🎮", "🎓", "🎁", "✈️", "💼").forEach { e -> FilterChip(icon == e, { icon = if (icon == e) "" else e }, { Text(e) }) }
                }
                TextButton({
                    val n = if (name.isBlank()) "" else (icon + " " + name.trim()).trim()
                    if (n.isNotEmpty() && ':' !in n) {
                        prefs(c).edit().putLong("c:$n", 1).remove("x:$n").apply()
                        list = categories(c); name = ""
                    }
                }) { Text(stringResource(R.string.save)) }
                list.forEach { cat -> Row {
                    key(tick) { Text(cat, Modifier.weight(1f), color = catColor(c, cat)) }
                    TextButton({ prefs(c).edit().putLong("k:$cat", (prefs(c).getLong("k:$cat", 0) + 1) % palette.size).apply(); tick++ }) { Text("●") }
                    TextButton({
                        val n = name.trim()
                        if (n.isNotEmpty() && ':' !in n && n !in list) {
                            prefs(c).edit().putLong("c:$n", 1).remove("x:$n").putLong("k:$n", prefs(c).getLong("k:$cat", 0)).apply()
                            vm.moveCategory(cat, n) { removeCategory(c, cat, n); list = categories(c); name = "" }
                        }
                    }) { Text(stringResource(R.string.rename)) }
                    if (list.size > 1) TextButton({ removing = cat }) { Text(stringResource(R.string.delete)) }
                } }
                Text(stringResource(R.string.source))
                key(tick) { Ui.sources(c).forEach { old -> Row {
                    Text(old, Modifier.weight(1f))
                    TextButton({
                        val n = name.trim()
                        if (n.isNotEmpty() && n !in Ui.sources(c)) {
                            Ui.addSource(c, n); Ui.removeSource(c, old); vm.renameSource(old, n); name = ""; tick++
                        }
                    }) { Text(stringResource(R.string.rename)) }
                } } }
            } else {
                Text(stringResource(R.string.move_to))
                list.filter { it != from }.forEach { to ->
                    TextButton({
                        vm.moveCategory(from, to) { removeCategory(c, from, to); list = categories(c); removing = null }
                    }) { Text(to) }
                }
                TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) }
            }
        } })
}
