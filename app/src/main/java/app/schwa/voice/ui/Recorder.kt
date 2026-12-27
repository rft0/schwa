package app.schwa.voice.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.R
import app.schwa.voice.dictation.DictationResult
import app.schwa.voice.dictation.DictationState
import app.schwa.voice.graph

fun Context.canRecord() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/** Asks for the microphone, or opens the app's settings page once Android stops showing the question. */
@Composable
fun rememberMicrophoneRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val activity = LocalActivity.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val blocked = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        if (blocked) {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
            )
        }
        onResult(granted)
    }
    return { launcher.launch(Manifest.permission.RECORD_AUDIO) }
}

/** Without the microphone the bubble stays hidden, so this says why and offers to turn it on. */
@Composable
fun MicrophoneNotice() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.canRecord()) }
    // It can also change in Android's settings while the app is in the background.
    LifecycleResumeEffect(Unit) {
        allowed = context.canRecord()
        onPauseOrDispose {}
    }
    val ask = rememberMicrophoneRequest { allowed = it }
    if (allowed) return
    LinkRow(stringResource(R.string.mic_allow), stringResource(R.string.error_mic_permission), ask)
    Hairline()
}

/** The record button with its sound waves and status line. */
@Composable
fun Recorder(ready: Boolean, idleHint: String, onResult: (DictationResult) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val dictation = context.graph.dictation
    val state by dictation.state.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<Int?>(null) }

    val start = {
        message = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        dictation.start { result ->
            message = when (result) {
                is DictationResult.Done -> null
                DictationResult.NothingHeard -> R.string.nothing_heard_retry
                is DictationResult.Failed -> result.message
            }
            onResult(result)
        }
    }
    val askForMicrophone = rememberMicrophoneRequest { granted -> if (granted) start() }

    // Only this screen shows an in-app recording, so leaving it ends the recording.
    DisposableEffect(Unit) { onDispose { dictation.stop() } }

    val listening = state is DictationState.Listening
    val finishing = state is DictationState.Finishing

    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(if (listening) 44.dp else 24.dp), Alignment.Center) {
            if (listening) {
                SoundWaves({ dictation.level.value }, Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 40.dp))
            } else {
                Text(
                    if (finishing) stringResource(R.string.writing_it_down) else message?.let { stringResource(it) } ?: idleHint,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val label = stringResource(if (listening) R.string.stop else R.string.start_speaking)
        MicButton(
            listening = listening,
            enabled = ready && !finishing,
            onClick = {
                when {
                    listening -> dictation.stop()
                    context.canRecord() -> start()
                    else -> askForMicrophone()
                }
            },
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

/** What has been written so far while the user is still speaking. */
fun DictationState.partialText(): String? = when (this) {
    is DictationState.Listening -> text
    is DictationState.Finishing -> text
    DictationState.Idle -> null
}
