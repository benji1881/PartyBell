package com.benji.partybell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoTest {
    private val crit = BisMeld("Crit materia", 0, "Critical Hit", 54)
    private val det = BisMeld("Det materia", 0, "Determination", 54)

    private fun bis(vararg slots: BisSlot) = Bis("demo", BisSet("Demo set", slots.toList(), null, 2.5, emptyList()))

    @Test
    fun meldsOneMateriaAtATimeIntoEachWornPiece() {
        val steps = meldRun(bis(BisSlot(2, "Head piece", 1, 0, true, emptyList(), listOf(crit, det)), BisSlot(3, "Body piece", 1, 0, true, listOf(crit), listOf(crit, det))))

        assertEquals(listOf(Melding(2), Melding(3)), steps.filterIsInstance<Melding>())
        assertEquals(listOf(listOf(crit), listOf(crit, det), listOf(crit, det)), steps.filterIsInstance<BisUpdate>().map { it.bis.set?.slot(2)?.now })
        assertEquals(Melded(true, "", "", 3, 0), steps.last())
        assertTrue(steps.filterIsInstance<BisUpdate>().last().bis.set?.meldPieces().orEmpty().isEmpty())
    }

    @Test
    fun fixingAPieceTakesTheWrongMateriaOutAndMeldsTheRightOne() {
        val steps = meldRun(bis(BisSlot(7, "Foot piece", 1, 0, true, listOf(det, det), listOf(crit, det))), 7)

        assertEquals(listOf(listOf(det), listOf(det, crit)), steps.filterIsInstance<BisUpdate>().map { it.bis.set?.slot(7)?.now })
        assertEquals(Melded(true, "", "", 1, 0), steps.last())
    }

    @Test
    fun fixingAllTakesTheWrongMateriaOutOfEveryPiece() {
        val steps = meldRun(bis(BisSlot(6, "Leg piece", 1, 0, true, listOf(det, det), listOf(crit, det)), BisSlot(7, "Foot piece", 1, 0, true, listOf(det, det), listOf(crit, det))), Protocol.ALL_FIX)

        assertEquals(listOf(6, 7, 6, 7), steps.filterIsInstance<Melding>().map { it.slot })
        assertEquals(Melded(true, "", "", 2, 0), steps.last())
    }

    @Test
    fun leavesPiecesThatAreNotWornOrHaveNoOpenSlot() {
        val steps = meldRun(bis(BisSlot(6, "Leg piece", 1, 0, false, emptyList(), listOf(crit, det)), BisSlot(7, "Foot piece", 1, 0, true, listOf(det, det), listOf(crit, det))))

        assertEquals(listOf(Melded(false, Reasons.NOTHING, "", 0, 3)), steps)
    }

    @Test
    fun demoSetHasSeveralPiecesToMeld() {
        val pieces = DemoData.bis.set?.meldPieces().orEmpty()

        assertTrue(pieces.count { it.kind == MeldKind.Meld } > 3)
        assertTrue(meldRun(DemoData.bis).count { it is BisUpdate } > 3)
    }
}
