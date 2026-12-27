package app.schwa.voice.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.schwa.voice.R
import java.util.Locale
import kotlinx.coroutines.delay

val Edge = 24.dp

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        // Ink rather than the accent, which belongs to the microphone.
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.onBackground,
            contentColor = colors.background,
            disabledContainerColor = colors.surfaceContainer,
            disabledContentColor = colors.onSurfaceVariant,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        border = if (filled) null else BorderStroke(1.dp, colors.outline),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (filled) colors.onBackground else colors.surfaceContainerHigh,
            contentColor = if (filled) colors.background else colors.onBackground,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelMedium) }
}

@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) { Text(text, style = MaterialTheme.typography.labelMedium) }
}

@Composable
fun IconAction(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(icon), label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BackHeader(title: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        IconAction(R.drawable.ic_arrow_left, stringResource(R.string.back), onBack, Modifier.padding(start = 12.dp, top = 8.dp))
        Text(
            title,
            Modifier.padding(start = Edge, end = Edge, top = 8.dp, bottom = 20.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) =
    HorizontalDivider(modifier, thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.padding(horizontal = Edge).semantics { heading() },
    style = MaterialTheme.typography.titleLarge,
)

@Composable
fun LinkRow(title: String, detail: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Edge, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, detail, Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
fun SwitchRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Edge, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, detail, Modifier.weight(1f))
        Switch(
            checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.onBackground,
                checkedThumbColor = colors.background,
                uncheckedTrackColor = Color.Transparent,
                uncheckedThumbColor = colors.outline,
                uncheckedBorderColor = colors.outline,
            ),
        )
    }
}

/** A row of choices where exactly one is picked. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(colors.surfaceContainer).padding(3.dp).selectableGroup(),
        Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val picked = value == selected
            Box(
                Modifier.weight(1f).clip(shape)
                    .then(
                        if (picked) Modifier.background(colors.surfaceContainerHigh).border(1.dp, colors.outline, shape)
                        else Modifier,
                    )
                    .selectable(picked, role = Role.RadioButton) { onPick(value) }
                    .heightIn(min = 44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelMedium,
                    color = if (picked) colors.onBackground else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RowText(title: String, detail: String?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    maxLines: Int = 1,
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(),
        singleLine = maxLines == 1,
        maxLines = maxLines,
        textStyle = style.copy(color = colors.onBackground),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        decorationBox = { inner ->
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(painterResource(icon), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant)
                    inner()
                }
            }
        },
    )
}

/** The language the app's own texts are shown in right now. */
@Composable
fun uiLocale(): Locale {
    val tag = stringResource(R.string.ui_locale)
    return remember(tag) { Locale.forLanguageTag(tag) }
}

/** One option in a list where a single one is picked. */
@Composable
fun PickRow(title: String, detail: String?, picked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(picked, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Edge, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        RowText(title, detail, Modifier.weight(1f))
        if (picked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp))
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(fraction, label = "progress")
    val track = MaterialTheme.colorScheme.outlineVariant
    val fill = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().heightIn(min = 4.dp)) {
        val y = size.height / 2
        val stroke = 4.dp.toPx()
        val start = stroke / 2
        val end = size.width - stroke / 2
        drawLine(track, Offset(start, y), Offset(end, y), stroke, StrokeCap.Round)
        if (shown > 0f) drawLine(fill, Offset(start, y), Offset(start + (end - start) * shown, y), stroke, StrokeCap.Round)
    }
}

/** Bars that follow the voice. The newest sound enters on the right. */
@Composable
fun SoundWaves(level: () -> Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val levels = remember { mutableStateListOf(*Array(BARS) { 0f }) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(55)
            levels.removeAt(0)
            levels.add(level())
        }
    }
    Canvas(modifier) {
        val step = size.width / BARS
        val stroke = (step * 0.46f).coerceAtMost(5.dp.toPx())
        levels.forEachIndexed { i, value ->
            val height = (size.height - stroke) * value * value + 1f
            val x = step * (i + 0.5f)
            // Older sounds fade out towards the left.
            val alpha = 0.25f + 0.75f * i / BARS
            drawLine(
                color.copy(alpha = alpha),
                Offset(x, (size.height - height) / 2), Offset(x, (size.height + height) / 2),
                stroke, StrokeCap.Round,
            )
        }
    }
}

private const val BARS = 36

@Composable
fun MicButton(listening: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.size(76.dp).clip(CircleShape)
            .background(if (enabled) colors.surfaceContainerHigh else colors.surfaceContainer)
            .border(1.dp, if (listening) colors.primary else colors.outline, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) colors.primary else colors.onSurfaceVariant
        if (listening) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(tint))
        } else {
            Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(30.dp), tint = tint)
        }
    }
}
