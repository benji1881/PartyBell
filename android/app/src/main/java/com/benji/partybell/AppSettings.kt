package com.benji.partybell

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NotifyKind(val key: String, val label: String, val default: Boolean) {
    Full("notify_full", "Party full", true),
    Joined("notify_joined", "Someone joined", false),
    Left("notify_left", "Someone left", false),
    Disbanded("notify_disbanded", "Party disbanded", false),
    Chat("notify_chat", "Party chat", false),
    Tells("notify_tells", "Tells", true),
    FreeCompany("notify_fc", "Free Company chat", false),
    ReadyCheck("notify_readycheck", "Ready checks", true),
    Queue("notify_queue", "Duty pops", true),
    Disconnected("notify_disconnected", "Lost connection", true),
    Update("notify_update", "App updates", true),
}

class AppSettings(context: Context) {
    companion object {
        private const val GIL = "1"
        private const val MELD_TOWN = "meld_town_"
        private val pairingsFlow = MutableStateFlow(0)
        val pairings: StateFlow<Int> = pairingsFlow.asStateFlow()
    }

    private val prefs = context.getSharedPreferences("partybell", Context.MODE_PRIVATE)

    val hosts: List<String>
        get() = prefs.getString("hosts", "").orEmpty().split(',').filter(String::isNotEmpty)

    val port: Int
        get() = prefs.getInt("port", 4747)

    // The first of the ports the PC's game clients listen on, one each.
    val basePort: Int
        get() = prefs.getInt("base_port", port)

    val phoneId: String
        get() = prefs.getString("phone_id", "").orEmpty()

    val key: String
        get() {
            val stored = prefs.getString("key", "").orEmpty()
            if (!Pairing.isKey(stored)) return Vault.open(stored).orEmpty()
            prefs.edit { putString("key", Vault.seal(stored)) }
            return stored
        }

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) = prefs.edit { putBoolean("enabled", value) }

    var notifiedUpdate: String
        get() = prefs.getString("notified_update", "").orEmpty()
        set(value) = prefs.edit { putString("notified_update", value) }

    var finderCategory: Int
        get() = prefs.getInt("finder_category", FinderCategory.DEFAULT)
        set(value) = prefs.edit { putInt("finder_category", value) }

    var finderFits: Boolean
        get() = prefs.getBoolean("finder_fits", false)
        set(value) = prefs.edit { putBoolean("finder_fits", value) }

    var finderBeginners: Boolean
        get() = prefs.getBoolean("finder_beginners", false)
        set(value) = prefs.edit { putBoolean("finder_beginners", value) }

    var finderBlocked: Boolean
        get() = prefs.getBoolean("finder_blocked", false)
        set(value) = prefs.edit { putBoolean("finder_blocked", value) }

    var finderGoal: Int
        get() = prefs.getInt("finder_goal", 0)
        set(value) = prefs.edit { putInt("finder_goal", value) }

    var finderTiers: Set<String>
        get() = prefs.getStringSet("finder_tiers", Tier.DEFAULT).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("finder_tiers", value) }

    var finderJobs: Set<String>
        get() = prefs.getStringSet("finder_jobs", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("finder_jobs", value) }

    var finderWords: List<String>
        get() = prefs.getString("finder_words", "").orEmpty().split('\n').filter(String::isNotEmpty)
        set(value) = prefs.edit { putString("finder_words", value.joinToString("\n")) }

    var characterCurrencies: List<Long>
        get() = prefs.getString("character_currencies", GIL).orEmpty().split(',').mapNotNull(String::toLongOrNull)
        set(value) = prefs.edit { putString("character_currencies", value.joinToString(",")) }

    val isPaired: Boolean
        get() = hosts.isNotEmpty() && phoneId.isNotEmpty() && key.isNotEmpty()

    var character: String
        get() = prefs.getString("character", "").orEmpty()
        set(value) = prefs.edit { putString("character", value) }

    var meldTravel: Boolean
        get() = prefs.getBoolean("meld_travel", true)
        set(value) = prefs.edit { putBoolean("meld_travel", value) }

    var meldCrafters: Boolean
        get() = prefs.getBoolean("meld_crafters", false)
        set(value) = prefs.edit { putBoolean("meld_crafters", value) }

    fun meldTown(character: String): Int = prefs.getInt(MELD_TOWN + character, 0)

    fun setMeldTown(character: String, town: Int) = prefs.edit { putInt(MELD_TOWN + character, town) }

    var developer: Boolean
        get() = prefs.getBoolean("developer", false)
        set(value) = prefs.edit { putBoolean("developer", value) }

    var demo: Boolean
        get() = prefs.getBoolean("demo", false)
        set(value) = prefs.edit { putBoolean("demo", value) }

    val shouldConnect: Boolean
        get() = enabled && isPaired && !demo

    fun pair(pairing: Pairing) {
        prefs.edit {
            putString("hosts", pairing.hosts.joinToString(","))
            putInt("port", pairing.port)
            putInt("base_port", pairing.first)
            remove("character")
            putString("phone_id", pairing.id)
            putString("key", Vault.seal(pairing.key))
            putBoolean("enabled", true)
        }
        pairingsFlow.value++
    }

    // Discovery only finds home-network addresses, so the found one replaces the stale LAN ones and the tunnel address, which doesn't change, stays.
    fun remember(found: String, port: Int) {
        val known = hosts
        val first = basePort
        prefs.edit {
            if (found !in known) putString("hosts", (listOf(found) + known.filter(PcAddress::isTunnel)).joinToString(","))
            putInt("base_port", first)
            putInt("port", port)
        }
    }

    fun notifies(kind: NotifyKind) = prefs.getBoolean(kind.key, kind.default)

    fun setNotifies(kind: NotifyKind, on: Boolean) = prefs.edit { putBoolean(kind.key, on) }
}
