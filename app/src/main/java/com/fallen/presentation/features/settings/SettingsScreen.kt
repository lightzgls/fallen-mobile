package com.fallen.presentation.features.settings

import androidx.compose.ui.res.stringResource
import com.fallen.R
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.domain.model.Appearance
import com.fallen.domain.model.StudyPreferences
import com.fallen.domain.model.SurvivalMotion
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.platform.reminders.StudyReminders
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Radius
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.components.SettingsNavRow
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.presentation.theme.White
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
                HorizontalDivider(color = Rule)
                SettingsNavRow(
                    title = "Sở thích học tập",
                    onClick = onEditInterests,
                    modifier = Modifier.testTag("settings_edit_interests"),
                    icon = AppIcon.Bookmark,
                    showDivider = onEditLevel != null,
                )
            }
            if (onEditLevel != null) {
                if (onEditInterests == null) HorizontalDivider(color = Rule)
                SettingsNavRow(
                    title = "Trình độ và xếp lớp",
                    onClick = onEditLevel,
                    modifier = Modifier.testTag("settings_edit_level"),
                    icon = AppIcon.Stats,
                    showDivider = false,
                )
            }
        }
        SettingsSection("Sinh tồn từ vựng") {
            SettingsSwitch("Âm thanh trong trận", prefs.survivalSounds) { value -> update { it.copy(survivalSounds = value) } }
            HorizontalDivider(color = Rule)
            SettingsSwitch("Rung phản hồi trong trận", prefs.survivalHaptics) { value -> update { it.copy(survivalHaptics = value) } }
            HorizontalDivider(color = Rule)
            SettingsSwitch("Chớp sáng và rung màn hình", prefs.survivalEffects) { value -> update { it.copy(survivalEffects = value) } }
            HorizontalDivider(color = Rule)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.chuyen_dong_trong_tran), color = Ink, style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SurvivalMotion.entries.forEach { motion ->
                        FilterChip(
                            selected = prefs.survivalMotion == motion,
                            onClick = { update { it.copy(survivalMotion = motion) } },
                            label = { Text(motion.title) },
                        )
                    }
                }
            }
        }
        SettingsSection("Nhắc học và widget") {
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
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.che_do_mau), color = Ink, style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
        SectionHeading(title)
        Surface(Modifier.fillMaxWidth(), color = White, shape = Radius) {
            Column { content() }
        }
    }
}

@Composable
private fun VoiceSetting(british: Boolean, onAccent: (Boolean) -> Unit, speech: SpeechPlayer) {
    var error by remember(british) { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.giong_doc_mac_dinh), color = Ink, style = MaterialTheme.typography.bodyLarge)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(british, { speech.stop(); onAccent(true) }, { Text(stringResource(R.string.anh_anh)) })
                FilterChip(!british, { speech.stop(); onAccent(false) }, { Text(stringResource(R.string.anh_my)) })
            }
            TextButton(
                onClick = {
                    error = null
                    if (speech.configuration(british, false) == null) {
                        val accent = if (british) "Anh–Anh" else "Anh–Mỹ"
                        error = "Thiết bị chưa có giọng $accent để nghe thử."
                    } else {
                        speech.speak(Word("settings-accent-sample", 1, "I parked the car near the station."), british) { error = it }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                FallenIcon(AppIcon.Audio, Modifier.size(18.dp), tint = Primary)
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.nghe_thu))
            }
        }
        error?.let { ErrorText(it) }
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
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    val enabled = owner != null && owner == prefs.reminderOwner
    val blocked = !allowed && (enabled || denied)
    val time = LocalTime.of(prefs.reminderMinutes / 60, prefs.reminderMinutes % 60)
    val timeLabel = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    val status = when {
        blocked -> "Thông báo bị chặn"
        enabled -> "Mỗi ngày · $timeLabel"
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
        if (owner == null) {
            Text(
                stringResource(R.string.dang_nhap_de_bat_nhac_hoc),
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (blocked) {
            StatusBanner(
                message = "Bật quyền thông báo trong cài đặt Android để nhận nhắc học.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                tone = StatusTone.WARNING,
                actionLabel = "Mở cài đặt thông báo",
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
            )
        }
        HorizontalDivider(color = Rule)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.gio_nhac),
                Modifier.weight(1f),
                color = if (enabled) Ink else Muted,
                style = MaterialTheme.typography.bodyLarge,
            )
            TextButton(
                enabled = enabled,
                onClick = { showTimePicker = true },
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_reminder_time"),
                shape = MaterialTheme.shapes.medium,
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    disabledContentColor = Muted,
                ),
            ) {
                Text(timeLabel, style = MaterialTheme.typography.titleMedium)
            }
        }
        error?.let {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                ErrorText(it)
            }
        }
    }
    if (showTimePicker) {
        SettingsTimePickerDialog(
            initialHour = time.hour,
            initialMinute = time.minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                showTimePicker = false
                schedule { it.copy(reminderMinutes = hour * 60 + minute) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )
    var useKeyboardInput by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = White,
        titleContentColor = Ink,
        textContentColor = Ink,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.chon_gio_nhac), style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = { useKeyboardInput = !useKeyboardInput },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_time_mode_toggle"),
                ) {
                    Text(if (useKeyboardInput) "Đồng hồ" else "Nhập số")
                }
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (useKeyboardInput) {
                    TimeInput(state = pickerState)
                } else {
                    TimePicker(state = pickerState)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_time_cancel"),
            ) { Text(stringResource(R.string.huy)) }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pickerState.hour, pickerState.minute) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_time_confirm"),
            ) { Text(stringResource(R.string.dat_gio)) }
        },
    )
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
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (expanded) "Đang mở" else "Đang thu gọn" }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FallenIcon(icon, Modifier.size(20.dp), tint = Primary)
        Text(title, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.bodyLarge)
        Text(
            value,
            Modifier.widthIn(max = 140.dp),
            color = valueColor,
            style = MaterialTheme.typography.bodyMedium,
        )
        FallenIcon(if (expanded) AppIcon.Down else AppIcon.Next, Modifier.size(18.dp), tint = Muted)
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
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).alpha(contentAlpha), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Ink, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

private fun frequencyLabel(minutes: Int): String = if (minutes < 60) "$minutes phút" else "${minutes / 60} giờ"
