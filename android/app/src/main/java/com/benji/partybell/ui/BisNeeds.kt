package com.benji.partybell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benji.partybell.BisCost
import com.benji.partybell.BisNeed

private val NeedShape = RoundedCornerShape(16.dp)
private val NeedBarShape = RoundedCornerShape(50)
private val NeedIcon = 28.dp
private val PriceIcon = 16.dp
private val NeedBar = 4.dp

// What the pieces still to get cost in all, one row per currency with how much of it is there.
@Composable
internal fun Needs(needs: List<BisNeed>, tile: Color) {
    if (needs.isEmpty()) return
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(NeedShape).background(tile).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        needs.forEach { Need(it) }
    }
}

private fun BisNeed.wait() = when {
    ready -> "Ready"
    weeks == 1 -> "1 week"
    weeks > 1 -> "$weeks weeks"
    else -> null
}

private fun BisNeed.weekly() = if (cap > 0 && !ready) "${short(cap.toLong())} a week · ${short(left.toLong())} left this week" else null

@Composable
private fun Need(need: BisNeed) {
    val amount = "${short(need.have.toLong())} of ${short(need.need.toLong())}"
    val wait = need.wait()
    val weekly = need.weekly()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = listOfNotNull(need.name, amount, wait, weekly).joinToString(", ") },
    ) {
        ItemIcon(need.icon, need.name, NeedIcon)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(need.name, color = AppColors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(" $amount", color = AppColors.muted, fontSize = 13.sp, maxLines = 1, style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR))
                if (wait != null) {
                    Text(wait, color = if (need.ready) AppColors.accent else AppColors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(NeedBar).clip(NeedBarShape).background(AppColors.line)) {
                Box(Modifier.fillMaxWidth((need.have.toFloat() / need.need.coerceAtLeast(1)).coerceIn(0f, 1f)).height(NeedBar).background(AppColors.accent, NeedBarShape))
            }
            if (weekly != null) Text(weekly, color = AppColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
internal fun Price(cost: List<BisCost>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        cost.forEach {
            ItemIcon(it.icon, it.name, PriceIcon)
            Text(short(it.count.toLong()), color = AppColors.muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(end = 4.dp))
        }
    }
}
