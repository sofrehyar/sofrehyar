package ir.sofrehyar.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ir.sofrehyar.app.R
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.JalaliDate
import ir.sofrehyar.core.common.PersianDigits

/**
 * Month-grid picker in the Solar Hijri calendar, weeks starting on Saturday. Days outside
 * [minEpochDay]..[maxEpochDay] are shown but cannot be picked.
 */
@Composable
fun JalaliDatePickerDialog(
    title: String,
    initialEpochDay: Long,
    todayEpochDay: Long,
    minEpochDay: Long,
    maxEpochDay: Long,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val start = JalaliDate.fromEpochDay(initialEpochDay)
    var year by remember { mutableStateOf(start.year) }
    var month by remember { mutableStateOf(start.month) }
    var selected by remember { mutableLongStateOf(initialEpochDay) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .background(Palette.Card, RoundedCornerShape(18.dp))
                .padding(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                JalaliDate.fromEpochDay(selected).formatLong(),
                Modifier.padding(top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Green,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                // In RTL the right-hand chevron (shown first) goes back a month.
                val monthStart = JalaliDate(year, month, 1).toEpochDay()
                val monthEnd = monthStart + JalaliDate.monthLength(year, month) - 1
                IconButton(onClick = {
                    if (month == 1) { month = 12; year -= 1 } else month -= 1
                }, enabled = monthStart > minEpochDay, modifier = Modifier.size(TouchTarget)) {
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "ماه قبل")
                }
                Text(
                    "${JalaliDate.MONTH_NAMES[month - 1]} ${PersianDigits.toPersian(year)}",
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                )
                IconButton(onClick = {
                    if (month == 12) { month = 1; year += 1 } else month += 1
                }, enabled = monthEnd < maxEpochDay, modifier = Modifier.size(TouchTarget)) {
                    Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "ماه بعد")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("ش", "ی", "د", "س", "چ", "پ", "ج").forEachIndexed { i, d ->
                    Text(
                        d, Modifier.weight(1f).semantics { contentDescription = JalaliDate.WEEKDAY_NAMES[i] }, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = Palette.TextSecondary,
                    )
                }
            }
            val first = JalaliDate(year, month, 1)
            val offset = first.weekdayIndex
            val length = JalaliDate.monthLength(year, month)
            val cells = offset + length
            for (week in 0 until (cells + 6) / 7) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val day = week * 7 + col - offset + 1
                        Box(Modifier.weight(1f).heightIn(min = TouchTarget).aspectRatio(1f, matchHeightConstraintsFirst = false), contentAlignment = Alignment.Center) {
                            if (day in 1..length) {
                                val epoch = first.toEpochDay() + day - 1
                                val enabled = epoch in minEpochDay..maxEpochDay
                                val isSelected = epoch == selected
                                val isToday = epoch == todayEpochDay
                                val label = (if (isToday) "امروز، " else "") + JalaliDate.fromEpochDay(epoch).formatLong()
                                // The whole cell is the touch target (at least 48dp tall); the circle is decoration.
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clickable(enabled = enabled, role = Role.Button) { selected = epoch }
                                        .semantics {
                                            contentDescription = label
                                            this.selected = isSelected
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .then(
                                                when {
                                                    isSelected -> Modifier.background(Palette.Green, CircleShape)
                                                    isToday -> Modifier.border(1.dp, Palette.Green, CircleShape)
                                                    else -> Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            PersianDigits.toPersian(day),
                                            color = when {
                                                isSelected -> Palette.Card
                                                !enabled -> Palette.Border
                                                else -> Palette.Text
                                            },
                                            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextAction("انصراف", onDismiss, color = Palette.TextSecondary)
                PrimaryButton("تأیید", { onPick(selected) }, enabled = selected in minEpochDay..maxEpochDay)
            }
        }
    }
}
