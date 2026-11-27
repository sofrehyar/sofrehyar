package ir.sofrehyar.app.feature.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.R
import ir.sofrehyar.app.ui.Format
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.SmallAction
import ir.sofrehyar.app.ui.components.StatusChip
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.domain.inventory.ExpiryState
import ir.sofrehyar.domain.inventory.InventoryRow
import ir.sofrehyar.domain.model.StorageType

@Composable
fun InventoryScreen(
    onAdd: () -> Unit,
    onOpenItem: (Long) -> Unit,
    onOpenExpiring: () -> Unit,
    onOpenReview: () -> Unit,
    onRemove: (InventoryRow) -> Unit,
    onQuickPick: () -> Unit,
    vm: InventoryViewModel = hiltViewModel(),
) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val filter by vm.currentFilter.collectAsStateWithLifecycle()
    val expiring by vm.expiring.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar("موجودی", onBack = null)
            val s = summary
            if (rows == null || s == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            if (s.total == 0) {
                EmptyState(
                    title = "هنوز چیزی ثبت نکرده‌اید",
                    body = "مواد یخچال و کابینت را ثبت کنید تا ببینیم با آن‌ها چه می‌شود پخت. مقدار و تاریخ اختیاری است.",
                    action = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton("انتخاب سریع مواد", onQuickPick, Modifier.fillMaxWidth())
                            SecondaryButton("افزودن تکی با مقدار و تاریخ", onAdd, Modifier.fillMaxWidth())
                        }
                    },
                )
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = filter.query,
                        onValueChange = vm::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("جست‌وجو در موجودی") },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                    )
                }
                item {
                    val by = s.byStorage
                    ChoiceChips(
                        options = listOf<Pair<StorageType?, String>>(
                            null to "همه ${Format.count(s.total)}",
                            StorageType.FRIDGE to "یخچال ${Format.count(by[StorageType.FRIDGE] ?: 0)}",
                            StorageType.FREEZER to "فریزر ${Format.count(by[StorageType.FREEZER] ?: 0)}",
                            StorageType.PANTRY to "کابینت ${Format.count(by[StorageType.PANTRY] ?: 0)}",
                        ),
                        selected = filter.storage,
                        onSelect = vm::setStorage,
                        filled = true,
                    )
                }
                // While the inventory is small, a nudge towards quick pick; it goes away at 10 items.
                if (s.total in 1..9) {
                    item {
                        AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft, onClick = onQuickPick) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "چیزهای دیگری هم در خانه دارید؟",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.Green,
                                )
                                Text("انتخاب سریع ←", style = MaterialTheme.typography.labelLarge, color = Palette.Green)
                            }
                        }
                    }
                }
                val exp = expiring
                if (exp != null && !exp.isEmpty) {
                    item {
                        val soon = exp.lastDay.size + exp.soon.size
                        val parts = buildList {
                            if (soon > 0) add("${Format.count(soon)} قلم نزدیک انقضا")
                            if (exp.expired.isNotEmpty()) add("${Format.count(exp.expired.size)} قلم تاریخش گذشته")
                        }
                        AppCard(border = Palette.AmberBg, background = Palette.AmberBg, onClick = onOpenExpiring) {
                            Text("نیاز به توجه", style = MaterialTheme.typography.titleSmall, color = Palette.AmberText)
                            Text(parts.joinToString("، "), style = MaterialTheme.typography.bodySmall, color = Palette.AmberText)
                        }
                    }
                }
                if (s.needsReview > 0) {
                    item {
                        AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft, onClick = onOpenReview) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${Format.count(s.needsReview)} قلم را یک نگاه بیندازیم؟",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.Green,
                                )
                                Text("مرور سریع ←", style = MaterialTheme.typography.labelLarge, color = Palette.Green)
                            }
                        }
                    }
                }
                val list = rows.orEmpty()
                if (list.isEmpty()) {
                    item {
                        Text(
                            "چیزی با این جست‌وجو یا فیلتر پیدا نشد.",
                            Modifier.padding(vertical = 24.dp),
                            color = Palette.TextSecondary,
                        )
                    }
                }
                items(list, key = { it.item.id }) { row ->
                    InventoryRowCard(row, onOpen = { onOpenItem(row.item.id) }, onRemove = { onRemove(row) })
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd,
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            containerColor = Palette.Green,
            contentColor = Palette.Card,
            icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
            text = { Text("افزودن") },
        )
    }
}

@Composable
fun InventoryRowCard(row: InventoryRow, onOpen: () -> Unit, onRemove: () -> Unit) {
    val expired = row.expiry == ExpiryState.EXPIRED
    AppCard(onClick = onOpen, border = if (expired) Palette.RedBorder else Palette.Border) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        row.name,
                        Modifier.weight(1f, fill = false).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (row.isCustom) {
                        Spacer(Modifier.width(6.dp))
                        Text("خارج از فهرست", style = MaterialTheme.typography.labelSmall, color = Palette.TextSecondary)
                    }
                }
                Text(Format.subtitle(row), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                if (row.needsDateReminder) {
                    Text(Format.DATE_REMINDER, style = MaterialTheme.typography.bodySmall, color = Palette.AmberText)
                }
            }
            Format.expiryChip(row)?.let { StatusChip(it) }
            if (!expired) {
                Spacer(Modifier.width(4.dp))
                SmallAction("تمام شد", onRemove)
            }
        }
        if (expired) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SmallAction("دورش انداختم", onRemove, color = Palette.Text)
                SmallAction("تمام شد", onRemove)
            }
        }
    }
}

@Composable
internal fun SectionHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
    }
}
