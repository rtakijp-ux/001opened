package com.okamejiiya.kotsukotsu.domain

import kotlin.random.Random

/**
 * Raising the cheer buddies. Reaching goals earns gifts; giving a gift grows the buddy's
 * "smarts" (知性) and "heart" (感情). Buddies thank you, sometimes give a keepsake back (album to complete),
 * and slowly lose growth when nothing is done on planned days (regression).
 * Everything is derived from the day records, so the same history always gives the same result.
 */
enum class GiftRarity(val weight: Int) { COMMON(60), UNCOMMON(28), RARE(10), LEGEND(2) }

enum class Gift(val emoji: String, val smart: Int, val heart: Int, val rarity: GiftRarity) {
    RICE_BALL("🍙", 0, 2, GiftRarity.COMMON),
    COOKIE("🍪", 1, 2, GiftRarity.COMMON),
    PICTURE_BOOK("📕", 3, 0, GiftRarity.COMMON),
    FLOWER("🌷", 0, 4, GiftRarity.UNCOMMON),
    PUZZLE("🧩", 4, 1, GiftRarity.UNCOMMON),
    MUSIC_BOX("🎵", 2, 3, GiftRarity.UNCOMMON),
    CAKE("🍰", 1, 6, GiftRarity.RARE),
    TELESCOPE("🔭", 6, 1, GiftRarity.RARE),
    STAR_JAR("🌟", 6, 6, GiftRarity.LEGEND),
}

/** Things the buddies give back. Collecting all of them completes the album. */
enum class Keepsake(val emoji: String) {
    CLOVER("🍀"), ACORN("🌰"), SHELL("🐚"), GEM("💎"), LETTER("💌"), DRAWING("🖼️"), FLOWER_CROWN("🌼"), BALLOON("🎈"),
    FEATHER("🪶"), MAPLE("🍁"), RIBBON("🎀"), BELL("🔔"), SNOWFLAKE("❄️"), RAINBOW("🌈"), MOON("🌙"), TREASURE_MAP("🗺️"),
}

/** Growth points of one buddy. */
data class Bond(val smart: Int = 0, val heart: Int = 0, val gifts: Int = 0)

data class Growth(
    val inventory: Map<Gift, Int> = emptyMap(),
    val bonds: Map<Avatar, Bond> = emptyMap(),
    /** Album: keepsake → the buddy who gave it first. */
    val keepsakes: Map<Keepsake, Avatar> = emptyMap(),
    /** Gift collection: every kind ever received. */
    val discovered: Set<Gift> = emptySet(),
    /** Last logical day whose rewards/regression were settled; -1 = growth not started yet. */
    val settledDay: Long = -1,
    /** Last day whose rewards were already handed out (when today was completed). */
    val awardedDay: Long = -1,
    /** Consecutive past planned days with nothing done. */
    val idleDays: Int = 0,
) {
    val giftCount: Int get() = inventory.values.sum()
}

enum class BuddyMood { HAPPY, LONELY, SAD }

object GrowthRules {
    /** Points needed for level 1…10. */
    val LEVELS = intArrayOf(0, 8, 20, 36, 56, 80, 110, 145, 185, 230)
    const val MAX_POINTS = 260
    const val MAX_LEVEL = 10
    /** Idle days before growth starts to slip. */
    const val GRACE_DAYS = 1
    const val DECAY_SMART = 2
    const val DECAY_HEART = 3
    val STREAK_GIFT_MILESTONES = setOf(7, 21, 30, 50, 66, 100, 150, 200, 365)
    private val WELCOME = mapOf(Gift.RICE_BALL to 2, Gift.COOKIE to 1)

    fun level(points: Int): Int = LEVELS.indexOfLast { points >= it } + 1

    /** Points still needed for the next level, or null at the top. */
    fun toNext(points: Int): Int? = level(points).let { if (it >= MAX_LEVEL) null else LEVELS[it] - points }

    /** 0 = just met … 4 = soulmates, from the average of both levels. */
    fun stage(b: Bond): Int = ((level(b.smart) + level(b.heart)) / 2 - 1).coerceIn(0, 9) / 2

    fun mood(g: Growth): BuddyMood = when {
        g.idleDays <= 0 -> BuddyMood.HAPPY
        g.idleDays <= GRACE_DAYS -> BuddyMood.LONELY
        else -> BuddyMood.SAD
    }

    /** Rewards for one finished (or just completed) day. */
    fun dayRewards(habits: List<Habit>, day: Long): List<Gift> {
        val (done, total) = HabitMath.dayProgress(habits, day)
        if (total == 0) return emptyList()
        val r = Random(day * 7919 + habits.size)
        val out = mutableListOf<Gift>()
        if (done == total) out += draw(r) else if (done > 0 && done * 2 >= total) out += pick(r, GiftRarity.COMMON)
        if (habits.any { HabitMath.isDone(it, day) && HabitMath.currentStreak(it, day) in STREAK_GIFT_MILESTONES }) out += pick(r, GiftRarity.RARE)
        if (HabitMath.dayOfWeek(day) == 7 && HabitMath.rangeRate(habits, day - 6, day) == 100) out += Gift.STAR_JAR
        return out
    }

    private fun draw(r: Random): Gift {
        val pool = listOf(GiftRarity.COMMON, GiftRarity.UNCOMMON, GiftRarity.RARE)
        var x = r.nextInt(pool.sumOf { it.weight })
        for (rar in pool) {
            if (x < rar.weight) return pick(r, rar)
            x -= rar.weight
        }
        return Gift.RICE_BALL
    }

    private fun pick(r: Random, rarity: GiftRarity): Gift = Gift.entries.filter { it.rarity == rarity }.let { it[r.nextInt(it.size)] }

    private fun Growth.add(gifts: List<Gift>): Growth {
        if (gifts.isEmpty()) return this
        val inv = inventory.toMutableMap()
        gifts.forEach { inv[it] = (inv[it] ?: 0) + 1 }
        return copy(inventory = inv, discovered = discovered + gifts)
    }

    private fun Growth.decay(): Growth = copy(bonds = bonds.mapValues { (_, b) ->
        b.copy(smart = (b.smart - DECAY_SMART).coerceAtLeast(0), heart = (b.heart - DECAY_HEART).coerceAtLeast(0))
    })

    data class Settled(val growth: Growth, val newGifts: List<Gift>, val decayed: Boolean)

    /**
     * Brings growth up to [today]: rewards for finished days, regression for idle days (after a grace day),
     * and today's rewards as soon as every planned habit is done.
     */
    fun settle(state: AppState, today: Long): Settled {
        var g = state.growth
        val habits = state.habits
        val gifts = mutableListOf<Gift>()
        var decayed = false
        if (g.settledDay < 0) {
            val welcome = WELCOME.flatMap { (k, n) -> List(n) { k } }
            g = g.copy(settledDay = today - 1).add(welcome)
            gifts += welcome
        }
        val from = maxOf(g.settledDay + 1, today - 60)
        for (d in from until today) {
            val (done, total) = HabitMath.dayProgress(habits, d)
            if (total == 0) continue
            if (d != g.awardedDay) dayRewards(habits, d).also { gifts += it; g = g.add(it) }
            val anyDone = habits.any { HabitMath.value(it, d) > 0 }
            if (anyDone || done > 0) {
                g = g.copy(idleDays = 0)
            } else {
                g = g.copy(idleDays = g.idleDays + 1)
                if (g.idleDays > GRACE_DAYS) { g = g.decay(); decayed = true }
            }
        }
        if (today - 1 > g.settledDay) g = g.copy(settledDay = today - 1)
        // Today: a check-in cheers the buddy up at once; completing the day hands out its gifts once.
        if (habits.any { HabitMath.value(it, today) > 0 }) g = g.copy(idleDays = 0)
        val (doneToday, totalToday) = HabitMath.dayProgress(habits, today)
        if (totalToday > 0 && doneToday == totalToday && g.awardedDay != today) {
            val r = dayRewards(habits, today)
            gifts += r
            g = g.add(r).copy(awardedDay = today)
        }
        return Settled(g, gifts, decayed)
    }

    data class Fed(val growth: Growth, val keepsake: Keepsake?, val levelUp: Boolean)

    /** Gives one [gift] to [avatar]. Returns null when there is no such gift in the inventory. */
    fun feed(g: Growth, avatar: Avatar, gift: Gift, random: Random = Random.Default): Fed? {
        val have = g.inventory[gift] ?: 0
        if (have <= 0 || avatar == Avatar.NONE) return null
        val before = g.bonds[avatar] ?: Bond()
        // A sad buddy grows a little slower until you are back on track.
        val factor = if (mood(g) == BuddyMood.SAD) 0.5 else 1.0
        val after = before.copy(
            smart = (before.smart + Math.round(gift.smart * factor).toInt()).coerceAtMost(MAX_POINTS),
            heart = (before.heart + Math.round(gift.heart * factor).toInt()).coerceAtMost(MAX_POINTS),
            gifts = before.gifts + 1,
        )
        val levelUp = level(after.smart) > level(before.smart) || level(after.heart) > level(before.heart)
        val inv = g.inventory.toMutableMap().apply { if (have == 1) remove(gift) else put(gift, have - 1) }
        var next = g.copy(inventory = inv, bonds = g.bonds + (avatar to after))
        // Something in return: guaranteed every 5th gift, otherwise more likely as the heart grows.
        val missing = Keepsake.entries.filter { it !in g.keepsakes }
        val chance = 0.15 + 0.03 * level(after.heart)
        val keepsake = if (missing.isNotEmpty() && (after.gifts % 5 == 0 || random.nextDouble() < chance)) {
            missing[random.nextInt(missing.size)]
        } else null
        if (keepsake != null) next = next.copy(keepsakes = next.keepsakes + (keepsake to avatar))
        return Fed(next, keepsake, levelUp)
    }
}
