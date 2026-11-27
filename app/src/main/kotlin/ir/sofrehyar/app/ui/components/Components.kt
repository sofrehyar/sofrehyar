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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextAlign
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
    ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Palette.RedText),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Palette.Card, contentColor = Palette.RedText),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

/** A small text action, still with a full 48dp touch target. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Palette.Green) {
    Box(
        modifier
            .heightIn(min = TouchTarget)
            .widthIn(min = TouchTarget)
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
    /** Filters use a filled dark chip, as in the design; form choices use the soft one. */
    filled: Boolean = false,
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
                        .background(
                            when {
                                isSelected && filled -> Palette.Green
                                isSelected -> Palette.GreenSoft
                                else -> Palette.Card
                            },
                            shape,
                        )
                        .border(1.dp, if (isSelected) Palette.Green else Palette.InputBorder, shape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    color = when {
                        isSelected && filled -> Palette.Card
                        isSelected -> Palette.Green
                        else -> Palette.Text
                    },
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
            .semantics {
                contentDescription = "خطا: $text"
                liveRegion = LiveRegionMode.Polite
            },
        style = MaterialTheme.typography.bodySmall,
        color = Palette.RedText,
    )
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.TextSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.heightIn(min = 8.dp))
            action()
        }
    }
}

val ScreenPadding = PaddingValues(horizontal = 16.dp)

/** Small outlined action that sits inline in a row but still has a 48dp touch target. */
@Composable
fun SmallAction(text: String, onClick: () -> Unit, color: Color = Palette.Green, borderColor: Color = Palette.InputBorder) {
    Box(
        Modifier
            .heightIn(min = TouchTarget)
            .widthIn(min = TouchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Fixed action bar at the bottom of a form, above the keyboard. */
@Composable
fun BottomActions(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Palette.Card)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 1.dp).background(Palette.Border))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * One line of a list. The marker is a short bar, not «•»: next to Persian digits a dot reads
 * as a zero («• ۴» looks like «۴۰»).
 */
@Composable
fun ListLine(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Palette.TextSecondary,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
) {
    Row(modifier, verticalAlignment = Alignment.Top) {
        Box(
            Modifier.padding(top = 9.dp).size(width = 8.dp, height = 2.dp)
                .background(color.copy(alpha = 0.6f), RoundedCornerShape(1.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = style, color = color)
    }
}

/**
 * «انتخاب سریع چند ماده»: a full-width card, not a text link, so it reads as a control.
 * Owner feedback: the earlier small link had to be hunted for.
 */
@Composable
fun QuickPickCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(Palette.GreenSoft, RoundedCornerShape(14.dp))
            .border(1.dp, Palette.Green, RoundedCornerShape(14.dp))
            .clickable(onClickLabel = "باز کردن انتخاب سریع", role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_checklist), contentDescription = null, tint = Palette.Green, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("انتخاب سریع چند ماده", style = MaterialTheme.typography.titleSmall, color = Palette.Green)
            Text("از مواد رایج تیک بزنید؛ بدون مقدار و تاریخ", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
        }
        Text("←", style = MaterialTheme.typography.titleMedium, color = Palette.Green)
    }
}
