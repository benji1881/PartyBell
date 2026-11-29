package com.benji.partybell

// Materia melded into a piece, compared with what the best in slot set melds.
data class BisMeld(val name: String, val icon: Long, val stat: String, val value: Int)

data class MeldChip(val now: BisMeld?, val bis: BisMeld?) {
    val matches: Boolean
        get() = now == bis
}

data class MeldCount(val meld: BisMeld, val count: Int)

fun BisSlot.chips(): List<MeldChip> {
    val extra = now.toMutableList()
    val missing = mutableListOf<BisMeld>()
    val chips = mutableListOf<MeldChip>()
    bis.forEach { if (extra.remove(it)) chips += MeldChip(it, it) else missing += it }
    repeat(maxOf(extra.size, missing.size)) { chips += MeldChip(extra.getOrNull(it), missing.getOrNull(it)) }
    return chips
}

fun BisSet.toMeld(): List<MeldCount> = counted(slots.flatMap { slot -> if (slot.done) slot.changes().mapNotNull { it.bis } else slot.bis })

fun BisSet.toUnmeld(): List<MeldCount> = counted(slots.filter { it.done }.flatMap { slot -> slot.changes().mapNotNull { it.now } })

fun BisSlot.changes() = chips().filter { !it.matches }

fun BisSlot.needed() = counted(bis)

private fun counted(melds: List<BisMeld>) = melds.groupingBy { it }.eachCount().map { MeldCount(it.key, it.value) }.sortedByDescending { it.count }
