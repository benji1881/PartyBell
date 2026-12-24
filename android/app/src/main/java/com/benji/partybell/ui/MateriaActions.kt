package com.benji.partybell.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.PartyState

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
    var asking by rememberSaveable { mutableStateOf(false) }
    MateriaButton("Meld all") { asking = true }
    if (asking) {
        ConfirmDialog(
            "Meld all materia?",
            "Melds the materia from your inventory into the gear you're wearing. Overmelds are left to you.",
            "Meld",
            onConfirm = PartyState::meldMateria,
            onDismiss = { asking = false },
        )
    }
}

@Composable
private fun MateriaButton(label: String, onClick: () -> Unit) {
    val busy by PartyState.materiaBusy.collectAsStateWithLifecycle()
    Text(
        if (busy) "Working…" else label,
        color = AppColors.accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .alpha(if (busy) DISABLED_ALPHA else 1f)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .border(1.dp, AppColors.accent, CircleShape)
            .clickable(enabled = !busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
