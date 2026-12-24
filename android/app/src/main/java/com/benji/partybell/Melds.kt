package com.benji.partybell

// Materia melded into a piece, compared with what the best in slot set melds.
data class BisMeld(val name: String, val icon: Long, val stat: String, val value: Int)

data class MeldChip(val now: BisMeld?, val bis: BisMeld?) {
    val matches: Boolean
        get() = now == bis
}

data class MeldCount(val meld: BisMeld, val count: Int)

// A gear piece that still has materia to meld: one socket per materia of the best in slot set, the melded ones first.
data class MeldPiece(val slot: Int, val name: String, val icon: Long, val melded: List<BisMeld>, val left: List<BisMeld>) {
    val sockets: Int
        get() = melded.size + left.size

    fun finished() = copy(melded = melded + left, left = emptyList())
}

fun BisSlot.chips(): List<MeldChip> {
    val extra = now.toMutableList()
    val missing = mutableListOf<BisMeld>()
    val chips = mutableListOf<MeldChip>()
    bis.forEach { if (extra.remove(it)) chips += MeldChip(it, it) else missing += it }
    repeat(maxOf(extra.size, missing.size)) { chips += MeldChip(extra.getOrNull(it), missing.getOrNull(it)) }
    return chips
}

fun BisSet.meldPieces(): List<MeldPiece> = slots.map { it.meldPiece() }.filter { it.left.isNotEmpty() }

private fun BisSlot.meldPiece(): MeldPiece {
    val chips = if (done) chips() else bis.map { MeldChip(null, it) }
    return MeldPiece(slot, name, icon, chips.filter { it.matches }.mapNotNull { it.bis }, chips.filter { !it.matches }.mapNotNull { it.bis })
}

fun BisSet.toUnmeld(): List<MeldCount> = counted(slots.filter { it.done }.flatMap { slot -> slot.changes().mapNotNull { it.now } })

fun BisSlot.changes() = chips().filter { !it.matches }

fun BisSlot.needed() = counted(bis)

private fun counted(melds: List<BisMeld>) = melds.groupingBy { it }.eachCount().map { MeldCount(it.key, it.value) }.sortedByDescending { it.count }
