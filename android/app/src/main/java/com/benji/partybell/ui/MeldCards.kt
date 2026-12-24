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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.BisSet
import com.benji.partybell.MeldPiece
import com.benji.partybell.PartyState
import com.benji.partybell.meldPieces
import com.benji.partybell.toUnmeld

private const val SLIDE_MS = 250
private const val CLOSE_MS = 200
private val MeldShape = RoundedCornerShape(16.dp)
private val PieceIcon = 36.dp
private val Socket = 26.dp
private val Ring = 1.5.dp
private val Progress = 3.dp
private val Gap = 6.dp

@Composable
internal fun StillToMeld(set: BisSet, modifier: Modifier = Modifier, tiles: Boolean = false) {
    val pieces = set.meldPieces()
    val unmeld = set.toUnmeld()
    val melding by PartyState.melding.collectAsStateWithLifecycle()
    var kept by remember { mutableStateOf(pieces) }
    val live = pieces.map { it.slot }.toSet()
    val cards = (pieces + kept.filter { k -> k.slot !in live && set.slots.any { it.slot == k.slot && it.name == k.name } }.map { it.finished() }).sortedBy { it.slot }
    SideEffect { kept = cards }
    val left = pieces.sumOf { it.left.size }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle(if (left == 0) "Still to meld" else "Still to meld · $left", Modifier.weight(1f))
            if (left > 0) MeldAllButton()
        }
        Column(if (tiles) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier) {
            cards.forEach { piece ->
                key(piece.slot) {
                    val shown = piece.slot in live
                    MeldCard(piece, shown, shown && piece.slot == melding, if (tiles) AppColors.background else AppColors.card) {
                        kept = kept.filterNot { it.slot == piece.slot }
                    }
                }
            }
            if (cards.isEmpty() && unmeld.isEmpty()) {
                Text("Nothing left to meld", color = AppColors.muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
            }
        }
        if (unmeld.isNotEmpty()) {
            Text("Unmeld · " + unmeld.joinToString(", ") { "${short(it.meld)} ×${it.count}" }, color = AppColors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = Gap))
        }
    }
}

@Composable
private fun MeldCard(piece: MeldPiece, shown: Boolean, active: Boolean, color: Color, onGone: () -> Unit) {
    val state = remember { MutableTransitionState(true) }
    state.targetState = shown
    LaunchedEffect(state.isIdle, state.currentState) { if (state.isIdle && !state.currentState) onGone() }
    AnimatedVisibility(
        state,
        exit = slideOutHorizontally(tween(SLIDE_MS)) { it } + fadeOut(tween(SLIDE_MS)) + shrinkVertically(tween(CLOSE_MS, delayMillis = SLIDE_MS)),
    ) {
        val accent = AppColors.accent
        val filled by animateFloatAsState(piece.melded.size.toFloat() / piece.sockets, label = "melded")
        val subtitle = when {
            piece.left.isEmpty() -> "Melded"
            active -> "Melding…"
            else -> piece.left.joinToString(" · ") { short(it) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = Gap)
                .fillMaxWidth()
                .clip(MeldShape)
                .background(color)
                .then(if (active) Modifier.border(Ring, accent, MeldShape) else Modifier)
                .drawWithContent {
                    drawContent()
                    if (active) drawRect(accent, Offset(0f, size.height - Progress.toPx()), Size(size.width * filled, Progress.toPx()))
                }
                .clearAndSetSemantics { contentDescription = "${piece.name}, $subtitle" }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            ItemIcon(piece.icon, piece.name, PieceIcon)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(piece.name, color = AppColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = if (active) accent else AppColors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Sockets(piece, active)
        }
    }
}

@Composable
private fun Sockets(piece: MeldPiece, active: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        piece.melded.forEach {
            Box(Modifier.border(Ring, AppColors.accent, CircleShape)) { ItemIcon(it.icon, it.name, Socket) }
        }
        repeat(piece.left.size) {
            if (active && it == 0) CircularProgressIndicator(Modifier.size(Socket), color = AppColors.accent, strokeWidth = 2.5.dp, trackColor = AppColors.line)
            else EmptySocket()
        }
    }
}

@Composable
private fun EmptySocket() {
    val color = AppColors.muted
    Canvas(Modifier.size(Socket)) {
        val dash = 3.dp.toPx()
        drawCircle(color, (size.minDimension - Ring.toPx()) / 2, style = Stroke(Ring.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
    }
}
