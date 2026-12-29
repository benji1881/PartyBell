package com.benji.partybell.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.BisMeld
import com.benji.partybell.BisSet
import com.benji.partybell.HELD_ARMORY
import com.benji.partybell.HELD_COFFER
import com.benji.partybell.HELD_INVENTORY
import com.benji.partybell.HELD_RETAINER
import com.benji.partybell.HELD_SADDLEBAG
import com.benji.partybell.MeldKind
import com.benji.partybell.MeldPiece
import com.benji.partybell.PartyState
import com.benji.partybell.Profile
import com.benji.partybell.Protocol
import com.benji.partybell.meldPieces

private const val SLIDE_MS = 250
private const val CLOSE_MS = 200
private val MeldShape = RoundedCornerShape(16.dp)
private val PieceIcon = 36.dp
private val Socket = 26.dp
private val Ring = 1.5.dp
private val Progress = 3.dp
private val Gap = 6.dp
private const val SOCKETS_PER_ROW = 3

@Composable
internal fun MeldCards(set: BisSet, character: Profile?, tile: Color) {
    val pieces = set.meldPieces()
    val melding by PartyState.melding.collectAsStateWithLifecycle()
    var kept by remember { mutableStateOf(pieces) }
    var kinds by remember { mutableStateOf(emptyMap<Int, MeldKind>()) }
    var fixing by rememberSaveable { mutableIntStateOf(Protocol.NO_FIX) }
    val busy by PartyState.materiaBusy.collectAsStateWithLifecycle()
    val online = character != null
    val live = pieces.map { it.slot }.toSet()
    val all = pieces + kept.filter { k -> k.slot !in live && set.slots.any { it.slot == k.slot && it.name == k.name } }
    val first = all.associate { it.slot to (kinds[it.slot] ?: it.kind) }
    val cards = all.sortedWith(compareBy({ first[it.slot] }, { it.slot }))
    SideEffect {
        kept = cards
        kinds = first
    }
    Column {
        cards.forEach { piece ->
            key(piece.slot) {
                val shown = piece.slot in live
                val fix = if (shown && online && !busy && piece.kind == MeldKind.Fix) ({ fixing = piece.slot }) else null
                MeldCard(piece, minOf(piece.level, character?.piece(piece.slot)?.level ?: 0), shown, shown && piece.kind != MeldKind.Get && piece.slot == melding, tile, fix) {
                    kept = kept.filterNot { it.slot == piece.slot }
                }
            }
        }
        if (fixing != Protocol.NO_FIX) FixDialog(fixing) { fixing = Protocol.NO_FIX }
        if (cards.isEmpty()) {
            Text("Nothing left to meld", color = AppColors.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        }
    }
}

private fun MeldPiece.where() = when (held) {
    HELD_ARMORY -> "Armory"
    HELD_INVENTORY -> "Inventory"
    HELD_SADDLEBAG -> "Saddlebag"
    HELD_RETAINER -> "Retainer"
    HELD_COFFER -> "Coffer"
    else -> null
}

private fun MeldPiece.away() = held == HELD_SADDLEBAG || held == HELD_RETAINER

private fun MeldPiece.detail(worn: Int) = when (kind) {
    MeldKind.Meld -> "Meld " + left.joinToString(" · ") { short(it) }
    MeldKind.Fix -> (wrong.mapNotNull { chip -> chip.now?.let { now -> chip.bis?.let { "${short(now)} → ${short(it)}" } ?: "Remove ${short(now)}" } } + left.map { "Meld ${short(it)}" }).joinToString(" · ")
    MeldKind.Get -> "$worn → $level"
}

@Composable
private fun MeldCard(piece: MeldPiece, worn: Int, shown: Boolean, active: Boolean, color: Color, onFix: (() -> Unit)?, onGone: () -> Unit) {
    val state = remember { MutableTransitionState(true) }
    state.targetState = shown
    LaunchedEffect(state.isIdle, state.currentState) { if (state.isIdle && !state.currentState) onGone() }
    AnimatedVisibility(
        state,
        exit = slideOutHorizontally(tween(SLIDE_MS)) { it } + fadeOut(tween(SLIDE_MS)) + shrinkVertically(tween(CLOSE_MS, delayMillis = SLIDE_MS)),
    ) {
        val accent = AppColors.accent
        val view = if (shown) piece else piece.finished()
        val filled by animateFloatAsState(view.melded.size.toFloat() / view.sockets.coerceAtLeast(1), label = "melded")
        val tag = piece.kind.takeIf { shown && it != MeldKind.Meld }
        val subtitle = when {
            active && piece.kind == MeldKind.Fix -> "Taking out…"
            active -> "Melding…"
            shown -> piece.detail(worn)
            piece.kind == MeldKind.Get -> "Equipped"
            piece.missing > 0 -> "Melded"
            else -> piece.detail(worn)
        }
        val gain = if (tag != null && piece.gain > 0) percent(piece.gain) else null
        val kind = when (tag) {
            MeldKind.Fix -> "wrong materia"
            MeldKind.Get -> piece.where()?.let { "$it, not worn yet" } ?: "not worn yet"
            else -> null
        }
        val price = piece.cost.takeIf { tag == MeldKind.Get }?.joinToString(", ") { "${it.count} ${it.name}" }?.ifEmpty { null }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = Gap)
                .fillMaxWidth()
                .clip(MeldShape)
                .background(color)
                .then(if (active) Modifier.border(Ring, accent, MeldShape) else Modifier)
                .then(if (onFix != null) Modifier.clickable(onClickLabel = "fix", role = Role.Button, onClick = onFix) else Modifier)
                .drawWithContent {
                    drawContent()
                    if (active) drawRect(accent, Offset(0f, size.height - Progress.toPx()), Size(size.width * filled, Progress.toPx()))
                }
                .clearAndSetSemantics { contentDescription = listOfNotNull(piece.name, kind, price ?: subtitle, gain).joinToString(", ") }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            ItemIcon(piece.icon, piece.name, PieceIcon)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(piece.name, color = AppColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    when (tag) {
                        MeldKind.Fix -> Tag(if (onFix != null) "TAP TO FIX" else "FIX", AppColors.red, AppColors.red.copy(alpha = TINT))
                        MeldKind.Get -> piece.where()?.let { place -> (if (piece.away()) AppColors.yellow else accent).let { Tag(place.uppercase(), it, it.copy(alpha = TINT)) } } ?: Tag("GET", AppColors.muted, AppColors.line)
                        else -> Unit
                    }
                    if (tag == MeldKind.Get && piece.cost.isNotEmpty()) Price(piece.cost)
                    else Text(subtitle, color = if (active) accent else AppColors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (gain != null) {
                        Text(
                            buildAnnotatedString {
                                append("· ")
                                withStyle(SpanStyle(color = accent)) { append(gain) }
                            },
                            color = AppColors.muted,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            Sockets(view, active)
        }
    }
}

@Composable
private fun Sockets(piece: MeldPiece, active: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), maxItemsInEachRow = SOCKETS_PER_ROW) {
        piece.melded.forEach { FilledSocket(it, AppColors.accent) }
        piece.wrong.mapNotNull { it.now }.forEach { FilledSocket(it, AppColors.red) }
        repeat(piece.left.size) {
            if (active && it == 0) CircularProgressIndicator(Modifier.size(Socket), color = AppColors.accent, strokeWidth = 2.5.dp, trackColor = AppColors.line)
            else EmptySocket()
        }
    }
}

@Composable
private fun FilledSocket(meld: BisMeld, ring: Color) {
    Box(Modifier.border(Ring, ring, CircleShape)) { ItemIcon(meld.icon, meld.name, Socket) }
}

@Composable
private fun EmptySocket() {
    val color = AppColors.muted
    Canvas(Modifier.size(Socket)) {
        val dash = 3.dp.toPx()
        drawCircle(color, (size.minDimension - Ring.toPx()) / 2, style = Stroke(Ring.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
    }
}
