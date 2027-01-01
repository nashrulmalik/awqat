package com.nashrulmalik.awqat.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nashrulmalik.awqat.applyTheme
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetOptionsStore
import com.nashrulmalik.awqat.refresh
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Sky
import com.nashrulmalik.awqat.ui.SkyTheme
import com.nashrulmalik.awqat.ui.WidgetEditor
import com.nashrulmalik.awqat.ui.fillScreen
import com.nashrulmalik.awqat.ui.rememberNow
import java.time.Instant

/** Edits one widget. The launcher opens it from the widget's own menu, and our settings do too. */
class WidgetEditActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        fillScreen()
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val kind = WidgetKind.placed(this).firstOrNull { it.second == id }?.first ?: return finish()
        // Before Android 12 the launcher opens this page for a new widget, and drops that without this answer.
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val store = WidgetOptionsStore(this)
        setContent {
            val settings by SettingsStore.get(this).flow.collectAsStateWithLifecycle()
            var own by remember { mutableStateOf(store[id]) }
            val now by rememberNow(Instant::now)
            val sky = if (settings.sky) remember(settings, now) { Sky.at(now, settings.schedule) } else null
            AwqatTheme {
                SkyTheme(sky) {
                    WidgetEditor(kind, kind.size(this, id), own ?: WidgetOptions(settings), own != null, now, ::finish) {
                        own = it
                        store[id] = it
                        refresh(this, foreground = true)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        refresh(this) // a new widget is not drawn before this page closes
    }

    companion object {
        fun intent(context: Context, id: Int): Intent =
            Intent(context, WidgetEditActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    }
}
