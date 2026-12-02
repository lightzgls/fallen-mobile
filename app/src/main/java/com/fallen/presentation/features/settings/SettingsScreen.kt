package com.fallen.presentation.features.settings

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.data.local.Appearance
import com.fallen.data.local.StudyPreferences
import com.fallen.data.local.SurvivalMotion
import com.fallen.platform.reminders.StudyReminders
import com.fallen.presentation.features.account.AccountButton
import com.fallen.presentation.features.account.AccountError
import com.fallen.presentation.features.account.AccountPage
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import com.fallen.presentation.components.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    prefs: StudyPreferences,
    update: ((StudyPreferences) -> StudyPreferences) -> Unit,
    owner: String?,
    onBack: () -> Unit,
) {
    var frequency by rememberSaveable { mutableStateOf(false) }
    var reminders by rememberSaveable { mutableStateOf(false) }
    if (reminders) {
        ReminderScreen(prefs, update, owner) { reminders = false }
        return
    }
    AccountPage("Cài đặt", onBack) {
        FallenCard {
            SectionHeading("Học tập")
            SettingsSwitch("Tự động đọc khi mở thẻ", prefs.autoRead) { value -> update { it.copy(autoRead = value) } }
            SettingsSwitch("Phản hồi rung", prefs.haptics) { value -> update { it.copy(haptics = value) } }
            SettingsSwitch("Giảm chuyển động", prefs.reduceMotion) { value -> update { it.copy(reduceMotion = value) } }
        }
        FallenCard {
            SectionHeading("Sinh tồn từ vựng")
            SettingsSwitch("Âm thanh Sinh tồn", prefs.survivalSounds) { value -> update { it.copy(survivalSounds = value) } }
            SettingsSwitch("Rung phản hồi trong trận", prefs.survivalHaptics) { value -> update { it.copy(survivalHaptics = value) } }
            SettingsSwitch("Chớp sáng và rung màn hình", prefs.survivalEffects) { value -> update { it.copy(survivalEffects = value) } }
            Text("Chuyển động trong trận")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SurvivalMotion.entries.forEach { motion ->
                    FilterChip(
                        selected = prefs.effectiveSurvivalMotion == motion,
                        onClick = { update { it.copy(survivalMotion = motion) } },
                        label = { Text(motion.title) },
                        enabled = !prefs.reduceMotion,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            if (prefs.reduceMotion) Text("Đang giảm chuyển động theo cài đặt Học tập.")
            SettingsSwitch("Chơi thư giãn trong ải mới", prefs.survivalRelaxed) { value -> update { it.copy(survivalRelaxed = value) } }
        }
        FallenCard {
            SectionHeading("Giao diện")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Appearance.entries.forEach { appearance ->
                    FilterChip(prefs.appearance == appearance, { update { it.copy(appearance = appearance) } }, { Text(appearance.title) })
                }
            }
        }
        FallenCard {
            SectionHeading("Nhắc học & widget")
            OutlineButton("Nhắc học & ôn tập", onClick = { reminders = true })
            OutlineButton("Đổi từ widget · ${frequencyLabel(prefs.widgetMinutes)}", onClick = { frequency = true })
        }
    }
    if (frequency) {
        ModalBottomSheet(onDismissRequest = { frequency = false }) {
            Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tần suất đổi từ widget")
                listOf(30, 60, 180, 360, 720, 1440).forEach { minutes ->
                    if (minutes == prefs.widgetMinutes) {
                        AccountButton(frequencyLabel(minutes)) { frequency = false }
                    } else {
                        OutlinedButton({
                            update { it.copy(widgetMinutes = minutes) }
                            frequency = false
                        }, Modifier.fillMaxWidth()) { Text(frequencyLabel(minutes)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderScreen(
    prefs: StudyPreferences,
    update: ((StudyPreferences) -> StudyPreferences) -> Unit,
    owner: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scheduler = remember(context) { StudyReminders(context) }
    var allowed by remember { mutableStateOf(scheduler.allowed()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val enabled = owner != null && owner == prefs.reminderOwner
    val dark = when (prefs.appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = scheduler.allowed()
                scheduler.update(owner)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    fun schedule(change: (StudyPreferences) -> StudyPreferences) {
        try {
            update(change)
            scheduler.update(owner)
            error = null
        } catch (_: RuntimeException) {
            error = "Chưa đặt được lịch nhắc. Hãy thử lại."
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = scheduler.allowed()
        denied = !granted || !allowed
        if (granted && allowed && owner != null) schedule { it.copy(reminderOwner = owner) }
    }
    AccountPage("Nhắc học & ôn tập", onBack) {
        Text("Nhắc một lần mỗi ngày theo giờ trên thiết bị.")
        SettingsSwitch("Nhắc học", enabled && allowed, owner != null) { wanted ->
            when {
                !wanted -> schedule { it.copy(reminderOwner = null) }
                allowed -> schedule { it.copy(reminderOwner = owner) }
                Build.VERSION.SDK_INT >= 33 && !denied -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> denied = true
            }
        }
        if (owner == null) Text("Đăng nhập để bật nhắc học.")
        if (!allowed && (enabled || denied)) {
            Text("Thông báo đang bị chặn. Bạn có thể bật lại trong cài đặt Android.")
            OutlinedButton({
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text("Mở cài đặt thông báo") }
        }
        OutlinedButton({
            val theme = if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
            TimePickerDialog(context, theme, { _, hour, minute ->
                schedule { it.copy(reminderMinutes = hour * 60 + minute) }
            }, prefs.reminderMinutes / 60, prefs.reminderMinutes % 60, true).show()
        }, Modifier.fillMaxWidth()) {
            val time = LocalTime.of(prefs.reminderMinutes / 60, prefs.reminderMinutes % 60)
            Text("Giờ nhắc · ${time.format(DateTimeFormatter.ofPattern("HH:mm"))}")
        }
        if (enabled && allowed) Text("Nhắc học đã bật.")
        AccountError(error)
    }
}

@Composable
private fun SettingsSwitch(title: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

private fun frequencyLabel(minutes: Int): String = if (minutes < 60) "$minutes phút" else "${minutes / 60} giờ"
