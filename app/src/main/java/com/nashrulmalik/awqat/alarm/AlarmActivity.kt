@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.alarm

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nashrulmalik.awqat.EventReceiver
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.rememberFormats
import com.nashrulmalik.awqat.ui.rememberNow
import java.time.Instant

/** The ringing alarm, also over the lock screen. */
class AlarmActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val alarm by AlarmService.ringing.collectAsStateWithLifecycle()
            LaunchedEffect(alarm) { if (alarm == null) finish() }
            AwqatTheme {
                alarm?.let {
                    val now by rememberNow(Instant::now)
                    RingingScreen(
                        it, now,
                        snooze = { send(EventReceiver.ACTION_ALARM_SNOOZE) },
                        stop = { send(EventReceiver.ACTION_ALARM_STOP) },
                    )
                }
            }
        }
    }

    private fun send(action: String) = EventReceiver.intent(this, action).send()
}

@Composable
fun RingingScreen(alarm: PrayerAlarm, now: Instant, snooze: () -> Unit, stop: () -> Unit) {
    val context = LocalContext.current
    val formats = rememberFormats()
    val zone = SettingsStore.get(context).flow.collectAsStateWithLifecycle().value.place.zone
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Box(
                Modifier.size(144.dp).background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_alarm_fill), null, Modifier.size(72.dp), MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.height(32.dp))
            Text(
                formats.time(now.atZone(zone).toLocalTime()),
                style = MaterialTheme.typography.displayLargeEmphasized, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                AlarmController.title(context, formats, alarm),
                style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center,
            )
            if (alarm.label.isNotEmpty()) {
                Text(
                    AlarmController.describe(context, formats, alarm),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(64.dp))
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(stop, Modifier.fillMaxWidth().heightIn(min = 96.dp)) {
                    Text(stringResource(R.string.alarm_stop), style = MaterialTheme.typography.headlineSmallEmphasized)
                }
                Button(
                    snooze, Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface),
                ) {
                    Text(
                        stringResource(R.string.alarm_snooze) + " · " + formats.duration(AlarmController.SNOOZE_MINUTES),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                }
            }
        }
    }
}
