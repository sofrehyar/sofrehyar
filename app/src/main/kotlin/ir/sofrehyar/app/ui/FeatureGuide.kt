package ir.sofrehyar.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.theme.Palette

@Composable
internal fun FirstUseGuide(key: String, title: String, body: String) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("feature_guides", 0) }
    var seen by remember(preferences, key) { mutableStateOf(preferences.getBoolean(key, false)) }
    if (seen) return
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Green)
        Text(body, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = {
            preferences.edit().putBoolean(key, true).apply()
            seen = true
        }) { Text("متوجه شدم") }
    }
}

@Composable
internal fun WelcomeGuide(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("به سفره‌یار خوش آمدید") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "با دم‌دستی‌ها بپز" to "چند ماده را انتخاب کنید تا پیشنهاد غذا بگیرید.",
                    "ارزش غذایی" to "برآورد ارزش غذایی را در جزئیات غذا ببینید. پیشنهادهای ورزشی از تنظیمات در دسترس‌اند.",
                    "کاسهٔ همسایه" to "عکس غذایتان را همراه دستور و لوگوی سفره‌یار به اشتراک بگذارید.",
                ).forEach { (title, body) ->
                    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
                        Text(title, color = Palette.Green, style = MaterialTheme.typography.titleSmall)
                        Text(body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { PrimaryButton("شروع", onClose) },
        dismissButton = { TextButton(onClick = onClose) { Text("رد کردن") } },
    )
}
