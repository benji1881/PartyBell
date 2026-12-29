package com.benji.partybell

// Materia melded into a piece, compared with what the best in slot set melds.
data class BisMeld(val name: String, val icon: Long, val stat: String, val value: Int)

data class MeldChip(val now: BisMeld?, val bis: BisMeld?) {
    val matches: Boolean
        get() = now == bis
}

data class MeldCount(val meld: BisMeld, val count: Int)

enum class MeldKind { Meld, Fix, Get }

// A gear piece that is not finished: one socket per materia, the right ones first, then the wrong ones, then the open ones.
data class MeldPiece(
    val slot: Int,
    val name: String,
    val icon: Long,
    val level: Int,
    val gain: Double,
    val kind: MeldKind,
    val melded: List<BisMeld>,
    val wrong: List<MeldChip>,
    val left: List<BisMeld>,
    val held: String = "",
    val cost: List<BisCost> = emptyList(),
) {
    val sockets: Int
        get() = melded.size + wrong.size + left.size

    val missing: Int
        get() = wrong.count { it.bis != null } + left.size

    fun finished() = copy(melded = melded + wrong.mapNotNull { it.bis } + left, wrong = emptyList(), left = emptyList())
}

val MeldOrder = compareBy<MeldPiece>({ it.kind }, { it.slot })

fun BisSlot.chips(): List<MeldChip> {
    val extra = now.toMutableList()
    val missing = mutableListOf<BisMeld>()
    val chips = mutableListOf<MeldChip>()
    bis.forEach { if (extra.remove(it)) chips += MeldChip(it, it) else missing += it }
    repeat(maxOf(extra.size, missing.size)) { chips += MeldChip(extra.getOrNull(it), missing.getOrNull(it)) }
    return chips
}

fun BisSet.meldPieces(): List<MeldPiece> = slots.mapNotNull { it.meldPiece() }.sortedWith(MeldOrder)

private fun BisSlot.meldPiece(): MeldPiece? {
    val chips = if (done) chips() else bis.map { MeldChip(null, it) }
    val wrong = chips.filter { it.now != null && !it.matches }
    val left = chips.filter { it.now == null }.mapNotNull { it.bis }
    val kind = when {
        !done -> MeldKind.Get
        wrong.isNotEmpty() -> MeldKind.Fix
        left.isNotEmpty() -> MeldKind.Meld
        else -> return null
    }
    return MeldPiece(slot, name, icon, level, gain, kind, chips.filter { it.matches }.mapNotNull { it.bis }, wrong, left, held, cost)
}

fun BisSlot.needed() = counted(bis)

private fun counted(melds: List<BisMeld>) = melds.groupingBy { it }.eachCount().map { MeldCount(it.key, it.value) }.sortedByDescending { it.count }
