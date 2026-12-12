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
import ir.sofrehyar.core.common.PersianDigits

private data class BulkPilot(
    val name: String,
    val ingredients: List<String>,
    val steps: List<String>,
    val checks: String,
)

private val bulkPilots = mapOf(
    "rec.gheymeh" to BulkPilot(
        name = "خورش قیمه",
        ingredients = listOf(
            "گوشت خورشتی خردشده، لپه، پیاز، رب گوجه‌فرنگی و لیموعمانی را جدا وزن یا شمارش و ثبت کنید.",
            "آب جوش، روغن، زردچوبه، نمک و فلفل را جدا آماده کنید. مقدار آب افزوده و چاشنی مصرف‌شده را ثبت کنید.",
            "سیب‌زمینی، دارچین و زعفران اختیاری‌اند. اگر سیب‌زمینی سرو می‌کنید، وزن سهم آن را جدا ثبت کنید.",
        ),
        steps = listOf(
            "لپه را بشویید، جدا نیم‌پز و آبکش کنید. لیموعمانی‌ها را آماده کنید و هسته‌های در دسترس را بگیرید.",
            "پیاز را تفت دهید و زردچوبه را اضافه کنید. گوشت را در ظرف مناسب تفت دهید و همراه پیاز و رب تفت‌خورده به دیگ خورش منتقل کنید.",
            "آب جوش را اضافه کنید و با حرارت ملایم بپزید تا گوشت نرم و کاملاً پخته شود. سطح خورش را هنگام جوشیدن بررسی کنید و افزودن آب را ثبت کنید.",
            "لپه و لیموعمانی را اضافه کنید. خورش را جا بیندازید و نمک، فلفل و چاشنی اختیاری را هنگام جاافتادن تنظیم کنید. نرمی گوشت و لپه و غلظت خورش را در چند نقطهٔ دیگ بسنجید.",
            "اگر سیب‌زمینی سرو می‌کنید، جدا سرخ کنید و موقع کشیدن خورش اضافه کنید. با ملاقهٔ ثابت سهم بکشید و بازده واقعی را ثبت کنید.",
        ),
        checks = "پخت یکنواخت گوشت، شکل و نرمی لپه، غلظت و تلخی خورش، وزن سهم خورش و سیب‌زمینی در صورت استفاده.",
    ),
    "rec.adas_polo" to BulkPilot(
        name = "عدس‌پلو",
        ingredients = listOf(
            "برنج خشک، عدس خشک، پیاز و کشمش را جدا وزن و ثبت کنید. روغن، آب، نمک، فلفل و دارچین را جدا آماده کنید.",
            "خرمای بی‌هسته، گوشت چرخ‌کرده و زعفران اختیاری‌اند. زردچوبه را در صورت استفاده از گوشت در نظر بگیرید.",
        ),
        steps = listOf(
            "برنج را بشویید و عدس را جداگانه بپزید تا نرم شود و شکلش را نگه دارد. عدس را آبکش کنید.",
            "پیاز را سرخ کنید. کشمش و خرمای اختیاری را جدا کمی تفت دهید. اگر گوشت می‌ریزید، آن را با بخشی از پیاز، زردچوبه، نمک و فلفل جدا بپزید.",
            "برنج را در آب جوش و نمک نیم‌پز و آبکش کنید. کف دیگ کمی روغن و آب بریزید، برنج و عدس را با دارچین لایه‌لایه بریزید و دیگ را برای دم‌کشیدن بپوشانید.",
            "برنج را دم بدهید. پس از پایان دم‌کشیدن، پخت برنج و عدس را در بالا، میانه و کف بسنجید و بخش‌های سفت یا له‌شده را یادداشت کنید.",
            "اندازهٔ سهم را ثابت نگه دارید و پیازداغ، کشمش و افزودنی‌های اختیاری را هنگام سرو بین سهم‌ها تقسیم کنید. وزن پلوی آماده و تعداد سهم واقعی را ثبت کنید.",
        ),
        checks = "قوام برنج و عدس در بالا، میانه و کف، توزیع عدس و تزیین، و یکنواختی وزن سهم‌ها.",
    ),
    "rec.ash_reshteh" to BulkPilot(
        name = "آش رشته",
        ingredients = listOf(
            "نخود، لوبیا، عدس، رشته و سبزی آش را جدا وزن و ثبت کنید. برای اندازه‌گیری، وزن حبوبات خشک و آبکش‌شده را جدا نگه دارید.",
            "پیاز، کشک مایع، نعناع خشک، روغن، زردچوبه، نمک و فلفل را جدا آماده کنید. آب پخت را جدا اندازه بگیرید و کشک و رشته را هنگام ارزیابی غلظت در نظر بگیرید.",
        ),
        steps = listOf(
            "نخود و لوبیا را جدا بخیسانید، آب خیساندن را دور بریزید و در آب تازه بپزید تا نرم شوند. عدس را بشویید و جدا آماده کنید.",
            "پیاز را با زردچوبه سرخ کنید و بخشی را برای روی آش کنار بگذارید. عدس را با آب پخت اندازه‌گیری‌شده و بخشی از پیازداغ در دیگ بپزید. حبوبات پخته و سبزی خردشده را اضافه کنید.",
            "برای افزودن رشته و هم‌زدن در دیگ فضا بگذارید. رشته را تدریجی اضافه کنید و کف دیگ را هم بزنید تا آش ته نگیرد. نرمی رشته و غلظت آش را در چند نقطه بررسی کنید.",
            "کشک را جدا با کمی آب رقیق کنید و بجوشانید. بخشی را در آش بریزید و پس از افزودن کشک و رشته، شوری را بررسی کنید.",
            "نعناع خشک را جداگانه در کمی روغن کوتاه تفت دهید. با ملاقهٔ ثابت سهم بکشید و پیازداغ، نعناع‌داغ و کشک را هنگام سرو اضافه کنید. بازده و تغییر غلظت را در طول سرو ثبت کنید و وجود گلوتن و لبنیات را اطلاع دهید.",
        ),
        checks = "نرمی حبوبات و رشته، غلظت و شوری ابتدا و انتهای سرو، فضای هم‌زدن و توزیع یکنواخت تزیین.",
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
                Text("آماده‌سازی مواد", style = MaterialTheme.typography.titleSmall)
                pilot.ingredients.forEach { Text(it) }
                Text("مراحل پیشنهادی برای آزمون در یک دیگ", style = MaterialTheme.typography.titleSmall)
                pilot.steps.forEachIndexed { index, step ->
                    Text("${PersianDigits.toPersian(index + 1)}. $step")
                }
                Text("مواردی که باید در آزمون بررسی شوند", style = MaterialTheme.typography.titleSmall)
                Text(pilot.checks)
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("بستن") } },
    )
}
