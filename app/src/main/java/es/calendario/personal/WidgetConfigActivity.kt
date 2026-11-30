package es.calendario.personal

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class WidgetConfigActivity : Activity() {
    companion object {
        const val PREFS = "calendar_widget_preferences"
        fun opacityKey(widgetId: Int) = "widget_opacity_$widgetId"
        fun fontSizeKey(widgetId: Int) = "widget_font_size_$widgetId"
        const val DEFAULT_FONT_SIZE = 15
        const val MIN_FONT_SIZE = 10
        const val MAX_FONT_SIZE = 22
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val currentOpacity = prefs.getInt(opacityKey(widgetId), 88)
        val currentFont = prefs.getInt(fontSizeKey(widgetId), DEFAULT_FONT_SIZE)
            .coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 20)
        }
        val title = TextView(this).apply {
            text = "Apariencia del widget"
            textSize = 20f
        }
        val opacityValue = TextView(this).apply {
            text = "Opacidad: $currentOpacity%"
            textSize = 16f
            setPadding(0, 22, 0, 8)
        }
        val opacitySeek = SeekBar(this).apply {
            max = 100
            progress = currentOpacity
        }
        opacitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                opacityValue.text = "Opacidad: $progress%"
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val fontValue = TextView(this).apply {
            text = "Tamaño de letra: $currentFont sp"
            textSize = 16f
            setPadding(0, 18, 0, 8)
        }
        val fontSeek = SeekBar(this).apply {
            min = MIN_FONT_SIZE
            max = MAX_FONT_SIZE
            progress = currentFont
        }
        fontSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                fontValue.text = "Tamaño de letra: $progress sp"
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val help = TextView(this).apply {
            text = "Ajusta la transparencia y el tamaño de letra de este widget. Puedes volver aquí cuando quieras."
            textSize = 13f
            setPadding(0, 8, 0, 20)
        }
        val save = Button(this).apply {
            text = "Guardar widget"
            setOnClickListener {
                prefs.edit()
                    .putInt(opacityKey(widgetId), opacitySeek.progress)
                    .putInt(fontSizeKey(widgetId), fontSeek.progress)
                    .apply()
                WidgetUpdater.refresh(this@WidgetConfigActivity)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
            }
        }
        root.addView(title)
        root.addView(opacityValue)
        root.addView(opacitySeek)
        root.addView(fontValue)
        root.addView(fontSeek)
        root.addView(help)
        root.addView(save)
        setContentView(root)
    }
}
