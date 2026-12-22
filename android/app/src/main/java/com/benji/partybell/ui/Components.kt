package com.benji.partybell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.benji.partybell.Status

// Small building blocks shared by several screens.

private val OpenSlot = Color(0xFFB9B4A8)
internal const val DISABLED_ALPHA = 0.45f

@Composable
fun Badge(count: Int, modifier: Modifier = Modifier) {
    Text(
        if (count > 99) "99+" else count.toString(),
        color = AppColors.onAccent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .background(AppColors.accent, RoundedCornerShape(50))
            .widthIn(min = 18.dp)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
fun Empty(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, color = AppColors.muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
    }
}

/** One-line screen title with what is going on next to it, and actions on the right. */
@Composable
fun Header(title: String, onSettings: () -> Unit, onRefresh: (() -> Unit)? = null, detail: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        Text(title, fontFamily = Fraunces, fontSize = 24.sp, color = AppColors.text, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.width(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(top = 3.dp)) { detail() }
        if (onRefresh != null) CircleButton(Icons.Filled.Refresh, "Refresh", onRefresh)
        CircleButton(Icons.Filled.Settings, "Settings", onSettings)
    }
}

@Composable
fun StatusLine(status: Status) {
    Dot(statusColor(status))
    Spacer(Modifier.width(6.dp))
    Text(status.label, color = AppColors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SectionLabel(title: String) {
    Text(
        title.uppercase(),
        color = AppColors.muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier
            .padding(start = 4.dp, top = 12.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

/** A row of a grouped list: the rows share one card and are split by hairlines that start at [inset]. */
@Composable
fun Modifier.groupRow(index: Int, count: Int, inset: Dp = 0.dp): Modifier {
    val top = if (index == 0) GroupRadius else 0.dp
    val bottom = if (index == count - 1) GroupRadius else 0.dp
    val line = AppColors.line
    return clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(AppColors.card)
        .drawWithContent {
            drawContent()
            if (index > 0) drawLine(line, Offset(inset.toPx(), 0f), Offset(size.width, 0f), 1.dp.toPx())
        }
}

@Composable
fun TitleBar(title: String, onBack: () -> Unit, subtitle: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        CircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, Modifier.offset(x = (-8).dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontFamily = Fraunces,
                fontSize = 22.sp,
                color = AppColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Row(verticalAlignment = Alignment.CenterVertically) { subtitle() }
        }
    }
}

@Composable
fun CircleButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, contentDescription = description, tint = AppColors.text, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).background(color, CircleShape))
}

@Composable
internal fun statusColor(status: Status): Color = when (status) {
    Status.Connected -> AppColors.accent
    Status.Connecting -> AppColors.yellow
    Status.Off -> AppColors.muted
    Status.NotPaired, Status.UpdatePlugin, Status.UpdateApp -> AppColors.red
}

@Composable
internal fun NavRow(label: String, value: String, modifier: Modifier = Modifier, inset: Dp = 0.dp, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = inset, vertical = 14.dp),
    ) {
        Text(label, color = AppColors.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(
            value,
            color = AppColors.muted,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AppColors.muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(AppColors.line))
}

@Composable
internal fun PrimaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(RoundedCornerShape(50))
            .background(AppColors.accent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(label, color = AppColors.onAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun SlotBars(filled: List<Int?>, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier.fillMaxWidth()) {
        filled.forEach { role ->
            val color = if (role != null) roleColor(role) else OpenSlot.copy(alpha = 0.5f)
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(color, RoundedCornerShape(50)),
            )
        }
    }
}

private val FadeWidth = 24.dp
private val GroupRadius = 18.dp

/** Fades content out at the edges that can still scroll, so it is clear there is more. */
fun Modifier.fadeEdges(start: Boolean, end: Boolean, vertical: Boolean = false) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = FadeWidth.toPx()
        val length = if (vertical) size.height else size.width
        fun edge(from: Float, to: Float) = drawRect(
            if (vertical) Brush.verticalGradient(listOf(Color.Transparent, Color.Black), from, to) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), from, to),
            blendMode = BlendMode.DstIn,
        )
        if (start) edge(0f, fade)
        if (end) edge(length, length - fade)
    }

@Composable
internal fun ConfirmDialog(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(action, color = AppColors.red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = AppColors.card,
        titleContentColor = AppColors.text,
        textContentColor = AppColors.muted,
    )
}
