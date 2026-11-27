package ir.sofrehyar.app.feature.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.recommend.RecipeStatus
import ir.sofrehyar.domain.recommend.Suggestion

object RecipeText {
    /** «۴۰ دقیقه», «۱ ساعت و ۲۵ دقیقه», «۲ ساعت». */
    fun minutes(m: Int): String {
        val h = m / 60
        val r = m % 60
        return when {
            h == 0 -> "${PersianDigits.toPersian(m)} دقیقه"
            r == 0 -> "${PersianDigits.toPersian(h)} ساعت"
            else -> "${PersianDigits.toPersian(h)} ساعت و ${PersianDigits.toPersian(r)} دقیقه"
        }
    }

    fun meta(r: Recipe, servings: Int): String =
        "${minutes(r.totalMinutes)} · ${PersianDigits.toPersian(servings)} نفر · ${r.difficulty.faName}"

    fun statusHelper(s: RecipeStatus): String = when (s) {
        RecipeStatus.READY -> "همه مواد موجود است"
        RecipeStatus.PROBABLY -> "همه مواد را دارید، ولی مقدار بعضی ثبت نشده"
        RecipeStatus.PARTIAL -> "یکی دو ماده کم است یا مقدارش کافی نیست"
        RecipeStatus.UNSUITABLE -> "چند ماده اصلی را ندارید"
    }
}

fun statusColors(s: RecipeStatus): Pair<Color, Color> = when (s) {
    RecipeStatus.READY -> Palette.GreenSoft to Palette.Green
    RecipeStatus.PROBABLY -> Palette.BlueBg to Palette.BlueText
    RecipeStatus.PARTIAL -> Palette.AmberBg to Palette.AmberText
    RecipeStatus.UNSUITABLE -> Palette.Divider to Palette.TextSecondary
}

@Composable
fun RecipeStatusChip(s: RecipeStatus) {
    val (bg, fg) = statusColors(s)
    Text(
        s.faLabel,
        Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        color = fg,
        style = MaterialTheme.typography.labelMedium,
    )
}

/** Card used on home, search and favourites. Reasons are words; the score is never shown. */
@Composable
fun RecipeCard(s: Suggestion, onOpen: () -> Unit, showStatus: Boolean = true, maxReasons: Int = 2) {
    AppCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.recipe.nameFa, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Text(RecipeText.meta(s.recipe, s.servings), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
            }
            if (showStatus) {
                Spacer(Modifier.width(8.dp))
                RecipeStatusChip(s.status)
            }
        }
        val lines = buildList {
            s.exclusion?.let { add(it.faReason) }
            addAll(s.reasons.take(maxReasons))
        }
        if (lines.isNotEmpty()) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                lines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary) }
            }
        }
    }
}
