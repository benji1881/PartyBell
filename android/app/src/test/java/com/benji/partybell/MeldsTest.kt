package com.benji.partybell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeldsTest {
    private val crit = BisMeld("Crit materia", 0, "Critical Hit", 54)
    private val det = BisMeld("Det materia", 0, "Determination", 54)

    private fun pieces(vararg slots: BisSlot) = BisSet("Demo set", slots.toList(), null, 2.5, emptyList()).meldPieces()

    private fun worn(now: List<BisMeld>, bis: List<BisMeld>) = BisSlot(2, "Head piece", 1, 0, true, now, bis)

    @Test
    fun demoSetListsEachUnfinishedPieceOnceWithMeldsFirstThenFixesThenPiecesToGet() {
        val pieces = DemoData.bis.set?.meldPieces().orEmpty()

        assertEquals(listOf(2 to MeldKind.Meld, 3 to MeldKind.Meld, 4 to MeldKind.Meld, 8 to MeldKind.Meld, 7 to MeldKind.Fix, 6 to MeldKind.Get, 9 to MeldKind.Get), pieces.map { it.slot to it.kind })
    }

    @Test
    fun wornPieceWithAnOpenSlotShowsWhatIsMeldedAndWhatIsLeft() {
        val piece = pieces(worn(listOf(crit), listOf(crit, det))).single()

        assertEquals(MeldKind.Meld, piece.kind)
        assertEquals(listOf(crit), piece.melded)
        assertEquals(listOf(det), piece.left)
        assertTrue(piece.wrong.isEmpty())
    }

    @Test
    fun wornPieceWithAWrongMateriaIsAFixAlsoWhileASlotIsOpen() {
        val open = pieces(worn(listOf(det), listOf(crit, crit))).single()
        val filled = pieces(worn(listOf(det, crit), listOf(crit, crit))).single()

        assertEquals(MeldKind.Fix, open.kind)
        assertEquals(listOf(MeldChip(det, crit)), open.wrong)
        assertEquals(listOf(crit), open.left)
        assertEquals(MeldKind.Fix, filled.kind)
        assertEquals(listOf(crit), filled.melded)
        assertEquals(listOf(MeldChip(det, crit)), filled.wrong)
        assertEquals(1, filled.missing)
    }

    @Test
    fun pieceThatIsNotWornHasOneOpenSocketPerMateria() {
        val piece = pieces(BisSlot(6, "Leg piece", 1, 0, false, listOf(det), listOf(crit, det))).single()

        assertEquals(MeldKind.Get, piece.kind)
        assertEquals(listOf(crit, det), piece.left)
        assertEquals(2, piece.sockets)
    }

    @Test
    fun pieceThatIsNotWornKeepsWhereItLies() {
        assertEquals(HELD_COFFER, pieces(BisSlot(6, "Leg piece", 1, 0, false, emptyList(), listOf(crit), held = HELD_COFFER)).single().held)
    }

    @Test
    fun finishedPieceIsGone() {
        assertTrue(pieces(worn(listOf(det, crit), listOf(crit, det))).isEmpty())
    }
}
