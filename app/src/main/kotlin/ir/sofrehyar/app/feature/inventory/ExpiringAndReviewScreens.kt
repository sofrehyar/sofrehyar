package ir.sofrehyar.app.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.ui.ChipText
import ir.sofrehyar.app.ui.Format
import ir.sofrehyar.app.ui.Tone
import ir.sofrehyar.app.ui.components.SmallAction
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.ProblemText
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.StatusChip
import ir.sofrehyar.app.ui.components.TextAction
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.domain.inventory.InventoryRow
import ir.sofrehyar.domain.inventory.ReviewAnswer
import ir.sofrehyar.core.common.PersianDigits

@Composable
fun ExpiringScreen(
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
    onRemove: (InventoryRow) -> Unit,
    onRemoveAllExpired: () -> Unit,
    vm: InventoryViewModel = hiltViewModel(),
) {
    val groups by vm.expiring.collectAsStateWithLifecycle()
    val rows by vm.allRows.collectAsStateWithLifecycle()
    var confirmAll by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar("نیاز به توجه", onBack = onBack)
        val g = groups
        if (g == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val noDateRisky = rows.orEmpty().filter { it.needsDateReminder }
        if (g.isEmpty && noDateRisky.isEmpty()) {
            EmptyState("فعلاً چیزی عجله ندارد", "هیچ ماده‌ای نزدیک انقضا یا تاریخ‌گذشته نیست.")
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val soon = g.lastDay + g.soon
            if (soon.isNotEmpty()) {
                item { SectionHeader("زودتر مصرف کنید", "این‌ها تا چند روز دیگر تاریخ دارند") }
                items(soon, key = { "s" + it.item.id }) { row ->
                    AppCard(onClick = { onOpenItem(row.item.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.name, style = MaterialTheme.typography.titleSmall)
                                Text(Format.subtitle(row), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                            }
                            Format.expiryChip(row)?.let { StatusChip(it) }
                        }
                    }
                }
            }
            if (g.expired.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.weight(1f)) { SectionHeader("تاریخش گذشته", "این‌ها در پیشنهاد غذا حساب نمی‌شوند") }
                        if (g.expired.size > 1) TextAction("حذف همه", { confirmAll = true }, color = Palette.RedText)
                    }
                }
                items(g.expired, key = { "e" + it.item.id }) { row ->
                    AppCard(border = Palette.RedBorder, onClick = { onOpenItem(row.item.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.name, style = MaterialTheme.typography.titleSmall)
                                Text(Format.subtitle(row), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                            }
                            row.daysToExpiry?.let { StatusChip(ChipText(Format.expiredSince(it), Tone.RED)) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            SmallAction("دورش انداختم", { onRemove(row) }, color = Palette.Text)
                            SmallAction("تمام شد", { onRemove(row) })
                        }
                    }
                }
            }
            if (noDateRisky.isNotEmpty()) {
                item { SectionHeader("بدون تاریخ") }
                items(noDateRisky, key = { "n" + it.item.id }) { row ->
                    AppCard(onClick = { onOpenItem(row.item.id) }, background = Palette.Divider, border = Palette.Divider) {
                        val opened = row.daysSinceOpened?.let { if (it == 0L) " امروز باز شده و" else " ${Format.daysAgo(it)} باز شده و" } ?: ""
                        Text(
                            "${row.name}$opened تاریخ انقضایش ثبت نشده. اگر روی بسته هست، ثبتش کنید.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextAction("ثبت تاریخ ←", { onOpenItem(row.item.id) })
                    }
                }
            }
        }
    }

    if (confirmAll) {
        val n = groups?.expired?.size ?: 0
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("${Format.count(n)} قلم تاریخ‌گذشته حذف شوند؟") },
            text = { Text("بعد از حذف، تا چند ثانیه می‌توانید بازگردانید.") },
            confirmButton = { TextButton(onClick = { onRemoveAllExpired(); confirmAll = false }) { Text("حذف", color = Palette.RedText) } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("انصراف") } },
        )
    }
}

@Composable
fun ReviewScreen(onBack: () -> Unit, onRemove: (InventoryRow) -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val queue by vm.queue.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val problems by vm.problems.collectAsStateWithLifecycle()
    var askAmount by remember { mutableStateOf<InventoryRow?>(null) }

    Column(Modifier.fillMaxSize()) {
        val q = queue
        TopBar("یک نگاه سریع", onBack = onBack, actions = {
            if (!q.isNullOrEmpty()) {
                Text(
                    "${PersianDigits.toPersian(total - q.size + 1)} از ${PersianDigits.toPersian(total)}",
                    Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.labelLarge, color = Palette.TextSecondary,
                )
            }
        })
        when {
            q == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            q.isEmpty() -> EmptyState(
                "همه را نگاه کردیم",
                if (total == 0) "فعلاً قلمی نیست که لازم باشد دوباره نگاهش کنید." else "موجودی به‌روز شد. ممنون!",
                action = { PrimaryButton("بازگشت به موجودی", onBack) },
            )
            else -> {
                val row = q.first()
                Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppCard {
                        val center = Modifier.fillMaxWidth()
                        Text(row.name, center, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                        Text(Format.subtitle(row), center, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, textAlign = TextAlign.Center)
                        Text("هنوز دارید؟", center.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                    PrimaryButton("بله، هنوز دارم", { vm.answer(row, ReviewAnswer.StillHave) }, Modifier.fillMaxWidth())
                    SecondaryButton("کم شده؛ مقدار را می‌گویم", { askAmount = row }, Modifier.fillMaxWidth())
                    // Through AppViewModel, so «بازگردانی» is offered like everywhere else.
                    SecondaryButton("تمام شد", { onRemove(row); vm.skip(row) }, Modifier.fillMaxWidth())
                    TextAction("بعداً", { vm.skip(row) }, color = Palette.TextSecondary)
                    problems.forEach { ProblemText(it.message) }
                    Text(
                        "قلم‌هایی که مدتی تأیید نشده‌اند، در پیشنهاد غذا با «مقدار نامشخص» حساب می‌شوند.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    askAmount?.let { row ->
        AmountDialog(
            title = "چقدر ${row.name} مانده؟",
            initial = null,
            units = MeasureUnit.forDimension(row.dimension),
            onDismiss = { askAmount = null },
            onSave = { q ->
                vm.answer(row, ReviewAnswer.Less(q))
                askAmount = null
            },
        )
    }
}
