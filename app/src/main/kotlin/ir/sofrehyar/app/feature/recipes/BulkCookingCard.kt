package ir.sofrehyar.app.feature.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.theme.Palette

private data class BulkPilot(val name: String, val preparation: String, val checks: String)

private val bulkPilots = mapOf(
    "rec.gheymeh" to BulkPilot(
        "خورش قیمه",
        "آماده‌سازی لپه، تفت گوشت در چند نوبت و پخت سیب‌زمینی جداگانه برای زمان کشیدن بررسی می‌شوند.",
        "نرمی و شکل لپه، پخت یکنواخت گوشت، غلظت خورش و اندازهٔ سهم خورش و سیب‌زمینی",
    ),
    "rec.adas_polo" to BulkPilot(
        "عدس‌پلو",
        "آماده‌سازی جداگانهٔ برنج و عدس، سهم مواد هر دیگ و افزودن پیازداغ و کشمش در زمان سرو بررسی می‌شوند.",
        "بافت برنج و عدس در بالا، میانه و کف دیگ و یکنواختی اندازهٔ سهم‌ها",
    ),
    "rec.ash_reshteh" to BulkPilot(
        "آش رشته",
        "آماده‌سازی حبوبات با توجه به زمان پخت هرکدام، فضای هم‌زدن دیگ و افزودن رشته و کشک بررسی می‌شوند.",
        "نرمی حبوبات، بافت رشته در طول سرو، غلظت آش و اطلاع‌رسانی دربارهٔ گلوتن و لبنیات",
    ),
)

@Composable
internal fun BulkCookingCard(recipeId: String) {
    val pilot = bulkPilots[recipeId] ?: return
    var open by rememberSaveable(recipeId) { mutableStateOf(false) }
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
        Text("پخت در حجم بالا", color = Palette.Green, style = MaterialTheme.typography.titleMedium)
        Text("طرح آزمایشی نذری برای ${pilot.name}", style = MaterialTheme.typography.bodySmall)
        SecondaryButton("دیدن طرح پخت", { open = true }, Modifier.fillMaxWidth())
    }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("پخت حجیم ${pilot.name}") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("پیش‌نویس آزمون آشپزخانه", style = MaterialTheme.typography.titleSmall)
                Text(pilot.preparation)
                Text("موارد بررسی در آزمون", style = MaterialTheme.typography.titleSmall)
                Text(pilot.checks)
                Text("تعداد سهم، مقدار مواد برای هر نوبت، ظرفیت ظرف و زمان پخت پس از آزمون عملی ثبت می‌شوند.")
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("بستن") } },
    )
}
