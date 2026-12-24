package com.benji.partybell.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

private val JoinedShape = RoundedCornerShape(bottomStart = CardRadius, bottomEnd = CardRadius)
private val ListGap = 6.dp
private val ListShadow = 16.dp
private val ListHeight = 280.dp

// A list that unfolds below its content, over what lies under it, and scrolls when it is long.
@Composable
internal fun Unfold(
    open: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    joined: Boolean = false,
    list: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    var width by remember { mutableIntStateOf(0) }
    val unfold = remember { MutableTransitionState(false) }
    unfold.targetState = open
    Box(modifier.onSizeChanged { width = it.width }) {
        content()
        if (!(unfold.currentState || unfold.targetState)) return@Box
        val density = LocalDensity.current
        val overlap = with(density) { (if (joined) CardRadius else -ListGap).roundToPx() }
        Popup(
            popupPositionProvider = remember(overlap) { Below(overlap) },
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true),
        ) {
            AnimatedVisibility(
                visibleState = unfold,
                enter = expandVertically(expandFrom = Alignment.Top),
                exit = shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                UnfoldCard(with(density) { width.toDp() }, joined, list)
            }
        }
    }
}

@Composable
private fun UnfoldCard(width: Dp, joined: Boolean, list: @Composable ColumnScope.() -> Unit) {
    val shape = if (joined) JoinedShape else CardShape
    val line = AppColors.line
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
        Column(Modifier.heightIn(max = ListHeight).verticalScroll(rememberScrollState()), content = list)
    }
}

@Composable
internal fun UnfoldRow(label: String, inset: Dp?, color: Color = AppColors.text, size: TextUnit = 15.sp, onClick: (() -> Unit)? = null) {
    Box(
        contentAlignment = if (inset == null) Alignment.Center else Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(start = 16.dp + (inset ?: 0.dp), end = 16.dp),
    ) {
        Text(label, color = color, fontSize = size, maxLines = if (onClick == null) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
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
