package com.benji.partybell

// Turns the plugin's reason codes (plugin/Reason.cs) into text for the phone.
object Reasons {
    const val NOT_CONNECTED = "Not connected"
    const val NO_ANSWER = "Disconnected before the game answered"
    const val TOO_LONG = "Too long for the game chat"
    const val COMMAND = "Commands can't be sent from the phone"

    // Used by the phone itself when a request couldn't be sent.
    const val OFFLINE = "offline"

    const val NOTHING = "nothing"
    const val NEEDS_MELDER = "needs melder"
    const val STOPPED = "stopped"
    const val BUSY = "busy"

    private const val DISABLED = "disabled"
    private const val NOT_READY = "not ready"
    private const val IN_DUTY = "in duty"
    private const val WINDOW_OPEN = "window open"
    private const val GAME_NOT_READY = "The game isn't ready"
    private const val GAME_REFUSED = "The game refused it"
    private const val REQUEST_REFUSED = "The game refused the request"

    fun chat(code: String) = when (code) {
        DISABLED -> "Writing from phones is off in the plugin"
        "too long" -> TOO_LONG
        "command" -> COMMAND
        "no party" -> "You're not in a party"
        "no alliance" -> "You're not in an alliance"
        "no fc" -> "You're not in a Free Company"
        NOT_READY -> GAME_NOT_READY
        "invalid" -> "Not a valid name"
        "unsupported" -> "The game can't show some of these characters"
        "not delivered" -> "The game couldn't deliver the tell"
        else -> GAME_REFUSED
    }

    fun invite(code: String) = when (code) {
        DISABLED -> "Party invites from phones are off in the plugin"
        "party full" -> "Your party is full"
        "not leader" -> "Only the party leader can invite"
        "not found" -> "Not on your friend list"
        OFFLINE -> "They're offline"
        NOT_READY -> GAME_NOT_READY
        else -> "The game refused the invite"
    }

    fun find(code: String) = when (code) {
        NOT_READY -> GAME_NOT_READY
        IN_DUTY -> "The Party Finder can't be read in a duty"
        WINDOW_OPEN -> "The Party Finder is open in the game"
        else -> REQUEST_REFUSED
    }

    fun friends(code: String) = when (code) {
        NOT_READY -> GAME_NOT_READY
        WINDOW_OPEN -> "Your friend list is open in the game"
        else -> REQUEST_REFUSED
    }

    fun open(code: String) = when (code) {
        NOT_READY -> GAME_NOT_READY
        IN_DUTY -> "The Party Finder can't be opened in a duty"
        else -> "The game couldn't open the listing"
    }

    fun join(code: String) = when (code) {
        DISABLED -> "Joining listings from phones is off in the plugin"
        NOT_READY -> GAME_NOT_READY
        IN_DUTY -> "You can't join a party in a duty"
        "busy" -> "Already joining a party"
        "timeout" -> "The game didn't let you join"
        else -> "The game couldn't join the party"
    }

    fun block(code: String) = when (code) {
        NOT_READY -> GAME_NOT_READY
        IN_DUTY -> "You can't blacklist a host in a duty"
        WINDOW_OPEN -> "A window is in the way in the game"
        "not found" -> "The listing is gone"
        BUSY -> "Already blacklisting a host"
        "timeout" -> "The game didn't answer"
        else -> "The game couldn't blacklist the host"
    }

    fun recruit(code: String) = when (code) {
        DISABLED -> "Posting listings from phones is off in the plugin"
        NOT_READY -> GAME_NOT_READY
        IN_DUTY -> "You can't recruit in a duty"
        "queued" -> "You're in a duty queue"
        "in party" -> "You're already in a party"
        "recruiting" -> "You're already recruiting"
        WINDOW_OPEN -> "The recruitment window is open in the game"
        "not found" -> "That duty isn't in the game's list"
        "too long" -> "The comment is too long"
        "busy" -> "Already posting a listing"
        "timeout" -> "The game didn't post the listing"
        OFFLINE -> NOT_CONNECTED
        else -> "The game couldn't post the listing"
    }

    fun startReadyCheck(code: String) = when (code) {
        DISABLED -> "Starting ready checks from phones is off in the plugin"
        "no party" -> "You're not in a party"
        "not leader" -> "Only the party leader can start a ready check"
        "busy" -> "A ready check is already running"
        NOT_READY -> GAME_NOT_READY
        OFFLINE -> NOT_CONNECTED
        else -> GAME_REFUSED
    }

    fun duty(code: String) = when (code) {
        DISABLED -> "Accepting duties from phones is off in the plugin"
        "not queued" -> "You're not in the queue"
        NOT_READY -> "The duty isn't waiting for you"
        "no window" -> "The duty window isn't open in the game"
        OFFLINE -> NOT_CONNECTED
        else -> GAME_REFUSED
    }

    fun bis(code: String) = when (code) {
        NOT_READY -> GAME_NOT_READY
        "invalid" -> "Not an Etro or xivgear link"
        "not found" -> "Couldn't read that set"
        "wrong job" -> "That set is for another job"
        "too long" -> "That link is too long"
        OFFLINE -> NOT_CONNECTED
        else -> REQUEST_REFUSED
    }

    fun extract(code: String) = when (code) {
        NOTHING -> "No gear is ready for extraction"
        "bags full" -> "Your inventory is full"
        else -> materia(code)
    }

    fun meld(code: String) = when (code) {
        NOTHING -> "Nothing to meld into the gear you're wearing"
        NEEDS_MELDER -> "Some pieces need a materia melder"
        STOPPED -> "Melding stopped"
        "melder locked" -> "You haven't unlocked materia melders in the game"
        "no gil" -> "Not enough gil for the materia melder"
        "no lifestream" -> "The Lifestream plugin isn't installed"
        "no vnavmesh" -> "The MappingTheRealm plugin isn't installed"
        "no melder" -> "No materia melder near an aetheryte you've attuned to"
        "unreachable" -> "Couldn't get to the materia melder"
        "no retrieval" -> "You can't take the materia out of that piece"
        "bags full" -> "Your inventory is full"
        else -> materia(code)
    }

    private fun materia(code: String) = when (code) {
        DISABLED -> "Melding and extracting materia from phones is off in the plugin"
        NOT_READY -> "You can't do that in the game right now"
        "locked" -> "You haven't unlocked that in the game"
        "busy" -> "Already working on your materia"
        "no window" -> "The game didn't open the window"
        OFFLINE -> NOT_CONNECTED
        else -> GAME_REFUSED
    }

    fun readyCheck(code: String) = when (code) {
        DISABLED -> "Answering from phones is off in the plugin"
        "no ready check" -> "The ready check is over"
        "answered" -> "Already answered in game"
        "no prompt" -> "The ready check window isn't open"
        OFFLINE -> NOT_CONNECTED
        else -> GAME_REFUSED
    }
}
