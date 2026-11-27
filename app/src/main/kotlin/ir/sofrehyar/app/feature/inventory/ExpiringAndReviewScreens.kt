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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.ui.Format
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
import ir.sofrehyar.core.common.Quantity

@Composable
fun ExpiringScreen(
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
    onRemove: (InventoryRow) -> Unit,
    onRemoveAllExpired: () -> Unit,
    vm: InventoryViewModel = hiltViewModel(),
) {
    val groups by vm.expiring.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    var confirmAll by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar("زودتر مصرف کنید", onBack = onBack)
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
                item { SectionHeader("نزدیک به انقضا", "تا چند روز دیگر · قابل تغییر در تنظیمات") }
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
                            row.daysToExpiry?.let { Text(Format.expiredSince(it), style = MaterialTheme.typography.labelMedium, color = Palette.RedText) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextAction("دورش انداختم", { onRemove(row) }, color = Palette.RedText)
                            TextAction("تمام شد", { onRemove(row) })
                        }
                    }
                }
            }
            if (noDateRisky.isNotEmpty()) {
                item { SectionHeader("بدون تاریخ") }
                items(noDateRisky, key = { "n" + it.item.id }) { row ->
                    AppCard(onClick = { onOpenItem(row.item.id) }) {
                        val opened = row.daysSinceOpened?.let { " از ${Format.daysAgo(it)} باز شده و" } ?: ""
                        Text(
                            "${row.name}$opened تاریخ انقضا ندارد. وضعیتش را خودتان بررسی کنید؛ برنامه تاریخ را حدس نمی‌زند.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextAction("ثبت تاریخ", { onOpenItem(row.item.id) })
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
fun ReviewScreen(onBack: () -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val queue by vm.queue.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val problems by vm.problems.collectAsStateWithLifecycle()
    var askAmount by remember { mutableStateOf<InventoryRow?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar("یک نگاه سریع", onBack = onBack)
        val q = queue
        when {
            q == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            q.isEmpty() -> EmptyState(
                "همه را نگاه کردیم",
                if (total == 0) "فعلاً قلمی نیست که لازم باشد دوباره نگاهش کنید." else "موجودی به‌روز شد. ممنون!",
                action = { PrimaryButton("بازگشت به موجودی", onBack) },
            )
            else -> {
                val row = q.first()
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "${PersianDigits.toPersian(total - q.size + 1)} از ${PersianDigits.toPersian(total)}",
                        style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary,
                    )
                    AppCard {
                        Text(row.name, style = MaterialTheme.typography.headlineSmall)
                        Text(Format.subtitle(row), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                        Text("هنوز دارید؟", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                    }
                    PrimaryButton("بله، هنوز دارم", { vm.answer(row, ReviewAnswer.StillHave) }, Modifier.fillMaxWidth())
                    SecondaryButton("کم شده؛ مقدار را می‌گویم", { askAmount = row }, Modifier.fillMaxWidth())
                    SecondaryButton("تمام شد", { vm.answer(row, ReviewAnswer.Finished) }, Modifier.fillMaxWidth())
                    TextAction("بعداً", { vm.skip(row) }, color = Palette.TextSecondary)
                    problems.forEach { ProblemText(it.message) }
                    Hint("قلم‌هایی که مدتی تأیید نشده‌اند، در پیشنهاد غذا با «مقدار نامشخص» حساب می‌شوند.")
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
            onSave = { text, u ->
                val q = if (text.isBlank()) null else PersianDigits.parseAmount(text)?.let { Quantity(it, u) }
                vm.answer(row, ReviewAnswer.Less(q))
                askAmount = null
            },
        )
    }
}
