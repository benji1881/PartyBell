package com.benji.partybell

data class Member(
    val name: String,
    val world: String,
    val job: String,
    val role: Int,
    val level: Int,
    val leader: Boolean,
    val group: Int,
)

data class Party(val members: List<Member> = emptyList(), val capacity: Int = GROUP_SIZE) {
    companion object {
        const val GROUP_SIZE = 8
    }

    val isAlliance: Boolean
        get() = capacity > GROUP_SIZE
}

val QUICK_REPLIES = listOf("o/", "omw", "brb", "1 min", "ty!")

object ChatChannel {
    const val PARTY = "party"
    const val ALLIANCE = "alliance"
    const val FC = "fc"
    const val TELL = "tell"
    private const val TELL_PREFIX = "tell:"

    fun conversation(channel: String, peer: String) = if (channel == TELL) TELL_PREFIX + peer else channel

    fun tell(peer: String) = TELL_PREFIX + peer

    fun channelOf(conversation: String) = if (isTell(conversation)) TELL else conversation

    fun peerOf(conversation: String) = if (isTell(conversation)) conversation.removePrefix(TELL_PREFIX) else ""

    fun isTell(conversation: String) = conversation.startsWith(TELL_PREFIX)

    fun isParty(conversation: String) = conversation == PARTY || conversation == ALLIANCE

    fun nameOf(peer: String) = peer.substringBefore('@')

    fun worldOf(peer: String) = peer.substringAfter('@', "")

    fun title(conversation: String) = when (conversation) {
        PARTY -> "Party"
        ALLIANCE -> "Alliance"
        FC -> "Free Company"
        else -> nameOf(peerOf(conversation))
    }
}

enum class Status(val label: String) {
    Off("Offline"),
    Connecting("Connecting…"),
    Connected("Connected"),
    NotPaired("Not paired"),
    UpdatePlugin("Update the plugin"),
    UpdateApp("Update the app"),
}

enum class Link { Ok, Searching, Failed }

enum class EventKind(val key: String, val notify: NotifyKind) {
    Joined("joined", NotifyKind.Joined),
    Left("left", NotifyKind.Left),
    Full("full", NotifyKind.Full),
    Disbanded("disbanded", NotifyKind.Disbanded),
    ReadyCheck("readycheck", NotifyKind.ReadyCheck),
    ReadyCheckDone("readycheckdone", NotifyKind.ReadyCheck),
    Queue("queue", NotifyKind.Queue);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

sealed interface FeedItem {
    val time: Long
}

data class PartyEventItem(
    val kind: EventKind,
    val name: String,
    val job: String,
    val role: Int,
    override val time: Long,
    val count: Int = 0,
    val detail: String = "",
    val answerable: Boolean = false,
    val names: List<String> = emptyList(),
) : FeedItem {
    val text: String
        get() = when (kind) {
            EventKind.Joined -> "$name joined"
            EventKind.Left -> "$name left"
            EventKind.Full -> "Party full"
            EventKind.Disbanded -> "Party disbanded"
            EventKind.ReadyCheck -> "Ready check"
            EventKind.ReadyCheckDone -> notReadyText(count, names)
            EventKind.Queue -> "$detail is ready"
        }
}

fun notReadyText(count: Int, names: List<String>) = when {
    count == 0 -> "Everyone is ready"
    names.isEmpty() -> "$count not ready"
    names.size < count -> "Not ready: ${names.joinToString(", ")} and ${count - names.size} more"
    else -> "Not ready: ${names.joinToString(", ")}"
}

fun groupText(kind: EventKind, names: List<String>, shown: Int) = "${listNames(names, shown)} ${verb(kind)}"

fun verb(kind: EventKind) = if (kind == EventKind.Left) "left" else "joined"

fun listNames(names: List<String>, shown: Int): String = when {
    names.size == 1 -> names[0]
    names.size <= shown + 1 -> "${names.dropLast(1).joinToString(", ")} and ${names.last()}"
    else -> "${names.take(shown).joinToString(", ")} and ${names.size - shown} others"
}

data class ChatItem(
    val name: String,
    val job: String,
    val role: Int,
    val text: String,
    val channel: String,
    val self: Boolean,
    override val time: Long,
    val peer: String = "",
    val listing: String = "",
    val link: String = "",
) : FeedItem {
    val preview: String
        get() = preview(text, link)

    val conversation: String
        get() = ChatChannel.conversation(channel, peer)

    val kept: Boolean
        get() = !ChatChannel.isParty(channel)
}

fun preview(text: String, link: String) = listOf(text, link).filter(String::isNotEmpty).joinToString(" ")

enum class SendState { Sending, Sent, Failed }

data class OutgoingItem(
    val id: Long,
    val channel: String,
    val text: String,
    val state: SendState,
    val reason: String,
    override val time: Long,
    val to: String = "",
) : FeedItem {
    val conversation: String
        get() = ChatChannel.conversation(channel, to)
}

enum class FriendStatus(val key: String, val label: String) {
    Online("online", "Online"),
    Duty("duty", "In a duty"),
    Away("away", "Away"),
    Busy("busy", "Busy"),
    Offline("offline", "Offline");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Online
    }
}

data class Friend(val name: String, val world: String, val job: String, val role: Int, val status: FriendStatus) {
    val key: String
        get() = "$name@$world"

    val online: Boolean
        get() = status != FriendStatus.Offline
}

data class Friends(val loaded: Boolean = false, val list: List<Friend> = emptyList())

data class Slot(val job: String, val role: Int) {
    val filled: Boolean
        get() = job.isNotEmpty()
}

data class Job(val name: String, val role: Int)

data class Listing(
    val id: String,
    val duty: String,
    val code: String,
    val category: Int,
    val tier: String,
    val description: String,
    val leader: String,
    val world: String,
    val seconds: Int,
    val ilvl: Int,
    val slots: List<Slot>,
    val jobs: List<String>,
    val fits: Boolean,
    val own: Boolean,
    val locked: Boolean,
    val practice: Boolean,
    val loot: Boolean,
    val completion: Boolean,
    val cleared: Boolean,
    val beginners: Boolean,
    val blocked: Boolean,
) {
    val title: String
        get() = duty.ifEmpty { FinderCategory.label(category) }

    val peer: String
        get() = "$leader@$world"

    fun secondsLeft(time: Long, now: Long): Int = (seconds - ((now - time) / 1000).toInt()).coerceAtLeast(0)
}

enum class QueueState(val key: String, val label: String) {
    Waiting("waiting", "Waiting"),
    Forming("forming", "Forming party"),
    Reserving("reserving", "Reserving server"),
    Ready("ready", "Commence in the game"),
    Accepted("accepted", "Waiting for others");

    val popped: Boolean
        get() = this == Ready || this == Accepted

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Waiting
    }
}

enum class ReadyState(val key: String, val label: String) {
    Asking("asking", "Are you ready?"),
    Ready("ready", "You're ready"),
    NotReady("notready", "You're not ready"),
    Waiting("waiting", "Waiting for the party"),
    Done("done", "Finished");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Waiting
    }
}

data class ReadyCheckStatus(val state: ReadyState, val expires: Long, val actions: Boolean, val count: Int, val names: List<String>)

data class QueueCount(val role: String, val found: Int, val needed: Int)

data class QueueStatus(
    val state: QueueState,
    val job: String,
    val duties: List<String>,
    val entered: Long,
    val ready: Long,
    val expires: Long,
    val position: Int,
    val wait: Int,
    val counts: List<QueueCount>,
    val actions: Boolean,
)

data class ItemStat(val name: String, val value: String)

data class ItemBonus(val name: String, val value: Int)

data class GearPiece(
    val slot: Int,
    val name: String,
    val level: Int,
    val condition: Int,
    val spiritbond: Int,
    val icon: Long,
    val category: String,
    val stats: List<ItemStat>,
    val bonuses: List<ItemBonus>,
)

data class Currency(val id: Long, val name: String, val count: Long)

val Profile.key: String
    get() = "$name@$world"

data class Profile(
    val name: String,
    val world: String,
    val dataCenter: String,
    val job: String,
    val jobName: String,
    val role: Int,
    val level: Int,
    val max: Boolean,
    val exp: Long,
    val expNeeded: Long,
    val itemLevel: Int,
    val zone: String,
    val area: String,
    val instance: Int,
    val gear: List<GearPiece>,
    val currencies: List<Currency>,
)

object DutyAction {
    const val COMMENCE = "commence"
    const val WITHDRAW = "withdraw"
    const val LEAVE = "leave"
}

// The High-end tab mixes raids and trials of different tiers.
enum class Tier(val key: String, val label: String) {
    Savage("savage", "Savage"),
    Extreme("extreme", "Extreme"),
    Ultimate("ultimate", "Ultimate");

    companion object {
        val DEFAULT = setOf(Savage.key, Extreme.key)
    }
}

data class Listings(val category: Int = 0, val time: Long = 0L, val list: List<Listing> = emptyList())

object FinderCategory {
    const val DEFAULT = 2
    const val HIGH_END = 6

    // Most used first.
    val all = listOf(
        HIGH_END to "High-end",
        4 to "Trials",
        5 to "Raids",
        14 to "Field operations",
        10 to "Treasure hunts",
        13 to "Deep dungeons",
        2 to "Dungeons",
        15 to "V&C dungeons",
        11 to "The Hunt",
        1 to "Roulette",
        7 to "PvP",
        9 to "FATEs",
        12 to "Gathering forays",
        8 to "Gold Saucer",
        16 to "Other",
        3 to "Guildhests",
    )

    fun label(category: Int) = all.firstOrNull { it.first == category }?.second.orEmpty()
}
