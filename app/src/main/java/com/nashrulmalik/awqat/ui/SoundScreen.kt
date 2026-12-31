@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import android.media.Ringtone
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.GetContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.alarm.Sound
import com.nashrulmalik.awqat.alarm.Sounds
import com.nashrulmalik.awqat.core.PrayerAlarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREVIEW_MILLIS = 15_000L

/** All sounds an alarm can have. A tap chooses one and lets the user hear it. */
@Composable
fun SoundScreen(sound: String?, onChange: (String?) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = close)

    var version by remember { mutableStateOf(0) }
    val own = remember(version) { Sounds.ofUser(context) }
    val phone by produceState(emptyList<Sound>()) { value = withContext(Dispatchers.IO) { Sounds.ofPhone(context) } }

    var heard by remember { mutableStateOf<Pair<String?, Ringtone>?>(null) }
    fun hush() {
        heard?.second?.stop()
        heard = null
    }
    fun choose(new: String?) {
        val again = heard?.first == new && heard != null
        hush()
        onChange(new)
        // A second tap only stops it.
        if (!again && new != PrayerAlarm.SILENT) heard = Sounds.play(context, new, loop = false)?.let { new to it }
    }
    LaunchedEffect(heard) {
        if (heard != null) {
            delay(PREVIEW_MILLIS) // some alarm sounds never end by themselves
            hush()
        }
    }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { hush() } }

    val failed = stringResource(R.string.sound_error)
    val add = rememberLauncherForActivityResult(GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val added = withContext(Dispatchers.IO) { Sounds.add(context, uri) }
            if (added == null) {
                Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
            } else {
                version++
                choose(added.uri)
            }
        }
    }

    LazyColumn(Modifier.page()) {
        item {
            IconButton(close, Modifier.padding(4.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.close)) }
            Text(
                stringResource(R.string.alarm_sound), Modifier.padding(horizontal = 20.dp, vertical = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineLargeEmphasized,
            )
        }
        item { Heading(R.string.sound_yours) }
        item {
            Line(R.drawable.ic_add, stringResource(R.string.sound_add), Modifier.clickable { runCatching { add.launch("audio/*") } }, strong = true)
        }
        items(own) { SoundLine(it.uri, it.title, sound, ::choose) {
            IconButton({
                if (sound == it.uri) {
                    hush()
                    onChange(null)
                }
                Sounds.remove(context, it)
                version++
            }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.alarm_delete) + " · " + it.title) }
        } }
        item { Heading(R.string.sound_phone) }
        item { SoundLine(PrayerAlarm.SILENT, stringResource(R.string.sound_silent), sound, ::choose, icon = R.drawable.ic_bell_off) }
        item { SoundLine(null, remember { Sounds.title(context, null) }.orEmpty(), sound, ::choose) }
        // Chosen in an earlier version, which let the phone's own list of sounds do this.
        if (sound != null && sound != PrayerAlarm.SILENT && phone.isNotEmpty() && (own + phone).none { it.uri == sound }) {
            item { Sounds.title(context, sound)?.let { SoundLine(sound, it, sound, ::choose) } }
        }
        items(phone) { SoundLine(it.uri, it.title, sound, ::choose) }
    }
}

@Composable
private fun Heading(text: Int) = Text(
    stringResource(text), Modifier.padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun SoundLine(
    uri: String?, title: String, chosen: String?, choose: (String?) -> Unit,
    icon: Int = R.drawable.ic_ringing, trailing: @Composable () -> Unit = {},
) {
    val on = uri == chosen
    Line(
        icon, title,
        Modifier.selectable(on, role = Role.RadioButton) { choose(uri) }
            .background(if (on) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent),
    ) {
        if (on) Icon(painterResource(R.drawable.ic_check_circle), null, Modifier.size(28.dp), MaterialTheme.colorScheme.primary)
        trailing()
    }
}

@Composable
private fun Line(icon: Int, title: String, modifier: Modifier, strong: Boolean = false, trailing: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(MaterialTheme.shapes.large).then(modifier)
        .heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 8.dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).background(
            if (strong) colors.primary else colors.secondaryContainer, if (strong) CircleShape else MaterialShapes.Cookie12Sided.toShape(),
        ),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(24.dp), if (strong) colors.onPrimary else colors.onSecondaryContainer) }
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    trailing()
}
