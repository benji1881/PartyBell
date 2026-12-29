package com.benji.partybell

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

object PartyState {
    private const val FEED_SIZE = 200
    private const val CONVERSATION_SIZE = 1000
    private const val MAX_BYTES = 500
    private const val FRIENDS_FRESH_MS = 60_000L
    private val whitespace = Regex("\\s+")

    private val partyFlow = MutableStateFlow(Party())
    private val feedFlow = MutableStateFlow<List<FeedItem>>(emptyList())
    private val messagesFlow = MutableStateFlow<List<ChatItem>>(emptyList())
    private val friendsFlow = MutableStateFlow(Friends())
    private val companyFlow = MutableStateFlow(false)
    private val outboxFlow = MutableStateFlow<List<OutgoingItem>>(emptyList())
    private val statusFlow = MutableStateFlow(Status.Off)
    private val viewedFlow = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val listingsFlow = MutableStateFlow(emptyMap<Int, Listings>())
    private val findingFlow = MutableStateFlow(false)
    private val refreshingFriendsFlow = MutableStateFlow(false)
    private val linkFlow = MutableStateFlow(Link.Ok)
    private val queueFlow = MutableStateFlow<QueueStatus?>(null)
    private val readyCheckFlow = MutableStateFlow<ReadyCheckStatus?>(null)
    private val readyStartsFlow = MutableStateFlow(false)
    private val readyRefusalsFlow = MutableStateFlow(0)
    private val characterFlow = MutableStateFlow<Profile?>(null)
    private val bisFlow = MutableStateFlow(Bis())
    private val bisChoicesFlow = MutableStateFlow<List<BisChoice>>(emptyList())
    private val recruitFlow = MutableStateFlow(RecruitState())
    private val postingFlow = MutableStateFlow(false)
    private val postedFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val noticesFlow = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private val materiaBusyFlow = MutableStateFlow(false)
    private val meldingFlow = MutableStateFlow<Int?>(null)
    private val meldRunningFlow = MutableStateFlow(false)
    private val meldersFlow = MutableStateFlow<List<MelderTown>>(emptyList())
    private val travellingFlow = MutableStateFlow(false)
    private val invites = mutableMapOf<Long, Friend>()
    private val unanswered = AtomicInteger()
    private var blocking = ""
    private var nextId = 1L
    private var friendsAskedAt = 0L
    private var quietRefresh = false

    val party: StateFlow<Party> = partyFlow.asStateFlow()
    val feed: StateFlow<List<FeedItem>> = feedFlow.asStateFlow()
    val messages: StateFlow<List<ChatItem>> = messagesFlow.asStateFlow()
    val friends: StateFlow<Friends> = friendsFlow.asStateFlow()
    val company: StateFlow<Boolean> = companyFlow.asStateFlow()
    val outbox: StateFlow<List<OutgoingItem>> = outboxFlow.asStateFlow()
    val status: StateFlow<Status> = statusFlow.asStateFlow()
    val viewed: StateFlow<Map<String, Long>> = viewedFlow.asStateFlow()
    val listings: StateFlow<Map<Int, Listings>> = listingsFlow.asStateFlow()
    val finding: StateFlow<Boolean> = findingFlow.asStateFlow()
    val refreshingFriends: StateFlow<Boolean> = refreshingFriendsFlow.asStateFlow()
    val link: StateFlow<Link> = linkFlow.asStateFlow()
    val queue: StateFlow<QueueStatus?> = queueFlow.asStateFlow()
    val readyCheck: StateFlow<ReadyCheckStatus?> = readyCheckFlow.asStateFlow()
    val readyStarts: StateFlow<Boolean> = readyStartsFlow.asStateFlow()
    val readyRefusals: StateFlow<Int> = readyRefusalsFlow.asStateFlow()
    val character: StateFlow<Profile?> = characterFlow.asStateFlow()
    val bis: StateFlow<Bis> = bisFlow.asStateFlow()
    val bisChoices: StateFlow<List<BisChoice>> = bisChoicesFlow.asStateFlow()
    val recruit: StateFlow<RecruitState> = recruitFlow.asStateFlow()
    val posting: StateFlow<Boolean> = postingFlow.asStateFlow()
    val posted: SharedFlow<Unit> = postedFlow.asSharedFlow()
    val notices: SharedFlow<String> = noticesFlow.asSharedFlow()
    val materiaBusy: StateFlow<Boolean> = materiaBusyFlow.asStateFlow()
    val melding: StateFlow<Int?> = meldingFlow.asStateFlow()
    val meldRunning: StateFlow<Boolean> = meldRunningFlow.asStateFlow()
    val melders: StateFlow<List<MelderTown>> = meldersFlow.asStateFlow()
    val travelling: StateFlow<Boolean> = travellingFlow.asStateFlow()

    var sender: ((json: String) -> Boolean)? = null

    fun clean(text: String): String = GameText.fromEmoji(text).replace(whitespace, " ").trim()

    fun problem(text: String, channel: String, to: String = ""): String? = when {
        text.startsWith("/") -> Reasons.COMMAND
        GameText.hasEmoji(text) -> "Emoji can't be sent to the game chat"
        text.encodeToByteArray().size > MAX_BYTES - prefixBytes(channel, to) -> Reasons.TOO_LONG
        else -> null
    }

    fun apply(incoming: Incoming) {
        if (incoming is Reply && incoming !is Said && incoming !is Answered && incoming !is Refreshing) unanswered.decrementAndGet()
        when (incoming) {
            is PartyUpdate -> partyFlow.value = incoming.party
            is History -> {
                val (kept, party) = incoming.items.partition { it is ChatItem && it.kept }
                feedFlow.value = party.takeLast(FEED_SIZE)
                messagesFlow.value = merge(if (incoming.all) messagesFlow.value.filter { ChatChannel.isTell(it.conversation) } else messagesFlow.value, kept.filterIsInstance<ChatItem>())
                if (incoming.all) {
                    outboxFlow.value = emptyList()
                    viewedFlow.value = viewedFlow.value.filterKeys(ChatChannel::isTell)
                } else if (incoming.reset) {
                    outboxFlow.value = outboxFlow.value.filter { !ChatChannel.isParty(it.channel) }
                    viewedFlow.value = viewedFlow.value.filterKeys { !ChatChannel.isParty(it) }
                }
            }
            is Live -> {
                val item = incoming.item
                if (item is ChatItem && item.kept) {
                    messagesFlow.value = merge(messagesFlow.value, listOf(item))
                } else {
                    feedFlow.value = (feedFlow.value + item).takeLast(FEED_SIZE)
                }
                (item as? ChatItem)?.takeIf { it.self }?.let(::echoed)
            }
            is Said -> update(incoming.id) {
                if (incoming.ok) it.copy(state = SendState.Sent) else it.copy(state = SendState.Failed, reason = incoming.problem(Reasons::chat))
            }
            is FriendsUpdate -> {
                friendsFlow.value = incoming.friends
                if (incoming.friends.loaded) refreshingFriendsFlow.value = false
            }
            is CompanyUpdate -> companyFlow.value = incoming.member
            is Invited -> invites.remove(incoming.id)?.let { friend ->
                noticesFlow.tryEmit(if (incoming.ok) "Invited ${friend.name}" else incoming.problem(Reasons::invite))
            }
            is ListingsUpdate -> {
                val update = incoming.listings
                listingsFlow.value = if (update.category == 0) emptyMap() else listingsFlow.value + (update.category to update)
                findingFlow.value = false
            }
            is Finding -> if (!incoming.ok) {
                findingFlow.value = false
                noticesFlow.tryEmit(incoming.problem(Reasons::find))
            }
            is Refreshing -> if (!incoming.ok) {
                refreshingFriendsFlow.value = false
                if (!quietRefresh) noticesFlow.tryEmit(incoming.problem(Reasons::friends))
            } else if (friendsFlow.value.loaded) {
                refreshingFriendsFlow.value = false
            }
            is Opened -> noticesFlow.tryEmit(if (incoming.ok) "Opened in the game" else incoming.problem(Reasons::open))
            is Joining -> noticesFlow.tryEmit(if (incoming.ok) "Join request sent" else incoming.problem(Reasons::join))
            is Blocking -> noticesFlow.tryEmit(if (incoming.ok) "$blocking is on your blacklist" else incoming.problem(Reasons::block))
            is QueueUpdate -> queueFlow.value = incoming.status
            is ReadyUpdate -> {
                readyCheckFlow.value = incoming.check
                readyStartsFlow.value = true
            }
            is ReadyStarted -> if (!incoming.ok) readyRefused(incoming.problem(Reasons::startReadyCheck))
            is Answered -> if (!incoming.ok) readyRefused(incoming.problem(Reasons::readyCheck))
            is CharacterUpdate -> characterFlow.value = incoming.profile
            // A closed recruitment window sends no duties; keep the last list so a picked duty still shows its name.
            is RecruitUpdate -> recruitFlow.value = incoming.state.let { if (!it.open && it.duties.isEmpty()) it.copy(duties = recruitFlow.value.duties) else it }
            is BisUpdate -> bisFlow.value = incoming.bis
            is Extracted -> {
                materiaBusyFlow.value = false
                noticesFlow.tryEmit(incoming.text)
            }
            is Melding -> meldingFlow.value = incoming.slot
            is Melders -> meldersFlow.value = incoming.towns
            is MeldRun -> if (incoming.on) {
                materiaBusyFlow.value = true
                meldRunningFlow.value = true
                travellingFlow.value = incoming.travelling
            } else {
                meldEnded()
            }
            is Melded -> {
                if (incoming.reason == Reasons.BUSY) materiaBusyFlow.value = meldRunningFlow.value else meldEnded()
                noticesFlow.tryEmit(incoming.text)
            }
            is BisLinked -> if (incoming.choices.isNotEmpty()) bisChoicesFlow.value = incoming.choices else noticesFlow.tryEmit(if (incoming.ok) "BiS saved" else incoming.problem(Reasons::bis))
            is Recruiting -> {
                postingFlow.value = false
                noticesFlow.tryEmit(if (incoming.ok) "Listing posted" else incoming.problem(Reasons::recruit))
                if (incoming.ok) postedFlow.tryEmit(Unit)
            }
            is DutyReply -> when {
                !incoming.ok -> noticesFlow.tryEmit(incoming.problem(Reasons::duty))
                incoming.action == DutyAction.LEAVE -> noticesFlow.tryEmit("Left the queue")
            }
            Bye -> {
                listingsFlow.value = emptyMap()
                queueFlow.value = null
                readyCheckFlow.value = null
                readyStartsFlow.value = false
                characterFlow.value = null
                bisFlow.value = Bis()
                recruitFlow.value = RecruitState()
                postingFlow.value = false
            }
            is IconsUpdate, is ItemIconsUpdate, is Dismiss, is PluginVersion -> Unit
        }
    }

    fun send(channel: String, text: String, to: String = "") {
        val message = clean(text)
        if (message.isEmpty()) return
        val id = nextId++
        val problem = problem(message, channel, to)
        val sent = problem == null && sender?.invoke(Protocol.say(id, channel, message, to)) == true
        val item = OutgoingItem(
            id = id,
            channel = channel,
            text = message,
            state = if (sent) SendState.Sending else SendState.Failed,
            reason = problem ?: if (sent) "" else Reasons.NOT_CONNECTED,
            time = System.currentTimeMillis(),
            to = to,
        )
        outboxFlow.value += item
    }

    fun invite(friend: Friend) {
        val id = nextId++
        if (request(Protocol.invite(id, friend))) invites[id] = friend
    }

    fun find(category: Int) {
        if (request(Protocol.finder(category))) findingFlow.value = true
    }

    fun refreshFriends(quiet: Boolean = false) {
        if (sender?.invoke(Protocol.refreshFriends()) == true) {
            friendsAskedAt = System.currentTimeMillis()
            quietRefresh = quiet
            refreshingFriendsFlow.value = true
        } else if (!quiet) {
            noticesFlow.tryEmit(Reasons.NOT_CONNECTED)
        }
    }

    fun friendsStale(): Boolean = System.currentTimeMillis() - friendsAskedAt > FRIENDS_FRESH_MS

    fun friendsTimedOut() {
        refreshingFriendsFlow.value = false
    }

    fun open(id: String) {
        request(Protocol.open(id))
    }

    fun join(listing: Listing) {
        request(Protocol.join(listing.id))
    }

    fun block(listing: Listing) {
        if (request(Protocol.block(listing.id))) blocking = listing.leader
    }

    fun answer(ready: Boolean): Boolean = sender?.invoke(Protocol.answer(ready)) == true

    fun startReadyCheck(): Boolean = request(Protocol.startReadyCheck())

    fun extractMateria() {
        if (request(Protocol.extract())) materiaBusyFlow.value = true
    }

    fun meldMateria(town: Int, travel: Boolean, fix: Int, crafters: Boolean) {
        if (request(Protocol.meld(town, travel, fix, crafters))) materiaBusyFlow.value = true
    }

    fun askMelders() {
        meldersFlow.value = emptyList()
        sender?.invoke(Protocol.melders())
    }

    fun stopMeld() {
        sender?.invoke(Protocol.stopMeld())
    }

    private fun meldEnded() {
        materiaBusyFlow.value = false
        meldingFlow.value = null
        meldRunningFlow.value = false
        travellingFlow.value = false
    }

    private fun readyRefused(problem: String) {
        readyRefusalsFlow.value++
        noticesFlow.tryEmit(problem)
    }

    fun duty(action: String): Boolean = request(Protocol.duty(action))

    fun recruit(form: RecruitForm) {
        if (request(Protocol.recruit(form))) postingFlow.value = true
    }

    fun bisLink(link: String): Boolean = request(Protocol.bisLink(link))

    fun clearBisChoices() {
        bisChoicesFlow.value = emptyList()
    }

    fun retry(item: OutgoingItem) {
        outboxFlow.value = outboxFlow.value.filter { it.id != item.id }
        send(item.channel, item.text, item.to)
    }

    fun forget(conversation: String) {
        outboxFlow.value = outboxFlow.value.filter { it.conversation != conversation }
        messagesFlow.value = messagesFlow.value.filter { it.conversation != conversation }
    }

    fun restore(saved: SavedTells) {
        messagesFlow.value = merge(messagesFlow.value, saved.tells)
        viewedFlow.value = saved.viewed + viewedFlow.value
    }

    fun disconnected() {
        sender = null
        if (unanswered.getAndSet(0) > 0) noticesFlow.tryEmit(Reasons.NO_ANSWER)
        ItemIcons.forget()
        invites.clear()
        findingFlow.value = false
        refreshingFriendsFlow.value = false
        queueFlow.value = null
        readyCheckFlow.value = null
        readyStartsFlow.value = false
        characterFlow.value = null
        bisFlow.value = Bis()
        recruitFlow.value = RecruitState()
        postingFlow.value = false
        meldEnded()
        meldersFlow.value = emptyList()
        friendsAskedAt = 0L
        friendsFlow.value = Friends()
        outboxFlow.value = outboxFlow.value.map {
            if (it.state == SendState.Sending) it.copy(state = SendState.Failed, reason = Reasons.NOT_CONNECTED) else it
        }
    }

    fun forgetRequests() = unanswered.set(0)

    fun notice(text: String) {
        noticesFlow.tryEmit(text)
    }

    fun setStatus(status: Status) {
        statusFlow.value = status
    }

    fun setLink(link: Link) {
        linkFlow.value = link
    }

    fun viewedUpTo(conversation: String): Long = viewedFlow.value[conversation] ?: 0L

    fun markViewed(conversation: String, time: Long) {
        if (time > viewedUpTo(conversation)) viewedFlow.value += conversation to time
    }

    private fun merge(current: List<ChatItem>, added: List<ChatItem>) =
        (current + added).distinct().groupBy { it.conversation }.values.flatMap { chat -> chat.sortedBy { it.time }.takeLast(CONVERSATION_SIZE) }.sortedBy { it.time }

    private fun prefixBytes(channel: String, to: String) = when (channel) {
        ChatChannel.TELL -> "/tell  ".length + to.encodeToByteArray().size
        ChatChannel.FC -> "/fc ".length
        else -> "/p ".length
    }

    private fun echoed(chat: ChatItem) {
        val match = outboxFlow.value.firstOrNull {
            it.conversation.equals(chat.conversation, ignoreCase = true) && it.text == chat.text && it.state != SendState.Failed
        } ?: return
        outboxFlow.value = outboxFlow.value.filter { it.id != match.id }
    }

    // Sends a request to the plugin, or tells the user the phone isn't connected.
    private fun request(json: String): Boolean {
        val sent = sender?.invoke(json) == true
        if (sent) unanswered.incrementAndGet() else noticesFlow.tryEmit(Reasons.NOT_CONNECTED)
        return sent
    }

    private fun update(id: Long, change: (OutgoingItem) -> OutgoingItem) {
        outboxFlow.value = outboxFlow.value.map { if (it.id == id) change(it) else it }
    }
}
