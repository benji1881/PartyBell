package com.benji.partybell

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Base64

sealed interface Incoming

// The answer to a request from the phone: ok, or a reason code and the game's own error text if it gave one.
sealed interface Reply : Incoming {
    val ok: Boolean
    val reason: String
    val error: String

    fun problem(describe: (String) -> String): String = error.ifEmpty { describe(reason) }
}

data class PartyUpdate(val party: Party) : Incoming

data class History(val items: List<FeedItem>, val reset: Boolean, val all: Boolean) : Incoming

data class Live(val item: FeedItem) : Incoming

data class Said(val id: Long, override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class IconsUpdate(val text: String) : Incoming

data class Answered(val ready: Boolean, override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class Dismiss(val kind: String) : Incoming

data class FriendsUpdate(val friends: Friends) : Incoming

data class CompanyUpdate(val member: Boolean) : Incoming

data class Invited(val id: Long, override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class ListingsUpdate(val listings: Listings) : Incoming

data class Finding(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class Opened(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class Joining(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class Blocking(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class Refreshing(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class PluginVersion(val version: String) : Incoming

data class QueueUpdate(val status: QueueStatus?) : Incoming

data class ReadyUpdate(val check: ReadyCheckStatus?) : Incoming

data class ReadyStarted(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class CharacterUpdate(val profile: Profile?) : Incoming

data class ItemIconsUpdate(val text: String) : Incoming

data class DutyReply(val action: String, override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class RecruitUpdate(val state: RecruitState) : Incoming

data class Recruiting(override val ok: Boolean, override val reason: String, override val error: String) : Reply

data class BisUpdate(val bis: Bis) : Incoming

data class BisLinked(override val ok: Boolean, override val reason: String, override val error: String, val choices: List<BisChoice>) : Reply

data class Extracted(override val ok: Boolean, override val reason: String, override val error: String, val count: Int) : Reply {
    val text: String
        get() = when {
            ok -> "Extracted $count materia"
            count > 0 -> "Extracted $count materia. ${problem(Reasons::extract)}"
            else -> problem(Reasons::extract)
        }
}

data class Melded(override val ok: Boolean, override val reason: String, override val error: String, val count: Int, val skipped: Int, val pieces: Int = 0, val closest: Boolean = false) : Reply {
    val text: String
        get() = if (closest) "$outcome. Went to the closest city" else outcome

    private val outcome: String
        get() = when {
            reason == Reasons.NEEDS_MELDER && pieces > 0 -> (if (count > 0) "Melded $count materia. " else "") + if (pieces == 1) "1 piece needs a materia melder" else "$pieces pieces need a materia melder"
            !ok && reason == Reasons.NOTHING && skipped > 0 -> "The materia to meld isn't in your inventory"
            !ok -> problem(Reasons::meld)
            reason.isNotEmpty() -> "Melded $count materia. ${Reasons.meld(reason)}"
            skipped > 0 -> "Melded $count materia, $skipped still to meld"
            else -> "Melded $count materia"
        }
}

data class Melding(val slot: Int) : Incoming

data class MeldRun(val on: Boolean, val travelling: Boolean) : Incoming

data class MelderTown(val id: Int, val name: String)

data class Melders(val towns: List<MelderTown>) : Incoming

data object Bye : Incoming

data class SavedTells(val tells: List<ChatItem>, val viewed: Map<String, Long>)

data class Challenge(val version: Int, val nonce: ByteArray, val ephemeral: ByteArray)

object Protocol {
    const val VERSION = 10
    const val NO_FIX = -1
    const val ALL_FIX = -2

    fun parse(text: String): Incoming? = try {
        val json = JSONObject(text)
        when (json.optString("type")) {
            "party" -> PartyUpdate(party(json))
            "history" -> History(objects(json, "items").mapNotNull(::item), json.optBoolean("reset"), json.optBoolean("all"))
            "said" -> Said(json.optLong("id"), json.optBoolean("ok"), json.optString("reason"), error(json))
            "icons" -> IconsUpdate(text)
            "answered" -> Answered(json.optBoolean("ready"), json.optBoolean("ok"), json.optString("reason"), error(json))
            "dismiss" -> Dismiss(json.optString("kind"))
            "friends" -> FriendsUpdate(friends(json))
            "company" -> CompanyUpdate(json.optBoolean("member"))
            "invited" -> Invited(json.optLong("id"), json.optBoolean("ok"), json.optString("reason"), error(json))
            "listings" -> ListingsUpdate(listings(json))
            "finding" -> Finding(json.optBoolean("ok"), json.optString("reason"), error(json))
            "opened" -> Opened(json.optBoolean("ok"), json.optString("reason"), error(json))
            "joining" -> Joining(json.optBoolean("ok"), json.optString("reason"), error(json))
            "blocking" -> Blocking(json.optBoolean("ok"), json.optString("reason"), error(json))
            "refreshing" -> Refreshing(json.optBoolean("ok"), json.optString("reason"), error(json))
            "plugin" -> PluginVersion(json.optString("version"))
            "queuestatus" -> QueueUpdate(json.optJSONObject("status")?.let(::queue))
            "readystate" -> ReadyUpdate(json.optJSONObject("check")?.let(::readyCheck))
            "readystarted" -> ReadyStarted(json.optBoolean("ok"), json.optString("reason"), error(json))
            "character" -> CharacterUpdate(json.optJSONObject("character")?.let(::profile))
            "itemicons" -> ItemIconsUpdate(text)
            "duty" -> DutyReply(json.optString("action"), json.optBoolean("ok"), json.optString("reason"), error(json))
            "recruit" -> RecruitUpdate(recruit(json))
            "recruiting" -> Recruiting(json.optBoolean("ok"), json.optString("reason"), error(json))
            "bis" -> BisUpdate(Bis(json.optString("link").takeIf { !json.isNull("link") }, json.optJSONObject("set")?.let(::bis), json.optBoolean("failed"), objects(json, "plan").map { BisSlot(it.optInt("slot"), it.optString("name"), it.optInt("level"), it.optLong("icon"), true, melds(it, "now"), melds(it, "bis")) }))
            "bislinked" -> BisLinked(json.optBoolean("ok"), json.optString("reason"), error(json), objects(json, "choices").map { BisChoice(it.optString("name"), it.optString("link"), it.optDouble("gcd"), bisStats(it)) })
            "extracted" -> Extracted(json.optBoolean("ok"), json.optString("reason"), error(json), json.optInt("count"))
            "melded" -> Melded(json.optBoolean("ok"), json.optString("reason"), error(json), json.optInt("count"), json.optInt("skipped"), json.optInt("pieces"), json.optBoolean("closest"))
            "melders" -> Melders(objects(json, "towns").map { MelderTown(it.optInt("id"), it.optString("name")) })
            "melding" -> Melding(json.optInt("slot"))
            "meldrun" -> MeldRun(json.optBoolean("on"), json.optBoolean("travelling"))
            "bye" -> Bye
            else -> item(json)?.let(::Live)
        }
    } catch (_: JSONException) {
        null
    }

    fun challenge(text: String): Challenge? = try {
        val json = JSONObject(text)
        val nonce = Base64.getDecoder().decode(json.getString("nonce"))
        Challenge(json.optInt("v", 1), nonce, Base64.getDecoder().decode(json.optString("ephemeral"))).takeIf { nonce.size == Crypto.NONCE_SIZE }
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun savedTells(saved: SavedTells): String = JSONObject()
        .put("tells", JSONArray(saved.tells.map(::chat)))
        .put("viewed", JSONObject(saved.viewed))
        .toString()

    fun savedTells(text: String): SavedTells? = try {
        val json = JSONObject(text)
        val viewed = json.optJSONObject("viewed") ?: JSONObject()
        SavedTells(
            objects(json, "tells").mapNotNull { item(it) as? ChatItem },
            viewed.keys().asSequence().associateWith { viewed.optLong(it) },
        )
    } catch (_: JSONException) {
        null
    }

    fun hello(id: String, handshake: Handshake, icons: String): String = JSONObject()
        .put("v", VERSION)
        .put("id", id)
        .put("nonce", Base64.getEncoder().encodeToString(handshake.nonce))
        .put("ephemeral", Base64.getEncoder().encodeToString(handshake.ephemeral))
        .put("proof", Base64.getEncoder().encodeToString(handshake.proof))
        .put("icons", icons)
        .toString()

    fun say(id: Long, channel: String, text: String, to: String): String = JSONObject()
        .put("type", "say")
        .put("id", id)
        .put("channel", channel)
        .put("text", text)
        .put("to", to)
        .toString()

    fun invite(id: Long, friend: Friend): String = JSONObject()
        .put("type", "invite")
        .put("id", id)
        .put("name", friend.name)
        .put("world", friend.world)
        .toString()

    fun finder(category: Int): String = JSONObject()
        .put("type", "finder")
        .put("category", category)
        .toString()

    fun itemIcons(ids: List<Long>): String = JSONObject()
        .put("type", "itemicons")
        .put("ids", JSONArray(ids))
        .toString()

    fun refreshFriends(): String = JSONObject()
        .put("type", "friendsrefresh")
        .toString()

    fun startReadyCheck(): String = JSONObject()
        .put("type", "readycheck")
        .toString()

    fun extract(): String = JSONObject()
        .put("type", "extract")
        .toString()

    fun meld(town: Int, travel: Boolean, fix: Int = NO_FIX, crafters: Boolean = false): String = JSONObject()
        .put("type", "meld")
        .apply { if (town != 0) put("town", town) }
        .put("travel", travel)
        .put("crafters", crafters)
        .apply { if (fix != NO_FIX) put("fix", fix) }
        .toString()

    fun melders(): String = JSONObject()
        .put("type", "melders")
        .toString()

    fun stopMeld(): String = JSONObject()
        .put("type", "stopmeld")
        .toString()

    fun open(id: String): String = JSONObject()
        .put("type", "open")
        .put("id", id)
        .toString()

    fun join(id: String): String = JSONObject()
        .put("type", "join")
        .put("id", id)
        .toString()

    fun block(id: String): String = JSONObject()
        .put("type", "block")
        .put("id", id)
        .toString()

    fun answer(ready: Boolean): String = JSONObject()
        .put("type", "answer")
        .put("ready", ready)
        .toString()

    fun duty(action: String): String = JSONObject()
        .put("type", "duty")
        .put("action", action)
        .toString()

    fun recruit(form: RecruitForm): String = JSONObject()
        .put("type", "recruit")
        .put("category", form.category)
        .put("duty", form.duty)
        .put("objective", form.objective)
        .put("completion", form.completion)
        .put("loot", form.loot)
        .put("mode", form.mode)
        .put("slots", JSONArray(form.slots))
        .put("itemLevel", form.itemLevel)
        .apply { form.password?.let { put("password", it) } }
        .put("beginners", form.beginners)
        .put("onePerJob", form.onePerJob)
        .put("noSpectators", form.noSpectators)
        .put("comment", form.comment)
        .toString()

    fun bisLink(link: String): String = JSONObject()
        .put("type", "bislink")
        .put("link", link)
        .toString()

    private fun error(json: JSONObject) = GameText.clean(json.optString("error"))

    private fun recruit(json: JSONObject) = RecruitState(
        json.optBoolean("open"),
        objects(json, "duties").map { RecruitDuty(it.optInt("category"), it.optLong("id"), it.optString("name"), it.optInt("mode")) },
    )

    private fun party(json: JSONObject) = Party(
        members = objects(json, "members").map {
            Member(
                name = it.optString("name"),
                world = it.optString("world"),
                job = it.optString("job"),
                role = it.optInt("role"),
                level = it.optInt("level"),
                leader = it.optBoolean("leader"),
                group = it.optInt("group"),
            )
        },
        capacity = json.optInt("capacity", Party.GROUP_SIZE),
    )

    private fun friends(json: JSONObject) = Friends(
        loaded = json.optBoolean("loaded"),
        list = objects(json, "friends").map {
            Friend(
                name = it.optString("name"),
                world = it.optString("world"),
                job = it.optString("job"),
                role = it.optInt("role"),
                status = FriendStatus.of(it.optString("status")),
            )
        },
    )

    private fun listings(json: JSONObject) = Listings(
        category = json.optInt("category"),
        time = json.optLong("time"),
        list = objects(json, "listings").map {
            Listing(
                id = it.optString("id"),
                duty = it.optString("duty"),
                code = it.optString("code"),
                category = it.optInt("category"),
                tier = it.optString("tier"),
                description = GameText.clean(it.optString("description")),
                leader = it.optString("leader"),
                world = it.optString("world"),
                seconds = it.optInt("seconds"),
                ilvl = it.optInt("ilvl"),
                slots = objects(it, "slots").map { slot -> Slot(slot.optString("job"), slot.optInt("role")) },
                jobs = strings(it, "jobs"),
                fits = it.optBoolean("fits"),
                own = it.optBoolean("own"),
                locked = it.optBoolean("locked"),
                practice = it.optBoolean("practice"),
                loot = it.optBoolean("loot"),
                completion = it.optBoolean("completion"),
                cleared = it.optBoolean("cleared"),
                beginners = it.optBoolean("beginners"),
                blocked = it.optBoolean("blocked"),
            )
        },
    )

    private fun queue(json: JSONObject) = QueueStatus(
        state = QueueState.of(json.optString("state")),
        job = json.optString("job"),
        duties = strings(json, "duties"),
        entered = json.optLong("entered"),
        ready = json.optLong("ready"),
        expires = json.optLong("expires"),
        position = json.optInt("position", -1),
        wait = json.optInt("wait", -1),
        counts = objects(json, "counts").map { QueueCount(it.optString("role"), it.optInt("found"), it.optInt("needed")) },
        actions = json.optBoolean("actions"),
    )

    private fun readyCheck(json: JSONObject) = ReadyCheckStatus(
        state = ReadyState.of(json.optString("state")),
        expires = json.optLong("expires"),
        actions = json.optBoolean("actions"),
        count = json.optInt("count"),
        names = strings(json, "names"),
    )

    private fun profile(json: JSONObject) = Profile(
        name = json.optString("name"),
        world = json.optString("world"),
        dataCenter = json.optString("dataCenter"),
        job = json.optString("job"),
        jobName = json.optString("jobName"),
        role = json.optInt("role"),
        level = json.optInt("level"),
        max = json.optBoolean("max"),
        exp = json.optLong("exp"),
        expNeeded = json.optLong("expNeeded"),
        itemLevel = json.optInt("itemLevel"),
        zone = json.optString("zone"),
        area = json.optString("area"),
        instance = json.optInt("instance"),
        gear = objects(json, "gear").map {
            GearPiece(
                slot = it.optInt("slot"),
                name = it.optString("name"),
                level = it.optInt("level"),
                condition = it.optInt("condition"),
                spiritbond = it.optInt("spiritbond"),
                icon = it.optLong("icon"),
                category = it.optString("category"),
                stats = objects(it, "stats").map { stat -> ItemStat(stat.optString("name"), stat.optString("value")) },
                bonuses = objects(it, "bonuses").map { bonus -> ItemBonus(bonus.optString("name"), bonus.optInt("value")) },
            )
        },
        currencies = objects(json, "currencies").map { Currency(it.optLong("id"), it.optString("name"), it.optLong("count")) },
    )

    private fun item(json: JSONObject): FeedItem? = when (json.optString("type")) {
        "event" -> EventKind.of(json.optString("kind"))?.let {
            PartyEventItem(
                it,
                json.optString("name"),
                json.optString("job"),
                json.optInt("role"),
                json.optLong("time"),
                json.optInt("count"),
                json.optString("detail"),
                json.optBoolean("answerable"),
                strings(json, "names"),
            )
        }
        "chat" -> ChatItem(
            json.optString("name"),
            json.optString("job"),
            json.optInt("role"),
            GameText.clean(json.optString("text")),
            json.optString("channel"),
            json.optBoolean("self"),
            json.optLong("time"),
            json.optString("peer"),
            json.optString("listing"),
            GameText.clean(json.optString("link")),
        )
        else -> null
    }

    private fun chat(item: ChatItem): JSONObject = JSONObject()
        .put("type", "chat")
        .put("name", item.name)
        .put("job", item.job)
        .put("role", item.role)
        .put("text", item.text)
        .put("channel", item.channel)
        .put("self", item.self)
        .put("time", item.time)
        .put("peer", item.peer)
        .put("listing", item.listing)
        .put("link", item.link)

    private fun strings(json: JSONObject, key: String): List<String> {
        val array = json.optJSONArray(key) ?: return emptyList()
        return List(array.length()) { array.optString(it) }
    }

    private fun bis(json: JSONObject) = BisSet(
        name = json.optString("name"),
        slots = objects(json, "slots").map { BisSlot(it.optInt("slot"), it.optString("name"), it.optInt("level"), it.optLong("icon"), it.optBoolean("done"), melds(it, "now"), melds(it, "bis"), stats(it, "relic"), it.optDouble("gain", 0.0), it.optString("held"), costs(it)) }.sortedBy { it.slot },
        food = json.optJSONObject("food")?.let { BisItem(it.optString("name"), it.optLong("icon")) },
        gcd = json.optDouble("gcd"),
        stats = bisStats(json),
        gain = json.optDouble("gain", 0.0),
        needs = objects(json, "needs").map { BisNeed(it.optString("name"), it.optLong("icon"), it.optInt("need"), it.optInt("have"), it.optInt("weeks"), it.optInt("cap"), it.optInt("left")) },
    )

    private fun costs(json: JSONObject) = objects(json, "cost").map { BisCost(it.optString("name"), it.optLong("icon"), it.optInt("count")) }

    private fun melds(json: JSONObject, key: String) = objects(json, key).map { BisMeld(it.optString("name"), it.optLong("icon"), it.optString("stat"), it.optInt("value")) }

    private fun bisStats(json: JSONObject): List<BisStat> = stats(json, "stats")

    private fun stats(json: JSONObject, key: String) = objects(json, key).map { BisStat(it.optString("name"), it.optInt("value")) }

    private fun objects(json: JSONObject, key: String): List<JSONObject> {
        val array = json.optJSONArray(key) ?: return emptyList()
        return List(array.length()) { array.getJSONObject(it) }
    }
}
