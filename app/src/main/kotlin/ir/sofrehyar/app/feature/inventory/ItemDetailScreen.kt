package ir.sofrehyar.app.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.ui.Format
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.BottomActions
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.app.ui.components.DangerButton
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.JalaliDatePickerDialog
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.ProblemText
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.StatusChip
import ir.sofrehyar.app.ui.components.TextAction
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.inventory.InventoryProblem
import ir.sofrehyar.domain.model.StorageType

private enum class DateField { EXPIRY, PURCHASE, OPENED }

@Composable
fun ItemDetailScreen(
    itemId: Long,
    onBack: () -> Unit,
    onRemove: (ir.sofrehyar.domain.inventory.InventoryRow) -> Unit,
    vm: ItemDetailViewModel = hiltViewModel(key = "item-$itemId"),
) {
    LaunchedEffect(itemId) { vm.load(itemId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val today = remember { vm.clock.todayEpochDay() }
    var editingAmount by remember { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf<DateField?>(null) }

    val row = s.row
    Column(Modifier.fillMaxSize()) {
        TopBar(row?.name ?: "", onBack = onBack)
        if (row == null) {
            if (s.missing) {
                EmptyState("این قلم دیگر در موجودی نیست", "شاید از جای دیگری حذف شده باشد.", action = { SecondaryButton("بازگشت", onBack) })
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@Column
        }
        val item = row.item
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (row.isCustom) {
                Hint("این ماده خارج از فهرست است و در پیشنهاد غذا حساب نمی‌شود.", color = Palette.AmberText)
            }

            AppCard {
                Text("مقدار", style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.quantity?.format() ?: "ثبت نشده",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextAction(if (item.quantity == null) "ثبت مقدار" else "تغییر", { editingAmount = true })
                }
                Text(
                    "آخرین تأیید: ${Format.daysAgo(today - item.lastConfirmedEpochDay)}" +
                        if (row.isStale) " · مقدارش را دوباره نگاه کنید" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.isStale) Palette.AmberText else Palette.TextSecondary,
                )
                if (row.isStale) TextAction("هنوز همین‌قدر است", vm::confirm)
            }

            AppCard {
                Text("محل نگهداری", style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
                ChoiceChips(StorageOptions, s.pendingStorage ?: item.storage, onSelect = { st ->
                    if (st == item.storage) vm.cancelMove() else vm.requestMove(st)
                })
                Hint("بعد از انتقال، تاریخ انقضای تازه را خودتان وارد می‌کنید.")
            }

            if (s.pendingStorage != null) {
                AppCard(background = Palette.AmberBg, border = Palette.AmberBg) {
                    Text(
                        "انتقال به ${s.pendingStorage!!.faName}: تاریخ انقضا در جای تازه چیست؟",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.AmberText,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        PrimaryButton("انتخاب تاریخ", { datePicker = DateField.EXPIRY })
                        SecondaryButton("نمی‌دانم", { vm.setExpiry(null) })
                        TextAction("انصراف", vm::cancelMove, color = Palette.TextSecondary)
                    }
                }
            }

            AppCard {
                DateRow("تاریخ انقضا", item.expiryEpochDay, chip = { Format.expiryChip(row)?.let { StatusChip(it) } }) {
                    datePicker = DateField.EXPIRY
                }
                if (row.needsDateReminder) Hint(Format.DATE_REMINDER, color = Palette.AmberText)
                HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                DateRow("تاریخ خرید", item.purchaseEpochDay) { datePicker = DateField.PURCHASE }
                HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                DateRow("باز شده", item.openedEpochDay) { datePicker = DateField.OPENED }
                s.categoryName?.let {
                    HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                    Text("دسته: $it", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                }
                item.note?.let { Text("یادداشت: $it", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary) }
            }

            s.problems.filter { it.blocking && it != InventoryProblem.STORAGE_CHANGED_CHECK_DATE }.forEach { ProblemText(it.message) }

        }
        BottomActions {
            SecondaryButton("تمام شد", { vm.markRemoved(); onRemove(row); onBack() }, Modifier.weight(1.3f))
            DangerButton("اشتباه ثبت شده بود", { vm.markRemoved(); onRemove(row); onBack() }, Modifier.weight(1f))
        }

        if (editingAmount) {
            AmountDialog(
                title = "مقدار ${row.name}",
                initial = item.quantity,
                units = MeasureUnit.forDimension(row.dimension),
                onDismiss = { editingAmount = false },
                onSave = { q -> vm.setQuantity(q); editingAmount = false },
            )
        }

        datePicker?.let { field ->
            val (title, current, min, max) = when (field) {
                DateField.EXPIRY -> Quad("تاریخ انقضا", item.expiryEpochDay, today - 365, today + 3650)
                DateField.PURCHASE -> Quad("تاریخ خرید", item.purchaseEpochDay, today - 3650, today)
                DateField.OPENED -> Quad("تاریخ باز شدن", item.openedEpochDay, today - 3650, today)
            }
            JalaliDatePickerDialog(
                title = title,
                initialEpochDay = (current ?: today).coerceIn(min, max),
                todayEpochDay = today,
                minEpochDay = min,
                maxEpochDay = max,
                onDismiss = { datePicker = null },
                onPick = { picked ->
                    when (field) {
                        DateField.EXPIRY -> vm.setExpiry(picked, confirmExpired = true)
                        DateField.PURCHASE -> vm.setPurchase(picked)
                        DateField.OPENED -> vm.setOpened(picked)
                    }
                    datePicker = null
                },
            )
        }
    }
}

private data class Quad(val a: String, val b: Long?, val c: Long, val d: Long)

@Composable
private fun DateRow(label: String, epochDay: Long?, chip: @Composable () -> Unit = {}, onEdit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
            Text(epochDay?.let { Format.date(it) } ?: "ثبت نشده", style = MaterialTheme.typography.bodyMedium)
        }
        chip()
        TextAction(if (epochDay == null) "ثبت" else "تغییر", onEdit)
    }
}

/**
 * Amount entry used by item detail and the quick review «کم شده». Empty means unknown; text
 * that is not a positive number keeps the dialog open with a message instead of erasing data.
 */
@Composable
fun AmountDialog(
    title: String,
    initial: Quantity?,
    units: List<MeasureUnit>,
    onDismiss: () -> Unit,
    onSave: (Quantity?) -> Unit,
) {
    var text by remember { mutableStateOf(initial?.let { Quantity.formatAmount(it.amount) } ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: units.first()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = null },
                    singleLine = true,
                    placeholder = { Text("مثلاً ۲۵۰") },
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "مقدار" },
                )
                ChoiceChips(units.map { it to it.faName }, unit, { unit = it }, Modifier.padding(top = 8.dp))
                error?.let { ProblemText(it) }
                Hint("اگر نمی‌دانید خالی بگذارید.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.isBlank()) {
                    onSave(null)
                } else {
                    val v = PersianDigits.parseAmount(text)
                    when {
                        v == null -> error = "این مقدار را نتوانستیم بخوانیم. فقط عدد بنویسید، مثلاً ۱٫۵"
                        v == 0.0 -> error = "مقدار صفر است. اگر تمام شده، «تمام شد» را بزنید."
                        else -> onSave(Quantity(v, unit))
                    }
                }
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}
