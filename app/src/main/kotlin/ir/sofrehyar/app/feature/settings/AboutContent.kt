package ir.sofrehyar.app.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.TouchTarget
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.PersianDigits

private const val CONTACT_EMAIL = "sofrehyar.app@gmail.com"

@Composable
internal fun AboutContent() {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    var emailUnavailable by remember { mutableStateOf(false) }

    Text(
        "دربارهٔ سفره‌یار",
        Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "سفره‌یار آفلاین کار می‌کند و ثبت‌نام و تبلیغ ندارد. کارت کاسهٔ همسایه روی گوشی ساخته می‌شود. اگر بخواهید آن را به اشتراک بگذارید، برنامهٔ مقصد را خودتان انتخاب می‌کنید.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "وضعیت بازبینی در صفحهٔ هر دستور آمده است. بازبینی متنی شامل بررسی مواد، مراحل و زمان‌بندی است. نشان «پخت‌آزموده» پس از آزمون واقعی و مستند ثبت می‌شود. هنگام پخت، به پخت کامل مواد و حساسیت‌های غذایی توجه کنید.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "پیشنهادهای ورزشی در «ورزش و تغذیه» در تنظیمات در دسترس‌اند. اگر دادهٔ کافی باشد، برآورد ارزش غذایی را بدون انتخاب هدف ورزشی در صفحهٔ دستور می‌بینید. این برآورد جایگزین توصیهٔ تخصصی تغذیه نیست.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    AppCard {
        Text("ناشر: امیرعباس ایوبی", style = MaterialTheme.typography.bodyMedium)
        Text(
            "پیشنهاد یا گزارش ایراد: $CONTACT_EMAIL",
            Modifier.fillMaxWidth().heightIn(min = TouchTarget)
                .clickable(role = Role.Button, onClickLabel = "نوشتن ایمیل") {
                    emailUnavailable = try {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$CONTACT_EMAIL")))
                        false
                    } catch (_: ActivityNotFoundException) {
                        true
                    }
                }
                .padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Green,
        )
        if (emailUnavailable) {
            Text(
                "برنامه‌ای برای نوشتن ایمیل پیدا نشد.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!version.isNullOrEmpty()) {
            Text(
                "نسخهٔ ${PersianDigits.toPersian(version)}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.TextSecondary,
            )
        }
    }
}
