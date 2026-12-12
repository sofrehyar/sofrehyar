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
        "گوشت را جدا تفت دهید و لپه را جدا نیم‌پز کنید. خورش را در دیگ جا بیندازید و در چند نقطهٔ دیگ پخت گوشت و نرمی لپه را بررسی کنید. اگر سیب‌زمینی سرو می‌کنید، آن را جدا آماده کنید و هنگام سرو اضافه کنید.",
        "نرمی و شکل لپه، پخت یکنواخت گوشت، غلظت خورش و اندازهٔ سهم خورش و، در صورت استفاده، سیب‌زمینی",
    ),
    "rec.adas_polo" to BulkPilot(
        "عدس‌پلو",
        "برنج و عدس را جدا آماده کنید. آن‌ها را در دیگ لایه‌لایه بریزید و بافت بالا، میانه و کف را پس از پایان دم‌کشیدن بررسی کنید. پیازداغ و کشمش را هنگام سرو بین سهم‌ها تقسیم کنید.",
        "بافت برنج و عدس در بالا، میانه و کف دیگ و یکنواختی اندازهٔ سهم‌ها",
    ),
    "rec.ash_reshteh" to BulkPilot(
        "آش رشته",
        "حبوبات را با توجه به زمان پخت هرکدام آماده کنید. در دیگ برای افزودن تدریجی رشته و هم‌زدن فضا بگذارید. کشک را جدا آماده کنید و غلظت آش را هنگام سرو بررسی کنید.",
        "نرمی حبوبات، بافت رشته در طول سرو، غلظت آش و اطلاع‌رسانی دربارهٔ گلوتن و لبنیات",
    ),
)

@Composable
internal fun BulkCookingCard(recipeId: String) {
    val pilot = bulkPilots[recipeId] ?: return
    var open by rememberSaveable(recipeId) { mutableStateOf(false) }
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
        Text("پخت در دیگ بزرگ", color = Palette.Green, style = MaterialTheme.typography.titleMedium)
        Text("راهنمای اولیه؛ در آشپزخانه آزمون نشده", style = MaterialTheme.typography.bodySmall)
        SecondaryButton("دیدن راهنمای دیگ بزرگ", { open = true }, Modifier.fillMaxWidth())
    }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("${pilot.name} در دیگ بزرگ") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("این روش هنوز در آشپزخانه آزمون نشده است. مقدار مواد، ظرفیت دیگ، زمان پخت و تعداد سهم برای دیگ بزرگ هنوز تعیین نشده‌اند.")
                Text("روش پیشنهادی برای آزمون", style = MaterialTheme.typography.titleSmall)
                Text(pilot.preparation)
                Text("مواردی که باید در آزمون بررسی شوند", style = MaterialTheme.typography.titleSmall)
                Text(pilot.checks)
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("بستن") } },
    )
}
