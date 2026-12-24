package com.benji.partybell.ui

import android.net.ConnectivityManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benji.partybell.AppSettings
import com.benji.partybell.Discovery
import com.benji.partybell.GameClient
import com.benji.partybell.PartyService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalSwitchCharacter = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun CharacterName(name: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable(onClickLabel = "Switch character", role = Role.Button, onClick = LocalSwitchCharacter.current),
    ) {
        Text(name, fontFamily = Fraunces, fontSize = 22.sp, color = AppColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(" ▾", color = AppColors.muted, fontSize = 16.sp)
    }
}

// Lists the game clients running on the PC, to choose which character the phone follows.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharacterPicker(settings: AppSettings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clients by produceState<List<GameClient>?>(null) {
        value = withContext(Dispatchers.IO) { Discovery.clients(context.getSystemService(ConnectivityManager::class.java), settings) }
    }
    val current = settings.port
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.background,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text("Character", fontFamily = Fraunces, fontSize = 22.sp, color = AppColors.text)
            Text(
                when {
                    clients == null -> "Looking for your game…"
                    clients.isNullOrEmpty() -> "No game found. Start the game with PartyBell on your PC."
                    else -> "Every game running on your PC."
                },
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
                            settings.remember(client.host, client.port)
                            settings.character = client.character
                            if (settings.shouldConnect) PartyService.start(context)
                            onDismiss()
                        }
                        .heightIn(min = 52.dp),
                ) {
                    Text(client.label, color = AppColors.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (client.port == current) Text("Current", color = AppColors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
