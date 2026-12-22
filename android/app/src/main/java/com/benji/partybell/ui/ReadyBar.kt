package com.benji.partybell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.PartyState
import com.benji.partybell.ReadyCheckStatus
import com.benji.partybell.ReadyState
import com.benji.partybell.notReadyText
import kotlinx.coroutines.delay

private const val SENDING_MS = 6_000L
private const val TICK_MS = 1_000L

@Composable
fun ReadyBar(modifier: Modifier = Modifier) {
    val check by PartyState.readyCheck.collectAsStateWithLifecycle()
    check?.let { ReadyCard(it, modifier) }
}

@Composable
internal fun ReadyCheckButton(modifier: Modifier = Modifier) {
    val check by PartyState.readyCheck.collectAsStateWithLifecycle()
    val refusals by PartyState.readyRefusals.collectAsStateWithLifecycle()
    var sent by remember(check, refusals) { mutableStateOf(false) }
    val idle = !sent && (check == null || check?.state == ReadyState.Done)
    Unlock(sent) { sent = false }
    ActionButton("Start ready check", AppColors.background, AppColors.text, modifier.alpha(if (idle) 1f else DISABLED_ALPHA), enabled = idle) { sent = PartyState.startReadyCheck() }
}

@Composable
private fun Unlock(sent: Boolean, onUnlock: () -> Unit) {
    LaunchedEffect(sent) {
        if (sent) {
            delay(SENDING_MS)
            onUnlock()
        }
    }
}

@Composable
private fun ReadyCard(check: ReadyCheckStatus, modifier: Modifier) {
    val refusals by PartyState.readyRefusals.collectAsStateWithLifecycle()
    var sent by remember(check.state, refusals) { mutableStateOf(false) }
    val asking = check.state == ReadyState.Asking
    val done = check.state == ReadyState.Done
    val failed = check.state == ReadyState.NotReady || (done && check.count > 0)
    val tone = when {
        failed -> AppColors.red
        asking -> AppColors.yellow
        else -> AppColors.accent
    }
    val left = if (done) 0L else check.expires - rememberNow(TICK_MS)

    Unlock(sent) { sent = false }

    Column(
        modifier = modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(BarShape)
            .background(AppColors.card)
            .background(Brush.verticalGradient(listOf(tone.copy(alpha = TINT_ALPHA), Color.Transparent)))
            .border(1.dp, tone, BarShape)
            .padding(14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(34.dp).clip(CircleShape).background(tone.copy(alpha = TINT_ALPHA)),
            ) {
                Icon(if (failed) Icons.Filled.Close else Icons.Filled.Check, contentDescription = null, tint = tone, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Ready check", color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    when {
                        sent -> "Sending…"
                        asking && !check.actions -> "Answer in the game"
                        done -> notReadyText(check.count, check.names)
                        else -> check.state.label
                    },
                    color = AppColors.muted,
                    fontSize = 12.5.sp,
                )
            }
            if (left > 0) {
                Text(
                    clock(left),
                    color = tone.asText(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR),
                )
            }
        }
        if (asking && check.actions) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp).alpha(if (sent) DISABLED_ALPHA else 1f)) {
                ActionButton("Not ready", AppColors.background, AppColors.text, Modifier.weight(1f), enabled = !sent) { sent = PartyState.answer(false) }
                ActionButton("Ready", AppColors.accent, AppColors.onAccent, Modifier.weight(1f), enabled = !sent) { sent = PartyState.answer(true) }
            }
        }
    }
}
