package com.benji.partybell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benji.partybell.BisMeld
import com.benji.partybell.BisSet
import com.benji.partybell.BisSlot
import com.benji.partybell.MeldChip
import com.benji.partybell.MeldCount
import com.benji.partybell.chips
import com.benji.partybell.needed
import com.benji.partybell.toMeld
import com.benji.partybell.toUnmeld

private const val FILL = 0.3f
private val TagCorner = 8.dp
private val TagShape = RoundedCornerShape(TagCorner)
private val MateriaIcon = 26.dp
private val TileIcon = 34.dp
private val TileShape = RoundedCornerShape(12.dp)
private val StatShort = mapOf(
    "Critical Hit" to "Crit", "Direct Hit Rate" to "DH", "Determination" to "Det", "Skill Speed" to "SkS",
    "Spell Speed" to "SpS", "Tenacity" to "Ten", "Piety" to "Pie",
)

private fun stat(name: String) = StatShort[name] ?: name

private fun stat(meld: BisMeld) = stat(meld.stat)

private fun short(meld: BisMeld) = "${stat(meld)} +${meld.value}"

@Composable
internal fun SlotMelds(slot: BisSlot, modifier: Modifier = Modifier) {
    if (slot.relic.isNotEmpty()) Tags(slot.relic, modifier) { Tag("${stat(it.name)} ${it.value}", AppColors.text, AppColors.muted.copy(alpha = TINT)) }
    else if (slot.done) Tags(slot.chips(), modifier) { ChipTag(it) }
    else Tags(slot.needed(), modifier) { Tag(if (it.count > 1) "${short(it.meld)} ×${it.count}" else short(it.meld), AppColors.accent, dashed = true) }
}

@Composable
private fun <T> Tags(items: List<T>, modifier: Modifier, tag: @Composable (T) -> Unit) {
    if (items.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        items.forEach { tag(it) }
    }
}

@Composable
private fun ChipTag(chip: MeldChip) {
    val now = chip.now
    val bis = chip.bis
    when {
        chip.matches && bis != null -> Tag("✓ ${short(bis)}", AppColors.accent, AppColors.accent.copy(alpha = TINT))
        now == null && bis != null -> Tag("+ ${short(bis)}", AppColors.muted, dashed = true)
        now != null && bis != null -> Tag("${short(now)} → ${stat(bis)}", AppColors.text, AppColors.yellow.copy(alpha = FILL))
        now != null -> Tag("Remove ${short(now)}", AppColors.text, AppColors.red.copy(alpha = FILL))
    }
}

@Composable
private fun Tag(text: String, color: Color, fill: Color = Color.Transparent, dashed: Boolean = false) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .background(fill, TagShape)
            .then(if (dashed) Modifier.dashed(color) else Modifier)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

private fun Modifier.dashed(color: Color) = drawBehind {
    val dash = 3.dp.toPx()
    drawRoundRect(color, cornerRadius = CornerRadius(TagCorner.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
}

@Composable
internal fun StillToMeld(set: BisSet, modifier: Modifier = Modifier, tiles: Boolean = false) {
    val meld = set.toMeld()
    val unmeld = set.toUnmeld()
    if (meld.isEmpty() && unmeld.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(if (tiles) 8.dp else 6.dp), modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle(if (meld.isEmpty()) "Still to meld" else "Still to meld · ${meld.sumOf { it.count }}", Modifier.weight(1f))
            if (meld.isNotEmpty()) MeldAllButton()
        }
        meld.forEach { if (tiles) MeldTile(it, Modifier.weight(1f)) else MeldRow(it) }
        if (unmeld.isNotEmpty()) {
            Text("Unmeld · " + unmeld.joinToString(", ") { "${short(it.meld)} ×${it.count}" }, color = AppColors.muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun MeldTile(count: MeldCount, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().background(AppColors.background, TileShape).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        ItemIcon(count.meld.icon, count.meld.name, TileIcon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(count.meld.name, color = AppColors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(short(count.meld), color = AppColors.muted, fontSize = 12.sp, maxLines = 1)
        }
        Text("×${count.count}", color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 18.sp, style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR))
    }
}

@Composable
private fun MeldRow(count: MeldCount) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ItemIcon(count.meld.icon, count.meld.name, MateriaIcon)
        Spacer(Modifier.width(10.dp))
        Text(count.meld.name, color = AppColors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(" · ${short(count.meld)}", color = AppColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("×${count.count}", color = AppColors.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR))
    }
}
