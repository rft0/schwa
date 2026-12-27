package app.schwa.voice.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.schwa.voice.BuildConfig
import app.schwa.voice.R

private const val GITHUB = "https://github.com/rft0/schwa"

private class Credit(val name: String, val license: String, val url: String)

/** The full licence texts of everything inside the app are in assets/licenses.txt. */
private val credits = listOf(
    Credit("NVIDIA Parakeet TDT 0.6B v3", "CC BY 4.0", "https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3"),
    Credit("OpenAI Whisper", "MIT", "https://github.com/openai/whisper"),
    Credit("Silero VAD", "MIT", "https://github.com/snakers4/silero-vad"),
    Credit("sherpa-onnx", "Apache 2.0", "https://github.com/k2-fsa/sherpa-onnx"),
    Credit("ONNX Runtime", "MIT", "https://github.com/microsoft/onnxruntime"),
    Credit("Literata", "SIL OFL 1.1", "https://github.com/googlefonts/literata"),
    Credit("Hanken Grotesk", "SIL OFL 1.1", "https://github.com/marcologous/hanken-grotesk"),
    Credit("Lucide", "ISC", "https://github.com/lucide-icons/lucide"),
)

/** The end of the settings page: the version, a link to the source code and a small way into the credits. */
@Composable
fun AboutFooter(onCredits: () -> Unit) {
    val links = LocalUriHandler.current
    Column(Modifier.padding(start = Edge, end = Edge, top = 32.dp, bottom = 24.dp)) {
        Text(
            "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // White in both themes, like GitHub's own buttons.
        OutlinedButton(
            onClick = { runCatching { links.openUri(GITHUB) } },
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1F2328)),
        ) {
            Icon(painterResource(R.drawable.ic_github), null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.source_code, stringResource(R.string.app_name)), style = MaterialTheme.typography.labelMedium)
        }
        Text(
            stringResource(R.string.credits),
            Modifier.clickable(onClick = onCredits).padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val links = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackHeader(stringResource(R.string.credits), onBack)
        credits.forEach { LinkRow(it.name, it.license) { runCatching { links.openUri(it.url) } } }
        Text(
            stringResource(R.string.credits_note),
            Modifier.padding(horizontal = Edge, vertical = 24.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
