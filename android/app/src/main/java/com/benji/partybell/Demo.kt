package com.benji.partybell

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

// Stands in for the PC while demo mode is on: shows made-up data and answers the phone's requests itself.
object Demo {
    private const val MELD_MS = 1_500L
    private const val BONDED = 100
    private const val UNAVAILABLE = "Not available in demo mode"

    private val handler = Handler(Looper.getMainLooper())

    val clients = DemoData.clients

    var port = clients.first().port
        private set

    fun set(context: Context, settings: AppSettings, on: Boolean) {
        if (settings.demo == on) return
        settings.demo = on
        if (on) {
            PartyService.stop(context)
            Notifier(context, settings).clear()
            resume(settings)
        } else {
            stop()
            PartyService.nudgeIfEnabled(context)
        }
    }

    fun resume(settings: AppSettings) {
        if (settings.demo && PartyState.sender == null) show()
    }

    fun follow(client: GameClient) {
        port = client.port
        PartyState.forgetRequests()
        show()
    }

    private fun show() {
        handler.removeCallbacksAndMessages(null)
        PartyState.disconnected()
        PartyState.sender = { json ->
            play(replies(JSONObject(json)))
            true
        }
        PartyState.setLink(Link.Ok)
        PartyState.setStatus(Status.Connected)
        DemoData.start(clients.first { it.port == port }.character, System.currentTimeMillis()).forEach(PartyState::apply)
    }

    private fun stop() {
        handler.removeCallbacksAndMessages(null)
        PartyState.forgetRequests()
        PartyState.disconnected()
        listOf(Bye, PartyUpdate(Party()), History(emptyList(), reset = true, all = true), CompanyUpdate(false)).forEach(PartyState::apply)
        PartyState.setStatus(Status.Off)
    }

    private fun play(steps: List<Incoming>) {
        val step = steps.firstOrNull() ?: return
        handler.postDelayed({
            PartyState.apply(step)
            play(steps.drop(1))
        }, if (step is BisUpdate) MELD_MS else 0L)
    }

    private fun replies(json: JSONObject): List<Incoming> = when (json.optString("type")) {
        "say" -> said(json)
        "invite" -> listOf(Invited(json.optLong("id"), true, "", ""))
        "finder" -> listOf(Finding(true, "", ""), ListingsUpdate(DemoData.listings(json.optInt("category"), System.currentTimeMillis()).let { if (loggedIn()) it else it.copy(list = emptyList()) }))
        "friendsrefresh" -> listOf(Refreshing(true, "", ""), FriendsUpdate(if (loggedIn()) DemoData.friends else Friends(loaded = true)))
        "extract" -> extracted()
        "meld" -> listOf(MeldRun(true, false)) + meldRun(PartyState.bis.value, json.optInt("fix", Protocol.NO_FIX))
        "stopmeld" -> meldStopped()
        "melders" -> listOf(Melders(if (loggedIn()) DemoData.melders else emptyList()))
        "readycheck" -> listOf(ReadyStarted(false, "", UNAVAILABLE))
        "answer" -> listOf(Answered(json.optBoolean("ready"), false, "", UNAVAILABLE))
        "duty" -> listOf(DutyReply(json.optString("action"), false, "", UNAVAILABLE))
        "recruit" -> listOf(Recruiting(false, "", UNAVAILABLE))
        "bislink" -> listOf(BisLinked(false, "", UNAVAILABLE, emptyList()))
        "open" -> listOf(Opened(false, "", UNAVAILABLE))
        "join" -> listOf(Joining(false, "", UNAVAILABLE))
        "block" -> listOf(Blocking(false, "", UNAVAILABLE))
        else -> emptyList()
    }

    private fun loggedIn() = PartyState.character.value != null

    private fun said(json: JSONObject): List<Incoming> {
        val channel = json.optString("channel")
        if (channel == ChatChannel.TELL) return listOf(Said(json.optLong("id"), false, "", UNAVAILABLE))
        val me = PartyState.character.value
        val echo = ChatItem(me?.name.orEmpty(), me?.job.orEmpty(), me?.role ?: 0, json.optString("text"), channel, true, System.currentTimeMillis())
        return listOf(Said(json.optLong("id"), true, "", ""), Live(echo))
    }

    private fun meldStopped(): List<Incoming> {
        handler.removeCallbacksAndMessages(null)
        return listOf(Melded(false, Reasons.STOPPED, "", 0, 0))
    }

    private fun extracted(): List<Incoming> {
        val profile = PartyState.character.value
        val count = profile?.gear.orEmpty().count { it.spiritbond >= BONDED }
        val emptied = profile?.let { it.copy(gear = it.gear.map { piece -> if (piece.spiritbond >= BONDED) piece.copy(spiritbond = 0) else piece }) }
        return listOf(CharacterUpdate(emptied), Extracted(count > 0, if (count > 0) "" else Reasons.NOTHING, "", count))
    }
}

internal fun meldRun(bis: Bis, fix: Int = Protocol.NO_FIX): List<Incoming> {
    var set = bis.set ?: return listOf(Melded(false, Reasons.NOTHING, "", 0, 0))
    val steps = mutableListOf<Incoming>()
    var count = 0
    set.meldPieces().filter { it.kind == MeldKind.Fix && (fix == Protocol.ALL_FIX || it.slot == fix) }.forEach { piece ->
        steps += Melding(piece.slot)
        set = set.copy(slots = set.slots.map { if (it.slot == piece.slot) it.copy(now = it.chips().filter { chip -> chip.matches }.mapNotNull { chip -> chip.now }) else it })
        steps += BisUpdate(bis.copy(set = set))
    }
    set.meldPieces().filter { it.kind == MeldKind.Meld }.forEach { piece ->
        steps += Melding(piece.slot)
        piece.left.forEach { meld ->
            set = set.copy(slots = set.slots.map { if (it.slot == piece.slot) it.copy(now = it.now + meld) else it })
            steps += BisUpdate(bis.copy(set = set))
            count++
        }
    }
    return steps + Melded(count > 0, if (count > 0) "" else Reasons.NOTHING, "", count, set.meldPieces().sumOf { it.missing })
}
