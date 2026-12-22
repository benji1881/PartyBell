package com.benji.partybell.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benji.partybell.AppSettings
import com.benji.partybell.ChatChannel
import com.benji.partybell.ChatItem
import com.benji.partybell.FeedItem
import com.benji.partybell.Link
import com.benji.partybell.Notifier
import com.benji.partybell.PartyEventItem
import com.benji.partybell.PartyService
import com.benji.partybell.PartyState
import com.benji.partybell.Status

@Composable
fun App(settings: AppSettings, request: String?, onRequestHandled: () -> Unit) {
    var showSettings by rememberSaveable { mutableStateOf(!settings.isPaired) }
    var tab by rememberSaveable { mutableStateOf(Tab.Finder) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val wide = isWide()
    val tabletop = rememberTabletop().takeIf { wide }
    val screens = rememberSaveableStateHolder()
    val pairings by AppSettings.pairings.collectAsStateWithLifecycle()
    var seenPairings by rememberSaveable { mutableIntStateOf(pairings) }

    LaunchedEffect(pairings) {
        if (pairings > seenPairings) showSettings = false
        seenPairings = pairings
    }

    LaunchedEffect(request) {
        val conversation = request ?: return@LaunchedEffect
        showSettings = conversation == Notifier.OPEN_SETTINGS
        if (showSettings) {
            open = null
        } else {
            tab = Tab.Chats
            open = conversation
        }
        onRequestHandled()
    }
    LaunchedEffect(Unit) {
        PartyState.notices.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    Surface(color = AppColors.background, modifier = Modifier.fillMaxSize()) {
        when {
            showSettings -> {
                BackHandler { showSettings = false }
                SettingsScreen(settings, onBack = { showSettings = false }, modifier = Modifier.safeDrawingPadding())
            }
            else -> Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                val onSettings = { showSettings = true }
                val current = open
                val close = { open = null }
                val onOpen = { conversation: String -> open = conversation }
                val onTell = { name: String -> open = ChatChannel.tell(name) }
                val chats = current != null || tab == Tab.Chats
                val list = chats && (wide || current == null)
                val detail = wide || !list
                if (current != null) BackHandler(onBack = close) else if (tab != Tab.Finder) BackHandler { tab = Tab.Finder }
                if (wide) {
                    NavRail(if (current != null) Tab.Chats else tab, onSelect = {
                        if (it != Tab.Chats) open = null
                        tab = it
                    })
                }
                Column(Modifier.weight(1f)) {
                    QueueBar(Modifier.padding(horizontal = 14.dp))
                    ReadyBar(Modifier.padding(horizontal = 14.dp))
                    LinkBanner(Modifier.padding(horizontal = 14.dp))
                    Row(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        if (list) {
                            Box(Modifier.weight(LIST_PANE)) {
                                screens.SaveableStateProvider(Tab.Chats.name) { ChatsScreen(onSettings, onOpen, selected = current, onDelete = { screens.removeState(chatKey(it)) }) }
                            }
                        }
                        if (list && detail) VerticalDivider(Modifier.padding(horizontal = 14.dp), color = AppColors.line)
                        if (detail) {
                            Box(Modifier.weight(1f - LIST_PANE)) {
                                when {
                                    current != null -> screens.SaveableStateProvider(chatKey(current)) { Conversation(current, onOpen, close, onTell) }
                                    chats -> Empty("Pick a chat", Modifier.fillMaxSize())
                                    else -> screens.SaveableStateProvider(tab.name) {
                                        when (tab) {
                                            Tab.Finder -> FinderScreen(settings, onSettings, onTell, wide)
                                            Tab.Friends -> FriendsScreen(onSettings, onMessage = { open = ChatChannel.tell(it.key) })
                                            else -> CharacterScreen(settings, onSettings, wide, tabletop)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (current == null && !wide) BottomNav(tab, onSelect = { tab = it })
                }
            }
        }
    }
}

private const val LIST_PANE = 0.42f

private fun chatKey(conversation: String) = "chat:" + if (ChatChannel.isParty(conversation)) ChatChannel.PARTY else conversation

@Composable
private fun Conversation(conversation: String, onOpen: (String) -> Unit, onBack: () -> Unit, onTell: (String) -> Unit) {
    if (ChatChannel.isParty(conversation)) {
        PartyScreen(conversation, onOpen, onBack, onTell)
    } else {
        key(conversation) { ConversationScreen(conversation, onBack) }
    }
}

@Composable
private fun LinkBanner(modifier: Modifier = Modifier) {
    val link by PartyState.link.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (link == Link.Ok) return
    val failed = link == Link.Failed
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(if (failed) AppColors.card else AppColors.yellow.copy(alpha = 0.2f))
            .border(1.dp, if (failed) AppColors.line else Color.Transparent, shape)
            .padding(horizontal = 12.dp, vertical = if (failed) 0.dp else 8.dp),
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = AppColors.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            if (failed) "Couldn't connect" else "Searching for your PC…",
            color = AppColors.text,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        if (failed) {
            Text(
                "Reconnect",
                color = AppColors.onAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(AppColors.accent)
                    .clickable(role = Role.Button) { PartyService.nudge(context) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun PartyScreen(conversation: String, onSelect: (String) -> Unit, onBack: () -> Unit, onTell: (String) -> Unit) {
    val party by PartyState.party.collectAsStateWithLifecycle()
    val feed by PartyState.feed.collectAsStateWithLifecycle()
    val outbox by PartyState.outbox.collectAsStateWithLifecycle()
    val status by PartyState.status.collectAsStateWithLifecycle()
    val viewed by PartyState.viewed.collectAsStateWithLifecycle()
    val profile by PartyState.character.collectAsStateWithLifecycle()
    val starts by PartyState.readyStarts.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val leads = starts && status == Status.Connected && party.members.any { it.leader && it.name == profile?.name }
    val hasAlliance = party.isAlliance || feed.any { it is ChatItem && it.channel == ChatChannel.ALLIANCE }
    val channel = if (hasAlliance) conversation else ChatChannel.PARTY
    val items = remember(feed, outbox, channel) { feed.filter { shows(it, channel) } + outbox.filter { it.channel == channel } }

    val opened = rememberReturns()
    val newAfter = remember(channel, opened) {
        val seen = PartyState.viewedUpTo(channel)
        if (items.any { incoming(it, seen) }) seen else Long.MAX_VALUE
    }
    val latest = items.lastOrNull { it is ChatItem }?.time ?: 0L
    LaunchedEffect(channel, latest) { PartyState.markViewed(channel, latest) }
    LaunchedEffect(channel, items.lastOrNull(), opened) { Notifier(context, AppSettings(context)).opened(channel) }

    Column(Modifier.fillMaxSize()) {
        TitleBar("Party", onBack) {
            Dot(statusColor(status))
            Spacer(Modifier.width(6.dp))
            Text(status.label, color = AppColors.muted, fontSize = 13.sp)
        }
        PartyStrip(party) {
            if (leads) ReadyCheckButton(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp))
        }
        if (hasAlliance) {
            Spacer(Modifier.height(10.dp))
            Tabs(channel, onSelect) { other ->
                if (other == channel) 0 else feed.count { it is ChatItem && it.channel == other && incoming(it, viewed[other] ?: 0L) }
            }
        }
        if (items.isEmpty()) {
            Empty("Party chat and changes show up here", Modifier.weight(1f))
        } else {
            ChatFeed(items, newAfter, onRetry = PartyState::retry, modifier = Modifier.weight(1f), onTell = onTell)
        }
        Composer(
            if (channel == ChatChannel.ALLIANCE) "Message alliance" else "Message party",
            channel,
            enabled = status == Status.Connected,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
    }
}

private fun shows(item: FeedItem, channel: String) = when (item) {
    is ChatItem -> item.channel == channel
    else -> item is PartyEventItem
}

fun incoming(item: FeedItem, after: Long) = item is ChatItem && !item.self && item.time > after

@Composable
private fun Tabs(selected: String, onSelect: (String) -> Unit, unread: (String) -> Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.card, RoundedCornerShape(50))
            .border(1.dp, AppColors.line, RoundedCornerShape(50))
            .padding(4.dp)
            .selectableGroup(),
    ) {
        listOf(ChatChannel.PARTY to "Party", ChatChannel.ALLIANCE to "Alliance").forEach { (channel, label) ->
            val active = channel == selected
            val count = unread(channel)
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) AppColors.accent else Color.Transparent)
                    .selectable(selected = active, role = Role.Tab) { onSelect(channel) }
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    label,
                    color = if (active) AppColors.onAccent else AppColors.muted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                if (count > 0) {
                    Spacer(Modifier.width(6.dp))
                    Badge(count)
                }
            }
        }
    }
}
