package ir.sofrehyar.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.sofrehyar.app.R
import ir.sofrehyar.app.ui.ChipText
import ir.sofrehyar.app.ui.Tone
import ir.sofrehyar.app.ui.theme.Palette

/** Minimum touch target from the design system: 48dp (the board says ≥ 44px). */
val TouchTarget = 48.dp

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    border: Color = Palette.Border,
    background: Color = Palette.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(background, shape)
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content,
    )
}

@Composable
fun StatusChip(chip: ChipText, modifier: Modifier = Modifier) {
    val (bg, fg) = when (chip.tone) {
        Tone.RED -> Palette.RedBg to Palette.RedText
        Tone.AMBER -> Palette.AmberBg to Palette.AmberText
        Tone.NEUTRAL -> Palette.Divider to Palette.TextSecondary
    }
    Text(
        chip.text,
        modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        color = fg,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = TouchTarget),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Green),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = TouchTarget),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Palette.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Palette.Card, contentColor = Palette.Green),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Palette.RedBorder),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Palette.RedBg, contentColor = Palette.RedText),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** A small text action, still with a full 48dp touch target. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Palette.Green) {
    Box(
        modifier
            .heightIn(min = TouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = MaterialTheme.typography.labelLarge) }
}

/** Single-choice chips (storage place, units, quick dates). */
@Composable
fun <T> ChoiceChips(
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((value, label) in options) {
            val isSelected = value == selected
            val shape = RoundedCornerShape(50)
            Box(
                Modifier
                    .heightIn(min = TouchTarget)
                    .semantics { this.selected = isSelected }
                    .clickable(role = Role.RadioButton) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    Modifier
                        .background(if (isSelected) Palette.GreenSoft else Palette.Card, shape)
                        .border(1.dp, if (isSelected) Palette.Green else Palette.Border, shape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    color = if (isSelected) Palette.Green else Palette.Text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget)) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "بازگشت")
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title,
            Modifier.weight(1f).padding(horizontal = 4.dp),
            style = MaterialTheme.typography.headlineSmall,
        )
        actions()
    }
}

@Composable
fun FieldLabel(text: String, optional: Boolean = false) {
    Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        if (optional) {
            Text(
                " (اختیاری)",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color = Palette.TextSecondary) {
    Text(text, modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
fun ProblemText(text: String) {
    Text(
        text,
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(Palette.RedBg, RoundedCornerShape(10.dp))
            .padding(10.dp)
            .semantics { contentDescription = "خطا: $text" },
        style = MaterialTheme.typography.bodySmall,
        color = Palette.RedText,
    )
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.TextSecondary)
        if (action != null) {
            Spacer(Modifier.heightIn(min = 8.dp))
            action()
        }
    }
}

val ScreenPadding = PaddingValues(horizontal = 16.dp)
