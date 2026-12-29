package com.benji.partybell

// The made-up characters, gear, party and chat that demo mode shows. Nothing in here comes from the game.
object DemoData {
    private const val WORLD = "Demo"
    private const val TANK = 1
    private const val RANGED = 3
    private const val HEALER = 4
    private const val LEVEL = 320
    private const val OLD_LEVEL = 300
    private const val LEGS = 6
    private const val NECK = 9
    private const val MINUTE_MS = 60_000L

    private val crit = BisMeld("Crit materia", 0, "Critical Hit", 54)
    private val det = BisMeld("Det materia", 0, "Determination", 54)
    private val full = listOf(crit, det)
    private val pieces = listOf(
        0 to "Weapon", 2 to "Head piece", 3 to "Body piece", 4 to "Hand piece", LEGS to "Leg piece", 7 to "Foot piece",
        8 to "Ear piece", NECK to "Neck piece", 10 to "Wrist piece", 11 to "Ring piece", 12 to "Ring piece",
    )
    private val melds = mapOf(
        2 to (emptyList<BisMeld>() to full),
        3 to (listOf(crit) to full),
        4 to (emptyList<BisMeld>() to listOf(det)),
        7 to (listOf(det, det) to full),
        8 to (emptyList<BisMeld>() to listOf(crit, crit)),
    )
    private val others = listOf(Member("Cole Finch", WORLD, "TNK", TANK, 57, false, 0), Member("Dara Moss", WORLD, "HLR", HEALER, 57, false, 0), Member("Eli Stone", WORLD, "BOW", RANGED, 56, false, 0))

    val clients = listOf(GameClient("", 1, "Aria Vale@$WORLD"), GameClient("", 2, "Bram Holt@$WORLD"), GameClient("", 3, ""))

    val melders = listOf(MelderTown(1, "Harbor Town"), MelderTown(2, "Forest Town"), MelderTown(3, "Desert Town"))

    val friends = Friends(
        loaded = true,
        list = listOf(
            Friend("Cole Finch", WORLD, "TNK", TANK, FriendStatus.Online),
            Friend("Dara Moss", WORLD, "HLR", HEALER, FriendStatus.Duty),
            Friend("Fern Lake", WORLD, "MAG", RANGED, FriendStatus.Away),
            Friend("Gus Reed", WORLD, "", 0, FriendStatus.Offline),
        ),
    )

    val bis = Bis(
        link = "demo",
        set = BisSet(
            name = "Demo set",
            slots = pieces.map { (slot, name) ->
                val (now, best) = melds[slot] ?: (full to full)
                if (slot == LEGS) BisSlot(slot, "New leg piece", LEVEL, 0, false, emptyList(), full, gain = 0.6, held = HELD_ARMORY) else if (slot == NECK) BisSlot(slot, "New neck piece", LEVEL, 0, false, emptyList(), full, gain = 0.4, cost = listOf(BisCost("Stones", 0, 495), BisCost("Tokens", 0, 4))) else BisSlot(slot, name, LEVEL, 0, true, now, best)
            },
            food = BisItem("Demo meal", 0),
            gcd = 2.5,
            stats = listOf(BisStat("Critical Hit", 2400), BisStat("Determination", 1800)),
            gain = 2.4,
            needs = listOf(BisNeed("Stones", 0, 495, 140, 1, 450, 360), BisNeed("Tokens", 0, 4, 1, 3)),
        ),
    )

    fun start(character: String, now: Long): List<Incoming> {
        val name = ChatChannel.nameOf(character)
        if (name.isEmpty()) return listOf(PartyUpdate(Party()), History(emptyList(), reset = true, all = true), CompanyUpdate(false))
        return listOf(
            CharacterUpdate(profile(name)),
            BisUpdate(bis),
            PartyUpdate(Party(listOf(Member(name, WORLD, "MAG", RANGED, 57, true, 0)) + others)),
            History(chat(now), reset = true, all = true),
            CompanyUpdate(true),
            FriendsUpdate(friends),
        )
    }

    fun listings(category: Int, now: Long) = Listings(
        category,
        now,
        listOf(
            listing("demo1", category, "Practice run", "Learning party, everyone is welcome", others[0], practice = true),
            listing("demo2", category, "Weekly clear", "One quick run for loot", others[1], practice = false),
        ),
    )

    private fun profile(name: String) = Profile(
        name = name,
        world = WORLD,
        dataCenter = "",
        job = "MAG",
        jobName = "Mage",
        role = RANGED,
        level = 57,
        max = false,
        exp = 1_240_000,
        expNeeded = 3_100_000,
        itemLevel = LEVEL - 2,
        zone = "Demo Town",
        area = "Market Square",
        instance = 0,
        gear = pieces.mapIndexed { index, (slot, name) ->
            GearPiece(
                slot = slot,
                name = name,
                level = if (slot == LEGS) OLD_LEVEL else LEVEL,
                condition = if (slot == LEGS) 6 else 100 - index * 7,
                spiritbond = if (index % 4 == 1) 100 else index * 8,
                icon = 0,
                category = "",
                stats = emptyList(),
                bonuses = listOf(ItemBonus("Critical Hit", 90), ItemBonus("Determination", 63)),
            )
        },
        currencies = listOf(Currency(1, "Coins", 1_250_000), Currency(2, "Tokens", 840), Currency(3, "Seals", 12_400)),
    )

    private fun chat(now: Long): List<FeedItem> = listOf(
        PartyEventItem(EventKind.Joined, others[2].name, others[2].job, others[2].role, now - 6 * MINUTE_MS),
        line(others[0], "Hello everyone", ChatChannel.PARTY, now - 5 * MINUTE_MS),
        line(others[1], "Ready when you are", ChatChannel.PARTY, now - 4 * MINUTE_MS),
        line(others[2], "One minute, getting food", ChatChannel.PARTY, now - 3 * MINUTE_MS),
        line(others[1], "Anyone up for a run tonight?", ChatChannel.FC, now - 2 * MINUTE_MS),
    )

    private fun line(from: Member, text: String, channel: String, time: Long) = ChatItem(from.name, from.job, from.role, text, channel, false, time)

    private fun listing(id: String, category: Int, duty: String, description: String, leader: Member, practice: Boolean) = Listing(
        id = id,
        duty = duty,
        code = "",
        category = category,
        tier = "",
        description = description,
        leader = leader.name,
        world = leader.world,
        seconds = 3_000,
        ilvl = 0,
        slots = listOf(Slot(leader.job, leader.role), Slot("", TANK), Slot("", HEALER), Slot("", HEALER)) + List(4) { Slot("", RANGED) },
        jobs = emptyList(),
        fits = true,
        own = false,
        locked = false,
        practice = practice,
        loot = !practice,
        completion = false,
        cleared = false,
        beginners = practice,
        blocked = false,
    )
}
