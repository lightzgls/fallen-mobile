package com.fallen.presentation.features.settings

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.data.local.Appearance
import com.fallen.data.local.SurvivalMotion
import com.fallen.data.local.StudyPreferences
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.platform.reminders.StudyReminders
import com.fallen.presentation.components.*
import com.fallen.presentation.features.account.AccountError
import com.fallen.presentation.features.account.AccountPage
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
internal fun SettingsScreen(
    prefs: StudyPreferences,
    update: ((StudyPreferences) -> StudyPreferences) -> Unit,
    owner: String?,
    speech: SpeechPlayer,
    onEditInterests: (() -> Unit)? = null,
    onEditLevel: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    var frequency by rememberSaveable { mutableStateOf(false) }
    var reminders by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, speech) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) speech.stop() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            speech.stop()
        }
    }
    AccountPage("Cài đặt học tập", onBack) {
        SettingsSection("Học tập") {
            VoiceSetting(prefs.britishAccent, { value -> update { it.copy(britishAccent = value) } }, speech)
            HorizontalDivider(color = Rule)
            SettingsSwitch("Tự đọc từ mới", prefs.autoRead, subtitle = "Khi học bằng flashcard") { value ->
                update { it.copy(autoRead = value) }
            }
            HorizontalDivider(color = Rule)
            SettingsSwitch("Phản hồi rung", prefs.haptics) { value -> update { it.copy(haptics = value) } }
            if (onEditInterests != null) {
                OutlineButton("Sở thích học tập", modifier = Modifier.testTag("settings_edit_interests"), onClick = onEditInterests)
            }
            if (onEditLevel != null) {
                OutlineButton("Trình độ & Xếp lớp", modifier = Modifier.testTag("settings_edit_level"), onClick = onEditLevel)
            }
        }
        SettingsSection("Sinh tồn từ vựng") {
            SettingsSwitch("Âm thanh trong trận", prefs.survivalSounds) { value -> update { it.copy(survivalSounds = value) } }
            SettingsSwitch("Rung phản hồi trong trận", prefs.survivalHaptics) { value -> update { it.copy(survivalHaptics = value) } }
            SettingsSwitch("Chớp sáng và rung màn hình", prefs.survivalEffects) { value -> update { it.copy(survivalEffects = value) } }
            Text("Chuyển động trong trận", Modifier.padding(horizontal = 12.dp))
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SurvivalMotion.entries.forEach { motion ->
                    FilterChip(
                        selected = prefs.survivalMotion == motion,
                        onClick = { update { it.copy(survivalMotion = motion) } },
                        label = { Text(motion.title) },
                    )
                }
            }
            SettingsSwitch("Chơi thư giãn trong ải mới", prefs.survivalRelaxed) { value -> update { it.copy(survivalRelaxed = value) } }
        }
        SettingsSection("Nhắc học & widget") {
            ReminderSetting(prefs, update, owner, reminders) {
                reminders = !reminders
                if (reminders) frequency = false
            }
            HorizontalDivider(color = Rule)
            SettingsDisclosure(AppIcon.Decks, "Tần suất đổi từ widget", frequencyLabel(prefs.widgetMinutes), frequency) {
                frequency = !frequency
                if (frequency) reminders = false
            }
            if (frequency) {
                HorizontalDivider(color = Rule)
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30, 60, 180, 360, 720, 1440).forEach { minutes ->
                        FilterChip(
                            selected = minutes == prefs.widgetMinutes,
                            onClick = { update { it.copy(widgetMinutes = minutes) }; frequency = false },
                            label = { Text(frequencyLabel(minutes)) },
                        )
                    }
                }
            }
        }
        SettingsSection("Giao diện") {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("Chế độ màu", color = Ink, style = MaterialTheme.typography.bodyMedium)
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Appearance.entries.forEach { appearance ->
                        FilterChip(
                            selected = prefs.appearance == appearance,
                            onClick = { update { it.copy(appearance = appearance) } },
                            label = { Text(appearance.title) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.padding(start = 2.dp), color = Ink, style = MaterialTheme.typography.titleSmall)
        Surface(Modifier.fillMaxWidth(), color = White, shape = MaterialTheme.shapes.medium) {
            Column { content() }
        }
    }
}

@Composable
private fun VoiceSetting(british: Boolean, onAccent: (Boolean) -> Unit, speech: SpeechPlayer) {
    var error by remember(british) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text("Giọng đọc mặc định", color = Ink, style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(british, { speech.stop(); onAccent(true) }, { Text("Anh–Anh") })
                FilterChip(!british, { speech.stop(); onAccent(false) }, { Text("Anh–Mỹ") })
            }
            TextButton(onClick = {
                error = null
                if (speech.configuration(british, false) == null) {
                    val accent = if (british) "Anh–Anh" else "Anh–Mỹ"
                    error = "Thiết bị chưa có giọng $accent để nghe thử."
                } else {
                    speech.speak(Word("settings-accent-sample", 1, "I parked the car near the station."), british) { error = it }
                }
            }) {
                FallenIcon(AppIcon.Audio, Modifier.size(17.dp), tint = Primary)
                Spacer(Modifier.size(5.dp))
                Text("Nghe thử")
            }
        }
        AccountError(error)
    }
}

@Composable
private fun ReminderSetting(
    prefs: StudyPreferences,
    update: ((StudyPreferences) -> StudyPreferences) -> Unit,
    owner: String?,
    expanded: Boolean,
    onExpand: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scheduler = remember(context) { StudyReminders(context) }
    var allowed by remember { mutableStateOf(scheduler.allowed()) }
    var denied by rememberSaveable(owner) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val enabled = owner != null && owner == prefs.reminderOwner
    val blocked = !allowed && (enabled || denied)
    val time = LocalTime.of(prefs.reminderMinutes / 60, prefs.reminderMinutes % 60)
    val timeLabel = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    val status = when {
        blocked -> "Thông báo bị chặn"
        enabled -> "Bật · $timeLabel"
        else -> "Tắt"
    }

    DisposableEffect(lifecycle, owner, scheduler) {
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
    val statusColor = when {
        blocked -> MaterialTheme.colorScheme.tertiary
        enabled -> Primary
        else -> Muted
    }
    SettingsDisclosure(AppIcon.Bell, "Nhắc học", status, expanded, statusColor, onExpand)
    if (expanded) {
        HorizontalDivider(color = Rule)
        SettingsSwitch("Nhắc mỗi ngày", enabled, enabled = owner != null) { wanted ->
            when {
                !wanted -> {
                    denied = false
                    schedule { it.copy(reminderOwner = null) }
                }
                allowed -> schedule { it.copy(reminderOwner = owner) }
                Build.VERSION.SDK_INT >= 33 && !denied -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> denied = true
            }
        }
        if (owner == null) Text("Đăng nhập để bật nhắc học.", Modifier.padding(horizontal = 14.dp), color = Muted)
        if (blocked) {
            Text("Bật quyền thông báo trong cài đặt Android để nhận nhắc học.",
                Modifier.padding(horizontal = 14.dp), color = statusColor, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }, modifier = Modifier.padding(horizontal = 6.dp)) { Text("Mở cài đặt thông báo") }
        }
        val dark = when (prefs.appearance) {
            Appearance.SYSTEM -> isSystemInDarkTheme()
            Appearance.LIGHT -> false
            Appearance.DARK -> true
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Giờ nhắc", Modifier.weight(1f), color = if (enabled) Ink else Muted)
            TextButton(enabled = enabled, onClick = {
                val theme = if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
                TimePickerDialog(context, theme, { _, hour, minute ->
                    schedule { it.copy(reminderMinutes = hour * 60 + minute) }
                }, time.hour, time.minute, true).show()
            }) { Text(timeLabel) }
        }
        error?.let { Text(it, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun SettingsDisclosure(
    icon: AppIcon,
    title: String,
    value: String,
    expanded: Boolean,
    valueColor: Color = Muted,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (expanded) "Đang mở" else "Đang thu gọn" }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FallenIcon(icon, Modifier.size(18.dp), tint = Primary)
        Text(title, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.widthIn(max = 134.dp), color = valueColor, style = MaterialTheme.typography.bodySmall)
        FallenIcon(if (expanded) AppIcon.Down else AppIcon.Next, Modifier.size(16.dp), tint = Muted)
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    change: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) Ink else Muted, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

private fun frequencyLabel(minutes: Int): String = if (minutes < 60) "$minutes phút" else "${minutes / 60} giờ"
