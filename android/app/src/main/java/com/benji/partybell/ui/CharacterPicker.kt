package com.benji.partybell.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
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

private val JoinedShape = RoundedCornerShape(bottomStart = CardRadius, bottomEnd = CardRadius)
private val ListGap = 6.dp
private val ListShadow = 16.dp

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
    var width by remember { mutableIntStateOf(0) }
    val unfold = remember { MutableTransitionState(false) }
    unfold.targetState = open
    Box(modifier.onSizeChanged { width = it.width }) {
        CompositionLocalProvider(LocalCharacterSwitch provides settings?.let { CharacterSwitch(open) { open = true } }, content = content)
        if (settings == null || !(unfold.currentState || unfold.targetState)) return@Box
        val density = LocalDensity.current
        val overlap = with(density) { (if (joined) CardRadius else -ListGap).roundToPx() }
        Popup(
            popupPositionProvider = remember(overlap) { Below(overlap) },
            onDismissRequest = { open = false },
            properties = PopupProperties(focusable = true),
        ) {
            AnimatedVisibility(
                visibleState = unfold,
                enter = expandVertically(expandFrom = Alignment.Top),
                exit = shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                CharacterList(settings, with(density) { width.toDp() }, inset, joined) { open = false }
            }
        }
    }
}

@Composable
private fun CharacterList(settings: AppSettings, width: Dp, inset: Dp?, joined: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clients by gameClients(settings)
    val others = clients?.filter { it.port != port(settings) }
    val shape = if (joined) JoinedShape else CardShape
    val line = AppColors.line
    val row = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    val text = if (inset == null) Modifier.padding(horizontal = 16.dp) else Modifier.padding(start = 16.dp + inset, end = 16.dp)
    val alignment = if (inset == null) Alignment.Center else Alignment.CenterStart
    Column(
        Modifier
            .padding(bottom = ListShadow)
            .width(width)
            .shadow(ListShadow, shape)
            .background(AppColors.card, shape)
            .then(if (joined) Modifier.drawBehind { openBorder(line) } else Modifier.border(1.dp, line, shape))
            .clip(shape)
            .padding(bottom = ListGap),
    ) {
        Spacer(Modifier.height(if (joined) CardRadius else ListGap))
        if (others.isNullOrEmpty()) {
            Box(row.then(text), contentAlignment = alignment) { Text(searching(clients), color = AppColors.muted, fontSize = 13.sp) }
        }
        others.orEmpty().forEach { client ->
            Box(
                contentAlignment = alignment,
                modifier = row
                    .clickable(role = Role.Button) {
                        follow(context, settings, client)
                        onDismiss()
                    }
                    .then(text),
            ) {
                Text(client.label, color = AppColors.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// Draws the sides and the rounded bottom of the border, leaving the top open towards the card.
private fun DrawScope.openBorder(color: Color) {
    val stroke = 1.dp.toPx()
    val radius = CardRadius.toPx()
    clipRect {
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, -radius * 2),
            size = Size(size.width - stroke, size.height + radius * 2 - stroke / 2),
            cornerRadius = CornerRadius(radius - stroke / 2),
            style = Stroke(stroke),
        )
    }
}

private class Below(private val overlap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset(anchorBounds.left, anchorBounds.bottom - overlap)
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

@Composable
private fun gameClients(settings: AppSettings): State<List<GameClient>?> {
    val context = LocalContext.current
    return produceState(null) {
        value = if (settings.demo) Demo.clients else withContext(Dispatchers.IO) { Discovery.clients(context.getSystemService(ConnectivityManager::class.java), settings) }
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
