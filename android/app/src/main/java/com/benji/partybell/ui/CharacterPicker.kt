package com.benji.partybell.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benji.partybell.AppSettings
import com.benji.partybell.Demo
import com.benji.partybell.Discovery
import com.benji.partybell.GameClient
import com.benji.partybell.PartyService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalCharacterSettings = staticCompositionLocalOf<AppSettings?> { null }

internal class CharacterSwitch(val open: Boolean, val onOpen: () -> Unit)

private val LocalCharacterSwitch = compositionLocalOf<CharacterSwitch?> { null }

// The character's name, which unfolds the list of game clients running on the PC.
@Composable
internal fun CharacterName(name: String) {
    val switch = LocalCharacterSwitch.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (switch == null) Modifier else Modifier.clickable(onClickLabel = "Switch character", role = Role.Button, onClick = switch.onOpen),
    ) {
        Text(name, fontFamily = Fraunces, fontSize = 22.sp, color = AppColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (switch != null) Text(if (switch.open) " ▴" else " ▾", color = AppColors.muted, fontSize = 16.sp)
    }
}

// A card that unfolds the list of game clients over what lies below it.
@Composable
internal fun CharacterCard(inset: Dp? = null, content: @Composable ColumnScope.() -> Unit) {
    CharacterSwitcher(inset = inset, joined = true) { Card(content = content) }
}

@Composable
internal fun CharacterSwitcher(modifier: Modifier = Modifier, inset: Dp? = null, joined: Boolean = false, content: @Composable () -> Unit) {
    val settings = LocalCharacterSettings.current
    var open by rememberSaveable { mutableStateOf(false) }
    Unfold(
        open = open && settings != null,
        onDismiss = { open = false },
        modifier = modifier,
        joined = joined,
        list = { settings?.let { CharacterRows(it, inset) { open = false } } },
    ) {
        CompositionLocalProvider(LocalCharacterSwitch provides settings?.let { CharacterSwitch(open) { open = true } }, content = content)
    }
}

@Composable
private fun CharacterRows(settings: AppSettings, inset: Dp?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clients by gameClients(settings)
    val others = clients?.filter { it.port != port(settings) }
    if (others.isNullOrEmpty()) UnfoldRow(searching(clients), inset, AppColors.muted, 13.sp)
    others.orEmpty().forEach { client ->
        UnfoldRow(client.label, inset) {
            follow(context, settings, client)
            onDismiss()
        }
    }
}

// Lists the game clients running on the PC, to choose which character the phone follows.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharacterPicker(settings: AppSettings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clients by gameClients(settings)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.background,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text("Character", fontFamily = Fraunces, fontSize = 22.sp, color = AppColors.text)
            Text(
                if (clients.isNullOrEmpty()) searching(clients) else "Every game running on your PC.",
                color = AppColors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            clients.orEmpty().forEach { client ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) {
                            follow(context, settings, client)
                            onDismiss()
                        }
                        .heightIn(min = 52.dp),
                ) {
                    Text(client.label, color = AppColors.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (client.port == port(settings)) Text("Current", color = AppColors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// The game clients found the last time the list was open, shown until the new search ends.
private var seen: List<GameClient>? = null

@Composable
private fun gameClients(settings: AppSettings): State<List<GameClient>?> {
    val context = LocalContext.current
    return produceState(if (settings.demo) Demo.clients else seen) {
        if (settings.demo) return@produceState
        val known = value != null
        seen = withContext(Dispatchers.IO) {
            Discovery.clients(context.getSystemService(ConnectivityManager::class.java), settings) { if (!known) value = it }
        }
        value = seen
    }
}

private fun searching(clients: List<GameClient>?) = when {
    clients == null -> "Looking for your game…"
    clients.isEmpty() -> "No game found. Start the game with PartyBell on your PC."
    else -> "No other game is running on your PC."
}

private fun port(settings: AppSettings) = if (settings.demo) Demo.port else settings.port

private fun follow(context: Context, settings: AppSettings, client: GameClient) {
    if (settings.demo) return Demo.follow(client)
    settings.remember(client.host, client.port)
    settings.character = client.character
    if (settings.shouldConnect) PartyService.start(context)
}
