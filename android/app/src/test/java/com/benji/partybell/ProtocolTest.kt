package com.benji.partybell

import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProtocolTest {
    @Test
    fun readyCheckResultNamesWhoIsNotReady() {
        val item = (Protocol.parse("""{"type":"event","kind":"readycheckdone","count":3,"names":["A B","C D"],"time":1}""") as Live).item as PartyEventItem
        assertEquals("Not ready: A B, C D and 1 more", item.text)
        assertEquals("2 not ready", notReadyText(2, emptyList()))
        assertEquals("Everyone is ready", notReadyText(0, emptyList()))
    }

    @Test
    fun readsTheRunningReadyCheck() {
        val update = Protocol.parse("""{"type":"readystate","check":{"state":"asking","expires":5,"actions":true,"count":0,"names":[]}}""") as ReadyUpdate
        assertEquals(ReadyCheckStatus(ReadyState.Asking, 5, true, 0, emptyList()), update.check)
        assertEquals(ReadyUpdate(null), Protocol.parse("""{"type":"readystate","check":null}"""))
    }

    @Test
    fun readsWhyAReadyCheckDidNotStart() {
        val reply = Protocol.parse("""{"type":"readystarted","ok":false,"reason":"not leader"}""") as ReadyStarted
        assertEquals("Only the party leader can start a ready check", reply.problem(Reasons::startReadyCheck))
    }

    @Test
    fun asksToBlacklistAHostAndReadsTheAnswer() {
        val request = JSONObject(Protocol.block("12"))
        assertEquals("block", request.getString("type"))
        assertEquals("12", request.getString("id"))
        assertEquals(Blocking(true, "", ""), Protocol.parse("""{"type":"blocking","ok":true}"""))
        val reply = Protocol.parse("""{"type":"blocking","ok":false,"reason":"not found"}""") as Blocking
        assertEquals("The listing is gone", reply.problem(Reasons::block))
    }

    private fun base64(size: Int) = Base64.getEncoder().encodeToString(ByteArray(size))

    @Test
    fun partyIsRead() {
        val text = """{"type":"party","capacity":8,"members":[{"name":"A B","world":"Odin","job":"WAR","role":1,"level":100,"leader":true}]}"""
        val party = (Protocol.parse(text) as PartyUpdate).party

        assertEquals(8, party.capacity)
        assertEquals(Member("A B", "Odin", "WAR", 1, 100, leader = true, group = 0), party.members.single())
    }

    @Test
    fun unknownOrBrokenMessagesAreIgnored() {
        listOf("", "not json", "[]", "{}", """{"type":"something new"}""").forEach { assertNull(it, Protocol.parse(it)) }
    }

    @Test
    fun theGamesOwnErrorWinsOverTheReason() {
        val refused = Protocol.parse("""{"type":"invited","id":4,"ok":false,"reason":"game","error":"The party is full."}""") as Invited
        val offline = Protocol.parse("""{"type":"invited","id":5,"ok":false,"reason":"offline"}""") as Invited

        assertEquals("The party is full.", refused.problem(Reasons::invite))
        assertEquals("They're offline", offline.problem(Reasons::invite))
    }

    @Test
    fun challengeNeedsAFullNonce() {
        assertNotNull(Protocol.challenge("""{"v":9,"nonce":"${base64(Crypto.NONCE_SIZE)}","ephemeral":""}"""))
        assertNull(Protocol.challenge("""{"v":9,"nonce":"${base64(4)}"}"""))
        assertNull(Protocol.challenge("""{"v":9,"nonce":"not base64!"}"""))
        assertNull(Protocol.challenge("""{"v":9}"""))
    }

    @Test
    fun savedTellsComeBackUnchanged() {
        val tell = ChatItem("A B", "WAR", 1, "hi \"there\"", ChatChannel.TELL, self = false, time = 12, peer = "A B@Odin")
        val saved = SavedTells(listOf(tell), mapOf("tell:A B@Odin" to 12L))

        assertEquals(saved, Protocol.savedTells(Protocol.savedTells(saved)))
        assertNull(Protocol.savedTells("not json"))
    }

    @Test
    fun tellCarriesItsRecipient() {
        val say = JSONObject(Protocol.say(3, ChatChannel.TELL, "hi", "A B@Odin"))

        assertEquals("say", say.getString("type"))
        assertEquals(3L, say.getLong("id"))
        assertEquals("A B@Odin", say.getString("to"))
    }

    @Test
    fun saysHowTheMateriaWorkWent() {
        fun text(json: String) = when (val reply = Protocol.parse(json)) {
            is Extracted -> reply.text
            is Melded -> reply.text
            else -> null
        }

        assertEquals("Extracted 3 materia", text("""{"type":"extracted","ok":true,"count":3}"""))
        assertEquals("Extracted 1 materia. Your inventory is full", text("""{"type":"extracted","ok":false,"reason":"bags full","count":1}"""))
        assertEquals("No gear is ready for extraction", text("""{"type":"extracted","ok":false,"reason":"nothing","count":0}"""))
        assertEquals("Melded 5 materia, 2 still to meld", text("""{"type":"melded","ok":true,"count":5,"skipped":2}"""))
        assertEquals("Melded 5 materia", text("""{"type":"melded","ok":true,"count":5,"skipped":0}"""))
        assertEquals("The materia to meld isn't in your inventory", text("""{"type":"melded","ok":false,"reason":"nothing","count":0,"skipped":4}"""))
        assertEquals("Nothing to meld into the gear you're wearing", text("""{"type":"melded","ok":false,"reason":"nothing","count":0,"skipped":0}"""))
    }

    @Test
    fun readsThePiecesToMeldByPriority() {
        val update = Protocol.parse("""{"type":"bis","link":null,"set":null,"failed":false,"plan":[{"slot":3,"name":"Coat","level":710,"icon":5,"now":[],"bis":[{"name":"Materia","icon":7,"stat":"Critical Hit","value":54}]}]}""") as BisUpdate
        assertEquals(listOf(3), update.bis.plan.map { it.slot })
        assertEquals(MeldKind.Meld, update.bis.shown!!.meldPieces().single().kind)
    }

    @Test
    fun readsWhereAPieceThatIsNotWornLies() {
        val slots = (Protocol.parse("""{"type":"bis","link":"demo","set":{"name":"Set","slots":[{"slot":3,"held":"retainer"},{"slot":4}]}}""") as BisUpdate).bis.set!!.slots

        assertEquals(listOf(HELD_RETAINER, ""), slots.map { it.held })
    }

    @Test
    fun readsWhatThePiecesStillToGetCost() {
        val set = (Protocol.parse("""{"type":"bis","link":"demo","set":{"name":"Set","slots":[{"slot":3,"cost":[{"name":"Stones","icon":9,"count":825}]},{"slot":4}],"needs":[{"name":"Stones","icon":9,"need":825,"have":140,"weeks":2,"cap":450,"left":360}]}}""") as BisUpdate).bis.set!!

        assertEquals(listOf(listOf(BisCost("Stones", 9, 825)), emptyList()), set.slots.map { it.cost })
        assertEquals(listOf(BisNeed("Stones", 9, 825, 140, 2, 450, 360)), set.needs)
        assertEquals(setOf(0L, 9L), set.icons)
    }

    @Test
    fun readsThePieceBeingMelded() {
        assertEquals(Melding(7), Protocol.parse("""{"type":"melding","slot":7}"""))
    }

    @Test
    fun readsTheTripToTheMelder() {
        assertEquals(MeldRun(true, true), Protocol.parse("""{"type":"meldrun","on":true,"travelling":true}"""))
        assertEquals(MeldRun(false, false), Protocol.parse("""{"type":"meldrun","on":false,"travelling":false}"""))
    }

    @Test
    fun asksToMeldAtAPickedCity() {
        val picked = JSONObject(Protocol.meld(131, false))
        assertEquals("meld", picked.getString("type"))
        assertEquals(131, picked.getInt("town"))
        assertEquals(false, picked.getBoolean("travel"))
        val closest = JSONObject(Protocol.meld(0, true))
        assertEquals(false, closest.has("town"))
        assertEquals(true, closest.getBoolean("travel"))
        assertEquals(false, closest.has("fix"))
        assertEquals(false, closest.getBoolean("crafters"))
        assertEquals(true, JSONObject(Protocol.meld(0, true, crafters = true)).getBoolean("crafters"))
        assertEquals(7, JSONObject(Protocol.meld(0, true, 7)).getInt("fix"))
    }

    @Test
    fun readsTheCitiesWithAMelder() {
        assertEquals("melders", JSONObject(Protocol.melders()).getString("type"))
        assertEquals(Melders(listOf(MelderTown(129, "Harbor Town"), MelderTown(131, "Desert Town"))), Protocol.parse("""{"type":"melders","towns":[{"id":129,"name":"Harbor Town"},{"id":131,"name":"Desert Town"}]}"""))
        assertEquals(Melders(emptyList()), Protocol.parse("""{"type":"melders","towns":[]}"""))
    }

    @Test
    fun saysWhenTheMeldWentToTheClosestCity() {
        fun text(json: String) = (Protocol.parse(json) as Melded).text
        assertEquals("Melded 5 materia. Went to the closest city", text("""{"type":"melded","ok":true,"count":5,"skipped":0,"closest":true}"""))
        assertEquals("Melded 5 materia", text("""{"type":"melded","ok":true,"count":5,"skipped":0,"closest":false}"""))
    }

    @Test
    fun asksToStopMelding() {
        assertEquals("stopmeld", JSONObject(Protocol.stopMeld()).getString("type"))
    }

    @Test
    fun saysWhyTheMelderWasNotVisited() {
        fun text(json: String) = (Protocol.parse(json) as Melded).text

        assertEquals("3 pieces need a materia melder", text("""{"type":"melded","ok":false,"reason":"needs melder","count":0,"skipped":5,"pieces":3}"""))
        assertEquals("Melded 2 materia. 1 piece needs a materia melder", text("""{"type":"melded","ok":false,"reason":"needs melder","count":2,"skipped":1,"pieces":1}"""))
        assertEquals("Not enough gil for the materia melder", text("""{"type":"melded","ok":false,"reason":"no gil","count":0,"skipped":2,"pieces":2}"""))
        assertEquals("The Lifestream plugin isn't installed", text("""{"type":"melded","ok":false,"reason":"no lifestream","count":0,"skipped":2,"pieces":2}"""))
        assertEquals("Melding stopped", text("""{"type":"melded","ok":false,"reason":"stopped","count":0,"skipped":2}"""))
        assertEquals("Melded 1 materia. Melding stopped", text("""{"type":"melded","ok":true,"reason":"stopped","count":1,"skipped":2}"""))
        assertEquals("Melded 4 materia. Not enough gil for the materia melder", text("""{"type":"melded","ok":true,"reason":"no gil","count":4,"skipped":2,"pieces":1}"""))
        assertEquals("Melded 4 materia. 1 piece needs a materia melder", text("""{"type":"melded","ok":true,"reason":"needs melder","count":4,"skipped":2,"pieces":1}"""))
    }
}
