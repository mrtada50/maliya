package com.maliya
import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.widget.RemoteViews
import java.time.*
import kotlinx.coroutines.*

class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = RemoteViews(context.packageName, R.layout.widget)
                views.setTextViewText(R.id.text, content(context))
                views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(context, 0,
                    Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                listOf(R.id.add_expense to Type.EXPENSE, R.id.add_income to Type.INCOME).forEach { (view, type) ->
                    views.setOnClickPendingIntent(view, PendingIntent.getActivity(context, type.ordinal + 1,
                        Intent(context, MainActivity::class.java).putExtra("add", type.name),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
                views.setOnClickPendingIntent(R.id.open_app, PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                listOf("w_add_expense" to R.id.add_expense, "w_add_income" to R.id.add_income, "w_open" to R.id.open_app).forEach { (key, view) ->
                    views.setViewVisibility(view, if (uiPrefs(context).getBoolean(key, false)) android.view.View.GONE else android.view.View.VISIBLE)
                }
                manager.updateAppWidget(ids, views)
            } finally { result.finish() }
        }
    }
    private suspend fun content(c: Context): String {
        if (Lock.enabled(c)) return c.getString(R.string.app_name) + " ••••"
        val list = Db.get(c).dao().list().filter { it.deletedAt == null }
        val zone = ZoneId.systemDefault()
        fun day(t: Tx) = Instant.ofEpochMilli(t.at).atZone(zone).toLocalDate()
        val today = LocalDate.now()
        fun todaySum(type: Type) = list.filter { it.type == type && day(it) == today }.sumOf { it.amount }
        val prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val start = Ledger.monthStart(today, prefs.getInt("startDay", 1))
        val limits = prefs.all.filterKeys { it.startsWith("b:$start:") }.mapValues { it.value as Long }.filterValues { it > 0 }
        val spent = list.filter { it.type == Type.EXPENSE && day(it) >= start && day(it) < start.plusMonths(1) && "b:$start:${it.category}" in limits }
            .sumOf { it.amount }
        val lines = mutableListOf(
            c.getString(R.string.balance) + ": " + money(Ledger.summary(list.map { Entry(it.type, it.amount) }).total),
            c.getString(R.string.income) + ": " + money(todaySum(Type.INCOME)),
            c.getString(R.string.expense) + ": " + money(todaySum(Type.EXPENSE)))
        if (limits.isNotEmpty()) lines += c.getString(R.string.remaining) + ": " + money(limits.values.sum() - spent)
        val ui = uiPrefs(c)
        val keys = listOf("w_balance", "w_income", "w_expense", "w_remaining")
        return lines.filterIndexed { i, _ -> !ui.getBoolean(keys[i], false) }.joinToString("\n")
    }
    companion object {
        fun refresh(c: Context) {
            val ids = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, Widget::class.java))
            c.sendBroadcast(Intent(c, Widget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}
