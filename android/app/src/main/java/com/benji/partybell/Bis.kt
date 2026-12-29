package com.benji.partybell

// The linked best in slot set for the current job, compared with what is equipped.
// A relic has no materia, so its picked substats come in relic instead of melds.
// A piece that is not worn can lie in the armoury chest, the inventory, the saddlebag or with a retainer, or a coffer in the inventory can give it.
data class BisSlot(val slot: Int, val name: String, val level: Int, val icon: Long, val done: Boolean, val now: List<BisMeld>, val bis: List<BisMeld>, val relic: List<BisStat> = emptyList(), val gain: Double = 0.0, val held: String = "", val cost: List<BisCost> = emptyList())

data class BisCost(val name: String, val icon: Long, val count: Int)

// What the pieces still to get cost in one currency: cap and left are set for a currency with a weekly limit.
data class BisNeed(val name: String, val icon: Long, val need: Int, val have: Int, val weeks: Int, val cap: Int = 0, val left: Int = 0) {
    val ready: Boolean
        get() = have >= need
}

data class BisItem(val name: String, val icon: Long)

data class BisStat(val name: String, val value: Int)

data class BisChoice(val name: String, val link: String, val gcd: Double, val stats: List<BisStat>)

data class BisSet(
    val name: String,
    val slots: List<BisSlot>,
    val food: BisItem?,
    val gcd: Double,
    val stats: List<BisStat>,
    val gain: Double = 0.0,
    val needs: List<BisNeed> = emptyList(),
) {
    val done: Int
        get() = slots.count { it.done }

    val icons: Set<Long>
        get() = slots.map { it.icon }.toSet() + slots.flatMap { it.now + it.bis }.map { it.icon } + listOfNotNull(food?.icon) + slots.flatMap { it.cost }.map { it.icon } + needs.map { it.icon }

    fun slot(slot: Int) = slots.firstOrNull { it.slot == slot }
}

// plan holds the worn pieces the set does not cover that have materia to meld by priority.
data class Bis(val link: String? = null, val set: BisSet? = null, val failed: Boolean = false, val plan: List<BisSlot> = emptyList()) {
    val site: String
        get() = if (link?.contains(XIVGEAR) == true) XIVGEAR else ETRO

    val shown: BisSet?
        get() = set ?: plan.takeIf { it.isNotEmpty() }?.let { BisSet("", it, null, 0.0, emptyList()) }
}

const val HELD_ARMORY = "armory"
const val HELD_INVENTORY = "inventory"
const val HELD_SADDLEBAG = "saddlebag"
const val HELD_RETAINER = "retainer"
const val HELD_COFFER = "coffer"
private const val XIVGEAR = "xivgear.app"
private const val ETRO = "etro.gg"
