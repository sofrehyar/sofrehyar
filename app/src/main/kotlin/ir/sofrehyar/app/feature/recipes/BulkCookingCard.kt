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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.recommend.Suggestion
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
        "لپه و گوشت هر نوبت را جدا اندازه بگیرید. تفت گوشت و جاافتادن خورش را طبق مراحل هر نوبت انجام دهید. سیب‌زمینی هر نوبت را جدا آماده کنید و هنگام سرو کنار خورش بگذارید.",
        "نرمی و شکل لپه، پخت یکنواخت گوشت، غلظت خورش و اندازهٔ سهم خورش و سیب‌زمینی",
    ),
    "rec.adas_polo" to BulkPilot(
        "عدس‌پلو",
        "برنج و عدس هر نوبت را جدا اندازه بگیرید. برای هر نوبت طبق دستور لایه‌بندی کنید و جدا دم بدهید. پیازداغ و کشمش را برای سهم‌های همان نوبت تقسیم کنید.",
        "بافت برنج و عدس در بالا، میانه و کف دیگ و یکنواختی اندازهٔ سهم‌ها",
    ),
    "rec.ash_reshteh" to BulkPilot(
        "آش رشته",
        "حبوبات هر نوبت را طبق دستور و با توجه به زمان پخت هرکدام آماده کنید. برای هم‌زدن و اضافه‌کردن رشته در ظرف جا بگذارید. رشته و کشک هر نوبت را جدا اندازه بگیرید.",
        "نرمی حبوبات، بافت رشته در طول سرو، غلظت آش و اطلاع‌رسانی دربارهٔ گلوتن و لبنیات",
    ),
)

@Composable
internal fun BulkCookingCard(suggestion: Suggestion) {
    val recipe = suggestion.recipe
    val recipeId = recipe.id
    val pilot = bulkPilots[recipeId] ?: return
    var open by rememberSaveable(recipeId) { mutableStateOf(false) }
    var servingInput by rememberSaveable(recipeId) { mutableStateOf("۲۰") }
    val servingCount = PersianDigits.toLatin(servingInput).toIntOrNull()?.takeIf { it in 20..200 }
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
        Text("پخت در حجم بالا", color = Palette.Green, style = MaterialTheme.typography.titleMedium)
        Text("برنامهٔ نذری برای ${pilot.name}", style = MaterialTheme.typography.bodySmall)
        SecondaryButton("انتخاب تعداد نفرات", { open = true }, Modifier.fillMaxWidth())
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
                ChoiceChips(
                    listOf(20, 30, 50, 100, 200).map { it to PersianDigits.toPersian(it) },
                    servingCount, { servingInput = PersianDigits.toPersian(it) }, filled = true,
                )
                OutlinedTextField(
                    value = servingInput,
                    onValueChange = { input -> if (input.length <= 3 && PersianDigits.toLatin(input).all { it in '0'..'9' }) servingInput = input },
                    label = { Text("تعداد نفرات") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = servingCount == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (servingCount == null) {
                    Text("عددی از ۲۰ تا ۲۰۰ وارد کنید.")
                } else {
                    val portions = recipe.baseServings
                    val batches = (servingCount + portions - 1) / portions
                    val planned = batches * portions
                    Text("${PersianDigits.toPersian(batches)} نوبتِ ${PersianDigits.toPersian(portions)} نفره", style = MaterialTheme.typography.titleSmall)
                    if (planned > servingCount) {
                        Text("این برنامه ${PersianDigits.toPersian(planned)} سهم می‌دهد. ${PersianDigits.toPersian(planned - servingCount)} سهم اضافه در نظر گرفته شده است.")
                    }
                    Text("برآورد مواد بر اساس تکرار دستور پایه است. زمان و ظرفیت پخت در یک دیگ بزرگ آزمایش نشده است.")
                    Text("مواد لازم برای هر نوبت و کل برنامه", style = MaterialTheme.typography.titleSmall)
                    for (line in suggestion.lines) {
                        val ingredient = line.ingredient
                        val base = ingredient.baseQuantity
                        val high = ingredient.quantityMax
                        fun amount(multiplier: Int): String {
                            if (base == null) return "به میزان لازم"
                            val lowText = base.copy(amount = base.amount * multiplier).format()
                            return if (high == null) lowText else "$lowText تا ${base.copy(amount = high * multiplier).format()}"
                        }
                        Text(line.name + if (ingredient.optional) " (اختیاری)" else "", style = MaterialTheme.typography.titleSmall)
                        Text("هر نوبت: ${amount(1)} · مجموع: ${amount(batches)}")
                        ingredient.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    Text("هماهنگی پخت نذری", style = MaterialTheme.typography.titleSmall)
                    Text(pilot.preparation)
                    Text(pilot.checks)
                    Text("مراحل پخت هر نوبت", style = MaterialTheme.typography.titleSmall)
                    recipe.steps.forEachIndexed { index, step ->
                        Text("${PersianDigits.toPersian(index + 1)}. ${step.text}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("بستن") } },
    )
}
