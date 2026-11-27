package ir.sofrehyar.app.feature.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.ui.Format
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ir.sofrehyar.app.ui.components.BottomActions
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.app.ui.components.FieldLabel
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.JalaliDatePickerDialog
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.ProblemText
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.components.TouchTarget
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.domain.inventory.InventoryProblem
import ir.sofrehyar.domain.model.StorageType

internal val StorageOptions = listOf(
    StorageType.FRIDGE to "یخچال",
    StorageType.FREEZER to "فریزر",
    StorageType.PANTRY to "کابینت",
)

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = Palette.Card,
    focusedContainerColor = Palette.Card,
    unfocusedBorderColor = Palette.InputBorder,
)

@Composable
fun AddItemScreen(onDone: () -> Unit, vm: AddItemViewModel = hiltViewModel(), onQuickPick: (() -> Unit)? = null) {
    val s by vm.state.collectAsStateWithLifecycle()
    val today = remember { vm.clock.todayEpochDay() }
    var pickExpiry by remember { mutableStateOf(false) }

    LaunchedEffect(s.closeAfterSave) { if (s.closeAfterSave) onDone() }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("افزودن ماده", onBack = onDone)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (s.savedName != null && !s.closeAfterSave) {
                Text(
                    "${s.savedName} ثبت شد. ماده بعدی؟",
                    Modifier.fillMaxWidth().background(Palette.GreenSoft, RoundedCornerShape(10.dp)).padding(10.dp),
                    color = Palette.Green,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (onQuickPick != null && s.query.isEmpty() && s.selected == null) {
                Text(
                    "چند ماده با هم؟ انتخاب سریع",
                    Modifier.fillMaxWidth().heightIn(min = TouchTarget)
                        .clickable(role = Role.Button, onClick = onQuickPick).padding(vertical = 12.dp),
                    color = Palette.Green,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            FieldLabel("چه ماده‌ای؟")
            OutlinedTextField(
                value = s.query,
                onValueChange = vm::onQuery,
                placeholder = { Text("مثلاً مرغ، پیاز، برنج") },
                singleLine = true,
                // TalkBack reads the purpose of the field, not just «کادر ویرایش».
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "چه ماده‌ای؟" },
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors(),
            )
            if (s.hits.isNotEmpty() && s.selected == null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .background(Palette.Card, RoundedCornerShape(12.dp)),
                ) {
                    s.hits.take(6).forEachIndexed { i, hit ->
                        if (i > 0) HorizontalDivider(color = Palette.Divider)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTarget)
                                .clickable(role = Role.Button) { vm.select(hit) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(hit.name, style = MaterialTheme.typography.bodyLarge)
                            val note = when {
                                hit.matchedAlias != null -> "«${hit.matchedAlias}» همان ${hit.name} است"
                                hit.isCustom -> "ماده‌ای که خودتان اضافه کرده‌اید"
                                else -> null
                            }
                            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                        }
                    }
                }
            }
            if (s.isNewCustom && s.hits.isEmpty()) {
                Hint("«${s.query.trim()}» در فهرست نیست. ثبت می‌شود، ولی در پیشنهاد غذا حساب نمی‌شود.", color = Palette.AmberText)
                FieldLabel("دسته")
                ChoiceChips(
                    options = s.categories.map { it.id to it.nameFa },
                    selected = s.newCustomCategoryId,
                    onSelect = vm::onNewCustomCategory,
                )
                FieldLabel("چطور اندازه می‌گیرید؟")
                ChoiceChips(
                    options = listOf(Dimension.MASS to "وزن", Dimension.VOLUME to "حجم", Dimension.COUNT to "تعداد"),
                    selected = s.newCustomDimension,
                    onSelect = vm::onNewCustomDimension,
                )
            } else if (s.selected == null) {
                Hint("ماده‌ای که در فهرست نیست هم ثبت می‌شود؛ برای پیشنهاد غذا، از فهرست انتخاب کنید.")
            }

            FieldLabel("مقدار", optional = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedTextField(
                    value = s.amountText,
                    onValueChange = vm::onAmount,
                    modifier = Modifier.width(120.dp).semantics { contentDescription = "مقدار (اختیاری)" },
                    placeholder = { Text("مثلاً ۵۰۰") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = s.amountUnreadable,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                )
                ChoiceChips(
                    options = vm.unitsFor(s).map { it to it.faName },
                    selected = s.unit,
                    onSelect = vm::onUnit,
                    modifier = Modifier.weight(1f),
                )
            }
            if (s.amountUnreadable) ProblemText("این مقدار را نتوانستیم بخوانیم. فقط عدد بنویسید، مثلاً ۱٫۵")
            Hint("اگر نمی‌دانید خالی بگذارید؛ غذاها «احتمالاً قابل تهیه» نشان داده می‌شوند.")

            FieldLabel("محل نگهداری")
            ChoiceChips(StorageOptions, s.storage, vm::onStorage)

            FieldLabel("تاریخ انقضا", optional = true)
            val quick = listOf(today + 3 to "۳ روز دیگر", today + 7 to "یک هفته دیگر")
            ChoiceChips(
                options = quick + listOf(-1L to "انتخاب تاریخ"),
                selected = s.expiryEpochDay?.takeIf { e -> quick.any { it.first == e } } ?: if (s.expiryEpochDay != null) -1L else null,
                onSelect = { if (it == -1L) pickExpiry = true else vm.onExpiry(it) },
            )
            s.expiryEpochDay?.let { e ->
                Row(Modifier.padding(top = 6.dp)) {
                    Text(Format.date(e), style = MaterialTheme.typography.bodyMedium, color = Palette.Green, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.onExpiry(null) }) { Text("بدون تاریخ") }
                }
            }
            Hint("تاریخ را از روی بسته وارد کنید؛ سفره‌یار خودش تاریخی حدس نمی‌زند.")

            FieldLabel("یادداشت", optional = true)
            OutlinedTextField(
                value = s.note,
                onValueChange = vm::onNote,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "یادداشت (اختیاری)" },
                placeholder = { Text("مثلاً: بسته دوم، برای مهمانی") },
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors(),
            )

            s.problems.filter { it.blocking }.forEach { ProblemText(it.message) }
            androidx.compose.foundation.layout.Spacer(Modifier.heightIn(min = 16.dp))
        }
        // Fixed above the keyboard, so saving never needs scrolling.
        BottomActions {
            PrimaryButton("ذخیره", { vm.save(andNext = false) }, Modifier.weight(1f), enabled = !s.saving && s.query.isNotBlank())
            SecondaryButton("ذخیره و بعدی", { vm.save(andNext = true) }, Modifier.weight(1f), enabled = !s.saving && s.query.isNotBlank())
        }
    }

    if (pickExpiry) {
        JalaliDatePickerDialog(
            title = "تاریخ انقضا",
            initialEpochDay = s.expiryEpochDay ?: today,
            todayEpochDay = today,
            minEpochDay = today - 365,
            maxEpochDay = today + 3650,
            onDismiss = { pickExpiry = false },
            onPick = { vm.onExpiry(it); pickExpiry = false },
        )
    }

    if (s.needsExpiredConfirmation && s.problems.contains(InventoryProblem.ALREADY_EXPIRED)) {
        AlertDialog(
            onDismissRequest = vm::dismissExpiredQuestion,
            title = { Text("تاریخش گذشته است") },
            text = { Text("تاریخ انقضای این ماده گذشته است و در پیشنهاد غذا حساب نمی‌شود. باز هم ثبت شود؟") },
            confirmButton = { TextButton(onClick = { vm.save(confirmExpired = true) }) { Text("بله، ثبت شود") } },
            dismissButton = { TextButton(onClick = vm::dismissExpiredQuestion) { Text("تاریخ را عوض می‌کنم") } },
        )
    }
}
