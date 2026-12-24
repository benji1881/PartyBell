package com.benji.partybell.ui

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.AppSettings
import com.benji.partybell.NotifyKind
import com.benji.partybell.PairingScanner
import com.benji.partybell.PartyService
import com.benji.partybell.PartyState
import com.benji.partybell.ScanResult
import com.benji.partybell.Status
import com.benji.partybell.InstallState
import com.benji.partybell.Installer
import com.benji.partybell.Updater

private val notifyGroups = listOf(
    "Party" to listOf(NotifyKind.Full, NotifyKind.ReadyCheck, NotifyKind.Queue, NotifyKind.Joined, NotifyKind.Left, NotifyKind.Disbanded),
    "Chat" to listOf(NotifyKind.Tells, NotifyKind.Chat, NotifyKind.FreeCompany),
    "App" to listOf(NotifyKind.Disconnected, NotifyKind.Update),
)

@Composable
fun SettingsScreen(settings: AppSettings, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pairings by AppSettings.pairings.collectAsStateWithLifecycle()
    val paired = remember(pairings) { settings.isPaired }
    var enabled by remember(pairings) { mutableStateOf(settings.enabled) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var batteryFree by remember { mutableStateOf(true) }
    val update by Updater.update.collectAsStateWithLifecycle()
    val install by Installer.state.collectAsStateWithLifecycle()
    val status by PartyState.status.collectAsStateWithLifecycle()
    val character by PartyState.character.collectAsStateWithLifecycle()
    var showLicences by rememberSaveable { mutableStateOf(false) }
    var showCharacters by rememberSaveable { mutableStateOf(false) }
    var developer by remember { mutableStateOf(settings.developer) }
    var taps by remember { mutableIntStateOf(0) }

    if (showLicences) {
        LicencesScreen(onBack = { showLicences = false }, modifier = modifier)
        return
    }

    LifecycleResumeEffect(Unit) {
        batteryFree = ignoresBattery(context)
        onPauseOrDispose { }
    }

    if (showCharacters) CharacterPicker(settings) { showCharacters = false }

    val scan = {
        scanError = null
        PairingScanner.scan(context) { result ->
            when (result) {
                is ScanResult.Paired -> {
                    settings.pair(result.pairing)
                    PartyService.start(context)
                }
                ScanResult.NotPartyBell -> scanError = "That isn't a PartyBell pairing code."
                ScanResult.Failed -> scanError = "Couldn't open the scanner."
            }
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenHeader("Settings", onBack)

        if (!batteryFree) {
            BatteryWarning {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        if (paired) {
            Group(
                "PC",
                listOf(
                    { row ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = row
                                .fillMaxWidth()
                                .toggleable(value = enabled, role = Role.Switch) {
                                    enabled = it
                                    settings.enabled = it
                                    if (it) PartyService.start(context) else PartyService.stop(context)
                                }
                                .padding(horizontal = RowPadding, vertical = 10.dp),
                        ) {
                            Dot(statusColor(status))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(status.label, color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("${settings.hosts.joinToString(", ")} · port ${settings.port}", color = AppColors.muted, fontSize = 13.sp)
                            }
                            AppSwitch(checked = enabled, onCheckedChange = null)
                        }
                    },
                    { row -> NavRow("Character", character?.name.orEmpty(), row, RowPadding) { showCharacters = true } },
                    { row -> NavRow("Pair a new PC", "", row, RowPadding, onClick = scan) },
                ),
            )
        } else {
            Card {
                Text("Not paired", color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Type /partybell in game, press Pair a phone and scan the code.", color = AppColors.muted)
                Button(onClick = scan) { Text("Scan pairing code") }
            }
        }
        scanError?.let { Text(it, color = AppColors.red, modifier = Modifier.padding(horizontal = 4.dp)) }

        update?.let { available ->
            Card {
                Text("Updates", color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Column {
                    Text("${available.version} is available.", color = AppColors.text)
                    Text("You have ${Updater.current(context)}", color = AppColors.muted, fontSize = 13.sp)
                }
                if (install == InstallState.FAILED) Text("The update didn't install. Try again.", color = AppColors.red, fontSize = 13.sp)
                Button(onClick = { Updater.download(context) }, enabled = install != InstallState.DOWNLOADING) {
                    Text(if (install == InstallState.DOWNLOADING) "Downloading…" else "Install update")
                }
            }
        }

        MeldSection(settings, character, status == Status.Connected)

        notifyGroups.forEach { (label, kinds) ->
            Group("$label notifications", kinds.map { kind -> { row: Modifier -> NotifyRow(settings, kind, row) } })
        }

        Group(
            null,
            listOf { row ->
                NavRow("Sound and vibration", "", row, RowPadding) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
            },
        )

        if (developer) {
            DeveloperSection(settings, paired, onCharacter = { showCharacters = true }) {
                developer = false
                taps = 0
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(
                "PartyBell ${Updater.current(context)} · by benji1881",
                color = AppColors.muted,
                fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = !developer, interactionSource = null, indication = null) {
                    if (++taps == DEVELOPER_TAPS) {
                        developer = true
                        settings.developer = true
                        PartyState.notice("Developer mode is on")
                    }
                },
            )
            Text(
                "Open source licences",
                color = AppColors.accent,
                fontSize = 12.sp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button) { showLicences = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

private fun ignoresBattery(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

@Composable
private fun BatteryWarning(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AppColors.yellow.copy(alpha = 0.12f))
            .border(1.dp, AppColors.yellow.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = AppColors.yellow, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("May disconnect with the screen off", color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Turn off battery optimisation", color = AppColors.muted, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AppColors.muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun NotifyRow(settings: AppSettings, kind: NotifyKind, modifier: Modifier) {
    var on by remember { mutableStateOf(settings.notifies(kind)) }
    SwitchRow(kind.label, on, modifier) {
        on = it
        settings.setNotifies(kind, it)
    }
}

@Composable
internal fun SwitchRow(label: String, on: Boolean, modifier: Modifier, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp)
            .padding(horizontal = RowPadding),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = AppColors.text)
            sub?.let { Text(it, color = AppColors.muted, fontSize = 13.sp) }
        }
        AppSwitch(checked = on, onCheckedChange = null)
    }
}

/** A labelled grouped list, like the ones on the Chats and Friends tabs. Each row gets its place in the group as a modifier. */
@Composable
internal fun Group(title: String?, rows: List<@Composable (Modifier) -> Unit>) {
    Column {
        title?.let { SectionLabel(it) }
        rows.forEachIndexed { index, row -> row(Modifier.groupRow(index, rows.size)) }
    }
}

internal val RowPadding = 16.dp
private const val DEVELOPER_TAPS = 7
