package com.benji.partybell.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.AppSettings
import com.benji.partybell.MelderTown
import com.benji.partybell.PartyState
import com.benji.partybell.Profile
import com.benji.partybell.key
import kotlinx.coroutines.flow.first

private const val CLOSEST = "Closest"

@Composable
internal fun MeldSection(settings: AppSettings, character: Profile?, connected: Boolean) {
    val towns by PartyState.melders.collectAsStateWithLifecycle()
    val key = character?.key
    val enabled = key != null && connected
    var travel by remember { mutableStateOf(settings.meldTravel) }
    var crafters by remember { mutableStateOf(settings.meldCrafters) }
    var town by remember(key) { mutableIntStateOf(key?.let(settings::meldTown) ?: 0) }
    var open by rememberSaveable(key, connected) { mutableStateOf(false) }
    val picked = towns.firstOrNull { it.id == town }?.takeIf { enabled }
    LaunchedEffect(key, connected) {
        if (key == null || !connected) return@LaunchedEffect
        PartyState.askMelders()
        val listed = PartyState.melders.first { it.isNotEmpty() }
        if (town != 0 && listed.none { it.id == town }) {
            town = 0
            settings.setMeldTown(key, 0)
        }
    }
    Unfold(
        open = open && enabled,
        onDismiss = { open = false },
        list = {
            (listOf(MelderTown(0, CLOSEST)) + towns).forEach { choice ->
                UnfoldRow(choice.name, null, if (choice.id == (picked?.id ?: 0)) AppColors.accent else AppColors.text) {
                    town = choice.id
                    key?.let { settings.setMeldTown(it, choice.id) }
                    open = false
                }
            }
        },
    ) {
        Group(
            "Meld",
            listOfNotNull(
                { row ->
                    SwitchRow("Meld with my crafters", crafters, row, if (crafters) "Your crafters meld what they can" else "A materia melder melds everything") {
                        crafters = it
                        settings.meldCrafters = it
                    }
                },
                if (crafters) ({ row ->
                    SwitchRow("Melder for the rest", travel, row, "When no crafter is high enough") {
                        travel = it
                        settings.meldTravel = it
                    }
                }) else null,
                { row -> CityRow(character?.name, (picked?.name ?: CLOSEST) + if (open && enabled) " ▴" else " ▾", enabled, row) { open = true } },
            ),
        )
    }
}

@Composable
private fun CityRow(character: String?, picked: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .heightIn(min = 52.dp)
            .padding(horizontal = RowPadding),
    ) {
        Column(Modifier.weight(1f)) {
            Text("City", color = AppColors.text)
            character?.let { Text("For $it", color = AppColors.muted, fontSize = 13.sp) }
        }
        Text(picked, color = AppColors.muted, fontSize = 14.sp)
    }
}
