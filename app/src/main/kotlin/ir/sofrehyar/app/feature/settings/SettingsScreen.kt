package ir.sofrehyar.app.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.components.TouchTarget
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.JalaliDate
import ir.sofrehyar.core.common.JsonException
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.backup.BackupData
import ir.sofrehyar.domain.backup.BackupJson
import ir.sofrehyar.domain.backup.BackupStore
import ir.sofrehyar.domain.repository.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsState(
    /** A backup file read and checked, waiting for «جایگزین کن». */
    val pending: BackupData? = null,
    /** Last result, shown under the buttons. */
    val message: String? = null,
    val problem: Boolean = false,
    val busy: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: BackupStore,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    /** «sofrehyar-1405-09-07.json» */
    fun suggestedFileName(): String {
        val d = JalaliDate.fromEpochDay(clock.todayEpochDay())
        return "sofrehyar-%04d-%02d-%02d.json".format(d.year, d.month, d.day)
    }

    fun save(context: Context, uri: Uri) = run {
        val data = store.export(clock.nowMillis())
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(BackupJson.encode(data).toByteArray(Charsets.UTF_8)) }
        }
        val s = data.summary
        "پشتیبان ذخیره شد: ${PersianDigits.toPersian(s.items)} قلم موجودی، ${PersianDigits.toPersian(s.favorites)} علاقه‌مندی و ${PersianDigits.toPersian(s.cooks)} پخت."
    }

    fun read(context: Context, uri: Uri) = run {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        }
        val data = try { BackupJson.decode(text) } catch (e: JsonException) { throw BadFile() }
        _state.update { it.copy(pending = data) }
        null
    }

    fun confirmRestore() = run {
        val data = _state.value.pending ?: return@run null
        _state.update { it.copy(pending = null) }
        val skipped = store.replaceAll(data)
        if (skipped == 0) "اطلاعات از فایل بازگردانی شد."
        else "اطلاعات بازگردانی شد. ${PersianDigits.toPersian(skipped)} قلم که این نسخه برنامه نمی‌شناسد کنار گذاشته شد."
    }

    fun cancelRestore() = _state.update { it.copy(pending = null) }

    private class BadFile : Exception()

    private fun run(block: suspend () -> String?) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null, problem = false) }
        viewModelScope.launch {
            val (msg, bad) = try {
                block() to false
            } catch (e: BadFile) {
                "این فایل پشتیبان سفره‌یار نیست یا خراب است. چیزی تغییر نکرد." to true
            } catch (e: Exception) {
                "کار انجام نشد و چیزی تغییر نکرد. دوباره امتحان کنید." to true
            }
            _state.update { it.copy(busy = false, message = msg, problem = bad) }
        }
    }
}

/** Settings and «درباره سفره‌یار»: backup to a file, and the honest facts about the app. */
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel(), onOpenGuide: (() -> Unit)? = null) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.save(context, uri)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.read(context, uri)
    }
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("تنظیمات و درباره", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            onOpenGuide?.let { SecondaryButton("راهنمای سفره‌یار", it, Modifier.fillMaxWidth()) }
            Text("پشتیبان‌گیری", Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            AppCard {
                Text(
                    "موجودی، مواد خودتان، علاقه‌مندی‌ها و سابقه پخت در یک فایل ذخیره می‌شود. فایل را هر جا خواستید نگه دارید؛ سفره‌یار آن را جایی نمی‌فرستد.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("ذخیره پشتیبان در فایل", { saveLauncher.launch(vm.suggestedFileName()) }, Modifier.fillMaxWidth(), enabled = !s.busy)
                    SecondaryButton("بازگردانی از فایل", { openLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, Modifier.fillMaxWidth(), enabled = !s.busy)
                }
                s.message?.let {
                    Text(
                        it, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall, color = if (s.problem) Palette.RedText else Palette.Green,
                    )
                }
                Hint("پیش از عوض کردن یا ریست کردن گوشی، یک پشتیبان بگیرید.", Modifier.padding(top = 6.dp))
            }

            Text("درباره سفره‌یار", Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("سفره‌یار آفلاین کار می‌کند و ثبت‌نام و تبلیغ ندارد. کارت کاسهٔ همسایه روی گوشی ساخته می‌شود و با انتخاب شما به برنامهٔ مقصد داده می‌شود.", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "رسپی‌ها را تیم سفره‌یار با کلمات خودش از روش‌های رایج خانگی نوشته و از نظر آشپزی، ایمنی غذا و متن بازبینی کرده است. بیشتر آن‌ها هنوز در آشپزخانهٔ خودمان آزمایش نشده‌اند و این را روی هر رسپی نوشته‌ایم.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "دستورها راهنما هستند؛ پخت کامل مواد و حساسیت‌های غذایی را خودتان در نظر بگیرید. ارزش غذایی در بخش ورزشی برآورد می‌شود. سفره‌یار توصیهٔ پزشکی یا تغذیه‌ای شخصی ارائه نمی‌کند.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                    )
                }
            }
            AppCard {
                Text("ناشر: امیرعباس ایوبی", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "پیشنهاد یا گزارش ایراد: sofrehyar.app@gmail.com",
                    Modifier.fillMaxWidth().heightIn(min = TouchTarget)
                        .clickable(role = Role.Button, onClickLabel = "نوشتن ایمیل") { email(context) }
                        .padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Green,
                )
                if (version.isNotEmpty()) Text("نسخه ${PersianDigits.toPersian(version)}", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
            }
        }
    }

    s.pending?.let { data ->
        val sm = data.summary
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            title = { Text("بازگردانی از فایل؟") },
            text = {
                Text(
                    "در این فایل ${PersianDigits.toPersian(sm.items)} قلم موجودی، ${PersianDigits.toPersian(sm.favorites)} علاقه‌مندی و ${PersianDigits.toPersian(sm.cooks)} پخت هست. " +
                        "با بازگردانی، اطلاعات فعلی برنامه با این‌ها جایگزین می‌شود.",
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmRestore) { Text("جایگزین کن") } },
            dismissButton = { TextButton(onClick = vm::cancelRestore) { Text("انصراف") } },
        )
    }
}

private fun email(context: Context) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:sofrehyar.app@gmail.com"))
    runCatching { context.startActivity(intent) }
}
