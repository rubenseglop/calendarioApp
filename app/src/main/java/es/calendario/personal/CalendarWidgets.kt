package es.calendario.personal

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val widgetLocale = Locale("es", "ES")
private val widgetZone: ZoneId get() = ZoneId.systemDefault()

private fun widgetAccent(settings: AppSettings): Int = when (settings.accentColor) {
    "blue" -> android.graphics.Color.rgb(130, 169, 255)
    "green" -> android.graphics.Color.rgb(121, 214, 165)
    "purple" -> android.graphics.Color.rgb(182, 154, 255)
    "pink" -> android.graphics.Color.rgb(255, 130, 157)
    else -> android.graphics.Color.rgb(98, 214, 208)
}

private fun widgetIsDark(context: Context, settings: AppSettings): Boolean = when (settings.theme) {
    "dark" -> true
    "light" -> false
    else -> (context.resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
}

private fun widgetPalette(context: Context, settings: AppSettings): Triple<Int, Int, Int> {
    val dark = widgetIsDark(context, settings)
    val background = if (dark) android.graphics.Color.rgb(25, 29, 35) else android.graphics.Color.rgb(247, 248, 250)
    val primaryText = if (dark) android.graphics.Color.rgb(243, 245, 247) else android.graphics.Color.rgb(25, 29, 35)
    val secondaryText = if (dark) android.graphics.Color.rgb(133, 141, 152) else android.graphics.Color.rgb(98, 107, 118)
    return Triple(background, primaryText, secondaryText)
}

private data class WidgetEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean, val calendarId: Long)

private object WidgetData {
    fun events(context: Context, from: LocalDate, until: LocalDate): List<WidgetEvent> {
        val start = from.atStartOfDay(widgetZone).toInstant().toEpochMilli()
        val end = until.atStartOfDay(widgetZone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(start.toString()).appendPath(end.toString()).build()
        val result = mutableListOf<WidgetEvent>()
        try {
            context.contentResolver.query(
                uri,
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID),
                null, null, CalendarContract.Instances.BEGIN + " ASC"
            )?.use { cursor ->
                val title = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val begin = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val finish = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDay = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val calendarId = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val settings = AppSettings.load(context)
                while (cursor.moveToNext()) {
                    val item = WidgetEvent(
                        cursor.getString(title)?.takeIf { it.isNotBlank() } ?: "Sin título",
                        cursor.getLong(begin), cursor.getLong(finish), cursor.getInt(allDay) != 0,
                        cursor.getLong(calendarId)
                    )
                    if (settings.visibleCalendarIds == null || item.calendarId in settings.visibleCalendarIds) {
                        result += item
                    }
                }
            }
        } catch (_: SecurityException) {
            // The user may not have granted calendar access yet.
        } catch (_: Exception) {
            // Widgets should remain usable even if a calendar provider is unavailable.
        }
        return result
    }

    fun birthdays(context: Context, from: LocalDate, days: Int, count: Int): List<Pair<ContactBirthday, LocalDate>> {
        if (!AppSettings.load(context).showBirthdays) return emptyList()
        return try {
            ContactsRepository(context).birthdays().mapNotNull { birthday ->
                (from.year..(from.year + 8)).firstNotNullOfOrNull { year ->
                    try {
                        LocalDate.of(year, birthday.month, birthday.day).takeIf {
                            !it.isBefore(from) && !it.isAfter(from.plusDays(days.toLong()))
                        }
                    } catch (_: java.time.DateTimeException) { null }
                }?.let { birthday to it }
            }.sortedBy { it.second }.take(count)
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object WidgetUpdater {
    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        listOf(MonthCalendarWidgetProvider(), AgendaWidgetProvider(),
            BirthdayWidgetProvider()).forEach { provider ->
            provider.refresh(context, manager)
        }
    }
}

abstract class BaseCalendarWidgetProvider : AppWidgetProvider() {
    protected abstract fun createViews(context: Context, appWidgetId: Int): RemoteViews

    fun refresh(context: Context, manager: AppWidgetManager = AppWidgetManager.getInstance(context)) {
        val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
        if (ids.isNotEmpty()) onUpdate(context, manager, ids)
    }

    protected open fun configureActions(context: Context, views: RemoteViews, appWidgetId: Int) {}

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        CalendarWidgetRefreshWorker.ensureScheduled(context)
        appWidgetIds.forEach { appWidgetId ->
            val views = createViews(context, appWidgetId)
            val opacity = context.getSharedPreferences(WidgetConfigActivity.PREFS, Context.MODE_PRIVATE)
                .getInt(WidgetConfigActivity.opacityKey(appWidgetId), 88)
            val alpha = opacity.coerceIn(0, 100) * 255 / 100
            val settings = AppSettings.load(context)
            val (background, primaryText, secondaryText) = widgetPalette(context, settings)
            val accent = widgetAccent(settings)
            views.setInt(R.id.widget_root, "setBackgroundColor", android.graphics.Color.argb(
                alpha, android.graphics.Color.red(background), android.graphics.Color.green(background),
                android.graphics.Color.blue(background)))
            listOf(R.id.widget_list_title, R.id.widget_month_title, R.id.widget_configure).forEach {
                runCatching { views.setTextColor(it, primaryText) }
            }
            listOf(R.id.widget_list_subtitle, R.id.widget_list_empty, R.id.widget_month_hint).forEach {
                runCatching { views.setTextColor(it, secondaryText) }
            }
            listOf(R.id.widget_add_event, R.id.widget_add_day, R.id.widget_add_reminder,
                R.id.widget_refresh).forEach {
                runCatching { views.setTextColor(it, accent) }
            }
            val widgetPrefs = context.getSharedPreferences(WidgetConfigActivity.PREFS, Context.MODE_PRIVATE)
            val fontSize = widgetPrefs.getInt(
                WidgetConfigActivity.fontSizeKey(appWidgetId), WidgetConfigActivity.DEFAULT_FONT_SIZE
            ).coerceIn(WidgetConfigActivity.MIN_FONT_SIZE, WidgetConfigActivity.MAX_FONT_SIZE)
            views.setTextViewTextSize(R.id.widget_list_title, android.util.TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
            views.setTextViewTextSize(R.id.widget_list_subtitle, android.util.TypedValue.COMPLEX_UNIT_SP, (fontSize - 2).coerceAtLeast(8).toFloat())
            views.setTextViewTextSize(R.id.widget_list_empty, android.util.TypedValue.COMPLEX_UNIT_SP, (fontSize - 2).coerceAtLeast(8).toFloat())
            val openApp = PendingIntent.getActivity(
                context, appWidgetId, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            val configureIntent = Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            val configurePending = PendingIntent.getActivity(
                context, appWidgetId * 10 + 9, configureIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_configure, configurePending)
            configureActions(context, views, appWidgetId)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}

class MonthCalendarWidgetProvider : BaseCalendarWidgetProvider() {
    companion object {
        private const val ACTION_PREVIOUS = "es.calendario.personal.MONTH_PREVIOUS"
        private const val ACTION_NEXT = "es.calendario.personal.MONTH_NEXT"
        private const val ACTION_TODAY = "es.calendario.personal.MONTH_TODAY"
        private const val MONTH_PREFS = "month_widget_navigation"
        private const val MONTH_KEY = "displayed_month"
    }

    private fun displayedMonth(context: Context): YearMonth {
        val saved = context.getSharedPreferences(MONTH_PREFS, Context.MODE_PRIVATE)
            .getString(MONTH_KEY, null)
        return runCatching { saved?.let { YearMonth.parse(it) } ?: YearMonth.now() }
            .getOrDefault(YearMonth.now())
    }

    override fun configureActions(context: Context, views: RemoteViews, appWidgetId: Int) {
        fun navigationPending(action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, MonthCalendarWidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(context, appWidgetId * 10 + requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        views.setOnClickPendingIntent(R.id.widget_month_previous, navigationPending(ACTION_PREVIOUS, 4))
        views.setOnClickPendingIntent(R.id.widget_month_next, navigationPending(ACTION_NEXT, 5))
        views.setOnClickPendingIntent(R.id.widget_month_today, navigationPending(ACTION_TODAY, 6))
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PREVIOUS, ACTION_NEXT, ACTION_TODAY -> {
                val prefs = context.getSharedPreferences(MONTH_PREFS, Context.MODE_PRIVATE)
                val month = displayedMonth(context)
                val target = when (intent.action) {
                    ACTION_PREVIOUS -> month.minusMonths(1)
                    ACTION_NEXT -> month.plusMonths(1)
                    else -> YearMonth.now()
                }
                prefs.edit().putString(MONTH_KEY, target.toString()).apply()
                refresh(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun createViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_month)
        val month = displayedMonth(context)
        val settings = AppSettings.load(context)
        val accent = widgetAccent(settings)
        val (_, primaryText, secondaryText) = widgetPalette(context, settings)
        val events = WidgetData.events(context, month.atDay(1), month.plusMonths(1).atDay(1))
        val eventDays = events.map { java.time.Instant.ofEpochMilli(it.begin).atZone(widgetZone).toLocalDate().dayOfMonth }.toSet()
        views.setTextColor(R.id.widget_month_previous, accent)
        views.setTextColor(R.id.widget_month_next, accent)
        views.setTextColor(R.id.widget_month_today, accent)
        views.setTextViewText(R.id.widget_month_today, "Hoy")
        views.setTextViewText(R.id.widget_month_title,
            month.month.getDisplayName(TextStyle.FULL, widgetLocale).replaceFirstChar { it.uppercase() } + " " + month.year)
        views.setTextColor(R.id.widget_month_title, accent)
        views.removeAllViews(R.id.widget_month_days)

        val firstDay = settings.firstDayOfWeek
        val weekdayIds = intArrayOf(R.id.widget_weekday_0, R.id.widget_weekday_1, R.id.widget_weekday_2,
            R.id.widget_weekday_3, R.id.widget_weekday_4, R.id.widget_weekday_5, R.id.widget_weekday_6)
        val weekdayLabels = listOf("L", "M", "X", "J", "V", "S", "D")
        weekdayIds.forEachIndexed { index, id ->
            views.setTextViewText(id, weekdayLabels[(firstDay - 1 + index) % 7])
            views.setTextColor(id, secondaryText)
        }
        val offset = (month.atDay(1).dayOfWeek.value - firstDay + 7) % 7
        repeat(6) { week ->
            val row = RemoteViews(context.packageName, R.layout.widget_month_week)
            repeat(7) { dayOfWeek ->
                val index = week * 7 + dayOfWeek
                val day = index - offset + 1
                val cell = RemoteViews(context.packageName, R.layout.widget_month_day)
                if (day in 1..month.lengthOfMonth()) {
                    val marker = if (day in eventDays) " ·" else ""
                    cell.setTextViewText(R.id.widget_month_day_text, "$day$marker")
                    if (LocalDate.now() == month.atDay(day)) {
                        cell.setInt(R.id.widget_month_day_text, "setBackgroundResource", R.drawable.widget_today_background)
                        cell.setTextColor(R.id.widget_month_day_text, android.graphics.Color.WHITE)
                        cell.setInt(R.id.widget_month_day_text, "setBackgroundColor", accent)
                    } else {
                        cell.setTextColor(R.id.widget_month_day_text, primaryText)
                    }
                } else {
                    cell.setTextViewText(R.id.widget_month_day_text, "")
                }
                row.addView(R.id.widget_month_week_row, cell)
            }
            views.addView(R.id.widget_month_days, row)
        }
        views.setTextViewText(R.id.widget_month_hint,
            if (events.isEmpty()) "Pulsa para abrir tu calendario" else "• Días con eventos")
        views.setTextColor(R.id.widget_month_hint, secondaryText)
        return views
    }
}

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdater.refresh(context)
    }
}

class AgendaWidgetProvider : BaseCalendarWidgetProvider() {
    override fun configureActions(context: Context, views: RemoteViews, appWidgetId: Int) {
        val now = System.currentTimeMillis()
        val start = java.time.Instant.ofEpochMilli(now).atZone(widgetZone)
            .withSecond(0).withNano(0).plusMinutes(5).toInstant().toEpochMilli()
        val duration = AppSettings.load(context).defaultDurationMinutes.coerceAtLeast(15)
        val eventIntent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + duration * 60_000L)
        fun activityPending(code: Int, intent: Intent) = PendingIntent.getActivity(
            context, appWidgetId * 10 + code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_add_event, activityPending(1, eventIntent))
        val refresh = Intent(context, WidgetRefreshReceiver::class.java)
        views.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(
            context, appWidgetId * 10 + 7, refresh,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ))
    }

    override fun createViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        val today = LocalDate.now()
        val settings = AppSettings.load(context)
        val (_, primaryText, secondaryText) = widgetPalette(context, settings)
        val accent = widgetAccent(settings)
        val fontSize = context.getSharedPreferences(WidgetConfigActivity.PREFS, Context.MODE_PRIVATE)
            .getInt(WidgetConfigActivity.fontSizeKey(appWidgetId), WidgetConfigActivity.DEFAULT_FONT_SIZE)
            .coerceIn(WidgetConfigActivity.MIN_FONT_SIZE, WidgetConfigActivity.MAX_FONT_SIZE)
        views.setTextViewText(R.id.widget_date_number, today.dayOfMonth.toString())
        views.setTextViewText(R.id.widget_list_title,
            today.dayOfWeek.getDisplayName(TextStyle.FULL, widgetLocale).replaceFirstChar { it.uppercase(widgetLocale) })
        views.setTextViewText(R.id.widget_list_subtitle,
            today.month.getDisplayName(TextStyle.FULL, widgetLocale).replaceFirstChar { it.uppercase(widgetLocale) })
        views.setTextColor(R.id.widget_date_number, primaryText)
        views.setTextColor(R.id.widget_list_title, primaryText)
        views.setTextColor(R.id.widget_list_subtitle, secondaryText)
        views.setTextColor(R.id.widget_list_empty, secondaryText)
        views.setTextColor(R.id.widget_add_event, primaryText)
        views.setTextColor(R.id.widget_refresh, primaryText)
        views.setViewVisibility(R.id.widget_action_buttons, android.view.View.GONE)
        views.removeAllViews(R.id.widget_list_items)

        data class AgendaRow(
            val date: LocalDate,
            val title: String,
            val detail: String,
            val birthday: ContactBirthday? = null
        )
        val until = today.plusDays(settings.widgetDays.toLong())
        val rows = mutableListOf<AgendaRow>()
        WidgetData.events(context, today, until.plusDays(1)).forEach { event ->
            val date = java.time.Instant.ofEpochMilli(event.begin).atZone(widgetZone).toLocalDate()
            val time = if (event.allDay) "Todo el día" else
                java.time.Instant.ofEpochMilli(event.begin).atZone(widgetZone).format(DateTimeFormatter.ofPattern("HH:mm"))
            rows += AgendaRow(date, event.title, time)
        }
        WidgetData.birthdays(context, today, settings.widgetDays, settings.widgetEventCount).forEach { (birthday, date) ->
            rows += AgendaRow(date, birthday.name, "Cumpleaños", birthday)
        }
        val ordered = rows.sortedWith(compareBy<AgendaRow> { it.date }.thenBy { it.birthday == null }.thenBy { it.title })
            .take(settings.widgetEventCount.coerceAtLeast(1))
        if (ordered.isEmpty()) {
            views.setTextViewText(R.id.widget_list_empty, "Ningún evento")
            views.setViewVisibility(R.id.widget_list_empty, android.view.View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_list_empty, android.view.View.GONE)
            ordered.groupBy { it.date }.toSortedMap().forEach { (date, dayRows) ->
                val section = RemoteViews(context.packageName, R.layout.widget_list_section)
                val label = when (date) {
                    today -> "Hoy"
                    today.plusDays(1) -> "Mañana"
                    else -> date.format(DateTimeFormatter.ofPattern("d MMM", widgetLocale))
                        .replaceFirstChar { it.uppercase(widgetLocale) }
                }
                section.setTextViewText(R.id.widget_section_title, label)
                section.setTextViewTextSize(R.id.widget_section_title, android.util.TypedValue.COMPLEX_UNIT_SP, (fontSize - 2).coerceAtLeast(8).toFloat())
                section.setTextColor(R.id.widget_section_title, secondaryText)
                section.setTextColor(R.id.widget_section_add, secondaryText)
                val begin = date.atTime(9, 0).atZone(widgetZone).toInstant().toEpochMilli()
                val duration = AppSettings.load(context).defaultDurationMinutes.coerceAtLeast(15)
                val addIntent = Intent(Intent.ACTION_INSERT)
                    .setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + duration * 60_000L)
                    .putExtra(CalendarContract.Events.ALL_DAY, false)
                val addPending = PendingIntent.getActivity(
                    context, appWidgetId * 1000 + date.toEpochDay().toInt(),
                    addIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                section.setOnClickPendingIntent(R.id.widget_section_add, addPending)
                views.addView(R.id.widget_list_items, section)

                dayRows.forEach { row ->
                    val item = RemoteViews(context.packageName, R.layout.widget_list_item)
                    item.setTextViewText(R.id.widget_item_title,
                        row.birthday?.ageOn(date)?.let { "${row.title} ($it)" } ?: row.title)
                    item.setTextColor(R.id.widget_item_title, primaryText)
                    item.setTextViewTextSize(R.id.widget_item_title, android.util.TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
                    item.setTextViewText(R.id.widget_item_detail, row.detail)
                    item.setTextViewTextSize(R.id.widget_item_detail, android.util.TypedValue.COMPLEX_UNIT_SP, (fontSize - 4).coerceAtLeast(8).toFloat())
                    item.setTextColor(R.id.widget_item_detail, secondaryText)
                    if (row.birthday != null) {
                        val photo = contactPhoto(context, row.birthday.contactId)
                        if (photo != null) {
                            item.setImageViewBitmap(R.id.widget_item_avatar, photo)
                        } else {
                            item.setImageViewResource(R.id.widget_item_avatar, android.R.drawable.sym_def_app_icon)
                        }
                        item.setViewVisibility(R.id.widget_item_avatar, android.view.View.VISIBLE)
                    } else {
                        item.setViewVisibility(R.id.widget_item_avatar, android.view.View.GONE)
                    }
                    views.addView(R.id.widget_list_items, item)
                }
            }
        }
        return views
    }

    private fun contactPhoto(context: Context, contactId: Long): android.graphics.Bitmap? {
        return try {
            val uri = android.content.ContentUris.withAppendedId(
                android.provider.ContactsContract.Contacts.CONTENT_URI, contactId
            )
            android.provider.ContactsContract.Contacts.openContactPhotoInputStream(
                context.contentResolver, uri, true
            )?.use { stream -> android.graphics.BitmapFactory.decodeStream(stream) }
        } catch (_: Exception) { null }
    }
}

class BirthdayWidgetProvider : BaseCalendarWidgetProvider() {
    override fun createViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        val today = LocalDate.now()
        views.setTextViewText(R.id.widget_date_number, today.dayOfMonth.toString())
        views.setTextViewText(R.id.widget_list_title,
            today.dayOfWeek.getDisplayName(TextStyle.FULL, widgetLocale).replaceFirstChar { it.uppercase(widgetLocale) })
        views.setTextViewText(R.id.widget_list_subtitle, "Cumpleaños")
        views.setViewVisibility(R.id.widget_action_buttons, android.view.View.GONE)
        views.setViewVisibility(R.id.widget_add_event, android.view.View.GONE)
        views.setViewVisibility(R.id.widget_refresh, android.view.View.GONE)
        views.removeAllViews(R.id.widget_list_items)
        val settings = AppSettings.load(context)
        val (_, primaryText, secondaryText) = widgetPalette(context, settings)
        views.setTextColor(R.id.widget_date_number, primaryText)
        views.setTextColor(R.id.widget_list_title, primaryText)
        views.setTextColor(R.id.widget_list_subtitle, secondaryText)
        views.setTextColor(R.id.widget_list_empty, secondaryText)
        val fontSize = context.getSharedPreferences(WidgetConfigActivity.PREFS, Context.MODE_PRIVATE)
            .getInt(WidgetConfigActivity.fontSizeKey(appWidgetId), WidgetConfigActivity.DEFAULT_FONT_SIZE)
            .coerceIn(WidgetConfigActivity.MIN_FONT_SIZE, WidgetConfigActivity.MAX_FONT_SIZE)
        val birthdays = WidgetData.birthdays(context, today, settings.widgetDays, settings.widgetEventCount)
        if (birthdays.isEmpty()) {
            views.setTextViewText(R.id.widget_list_empty,
                if (!settings.showBirthdays) "Cumpleaños desactivados en Ajustes"
                else "Activa el permiso de Contactos en la app")
            views.setViewVisibility(R.id.widget_list_empty, android.view.View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_list_empty, android.view.View.GONE)
            birthdays.forEach { (birthday, date) ->
                val item = RemoteViews(context.packageName, R.layout.widget_list_item)
                val age = birthday.ageOn(date)?.let { " ($it)" }.orEmpty()
                item.setTextViewText(R.id.widget_item_title, birthday.name + age)
                item.setTextColor(R.id.widget_item_title, primaryText)
                item.setTextViewTextSize(R.id.widget_item_title, android.util.TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
                item.setTextViewText(R.id.widget_item_detail, "Cumpleaños")
                item.setTextViewTextSize(R.id.widget_item_detail, android.util.TypedValue.COMPLEX_UNIT_SP, (fontSize - 4).coerceAtLeast(8).toFloat())
                item.setTextColor(R.id.widget_item_detail, secondaryText)
                val uri = android.content.ContentUris.withAppendedId(
                    android.provider.ContactsContract.Contacts.CONTENT_URI, birthday.contactId
                )
                val photo = try {
                    android.provider.ContactsContract.Contacts.openContactPhotoInputStream(
                        context.contentResolver, uri, true
                    )?.use { android.graphics.BitmapFactory.decodeStream(it) }
                } catch (_: Exception) { null }
                if (photo != null) item.setImageViewBitmap(R.id.widget_item_avatar, photo)
                else item.setImageViewResource(R.id.widget_item_avatar, android.R.drawable.sym_def_app_icon)
                item.setViewVisibility(R.id.widget_item_avatar, android.view.View.VISIBLE)
                views.addView(R.id.widget_list_items, item)
            }
        }
        return views
    }
}
