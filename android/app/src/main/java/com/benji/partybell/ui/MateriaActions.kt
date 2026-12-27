package com.benji.partybell.ui

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.AppSettings
import com.benji.partybell.PartyState
import com.benji.partybell.Protocol
import com.benji.partybell.key

@Composable
internal fun ExtractRow(modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Dot(AppColors.yellow)
        Spacer(Modifier.width(8.dp))
        Text("Ready for materia extraction", color = AppColors.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        MateriaButton("Extract all", PartyState::extractMateria)
    }
}

@Composable
internal fun MeldAllButton() {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    val running by PartyState.meldRunning.collectAsStateWithLifecycle()
    LaunchedEffect(running) { if (running) asking = false }
    if (running) {
        PillButton("Stop", true, PartyState::stopMeld)
        return
    }
    MateriaButton("Meld all") { asking = true }
    if (asking) {
        ConfirmDialog(
            "Meld all materia?",
            "Melds the materia from your inventory into the gear you're wearing. Overmelds are left to you.",
            "Meld",
            onConfirm = { meld(context) },
            onDismiss = { asking = false },
        )
    }
}

@Composable
internal fun FixDialog(slot: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ConfirmDialog(
        "Fix this piece?",
        "Takes out the wrong materia and every materia melded after it, then melds the right ones from your inventory. A materia can break when it's taken out.",
        "Fix",
        onConfirm = { meld(context, slot) },
        onDismiss = onDismiss,
    )
}

private fun meld(context: Context, fix: Int = Protocol.NO_FIX) {
    val settings = AppSettings(context)
    val crafters = settings.meldCrafters
    PartyState.meldMateria(PartyState.character.value?.let { settings.meldTown(it.key) } ?: 0, !crafters || settings.meldTravel, fix, crafters)
}

@Composable
private fun MateriaButton(label: String, onClick: () -> Unit) {
    val busy by PartyState.materiaBusy.collectAsStateWithLifecycle()
    PillButton(if (busy) "Working…" else label, !busy, onClick)
}

@Composable
private fun PillButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = AppColors.accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .border(1.dp, AppColors.accent, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
