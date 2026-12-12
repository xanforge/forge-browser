package com.xanforge.forgebrowser.core

/**
 * Local-first premium tools (v0.3.7): price tracker, expense
 * tracker, habit streaks, accent themes. All data stays on the
 * phone; codecs are pure + JVM-testable.
 */

data class PriceItem(
    val name: String, val url: String,
    val targetPrice: Double = 0.0, val lastPrice: Double = 0.0,
    val checkedMs: Long = 0L,
) {
    val hitTarget: Boolean
        get() = targetPrice > 0 && lastPrice > 0 && lastPrice <= targetPrice
}

object PriceTracker {
    fun encode(items: List<PriceItem>): String = items.joinToString("\n") {
        listOf(
            StoreCodec.escape(it.name), StoreCodec.escape(it.url),
            it.targetPrice.toString(), it.lastPrice.toString(),
            it.checkedMs.toString(),
        ).joinToString("\t")
    }

    fun decode(raw: String): List<PriceItem> = raw.lines().mapNotNull { line ->
        val p = line.split("\t")
        if (p.size < 2 || p[0].isBlank()) null else PriceItem(
            StoreCodec.unescape(p[0]), StoreCodec.unescape(p[1]),
            p.getOrNull(2)?.toDoubleOrNull() ?: 0.0,
            p.getOrNull(3)?.toDoubleOrNull() ?: 0.0,
            p.getOrNull(4)?.toLongOrNull() ?: 0L,
        )
    }
}

data class Expense(
    val label: String, val amount: Double,
    val category: String, val atMs: Long,
)

object ExpenseTracker {
    val CATEGORIES = listOf(
        "Food", "Transport", "Data/Airtime", "Rent", "Business", "Fun", "Other",
    )

    fun encode(items: List<Expense>): String = items.joinToString("\n") {
        listOf(
            StoreCodec.escape(it.label), it.amount.toString(),
            StoreCodec.escape(it.category), it.atMs.toString(),
        ).joinToString("\t")
    }

    fun decode(raw: String): List<Expense> = raw.lines().mapNotNull { line ->
        val p = line.split("\t")
        if (p.size < 2) null else Expense(
            StoreCodec.unescape(p[0]),
            p[1].toDoubleOrNull() ?: return@mapNotNull null,
            StoreCodec.unescape(p.getOrNull(2) ?: "Other"),
            p.getOrNull(3)?.toLongOrNull() ?: 0L,
        )
    }

    fun total(items: List<Expense>): Double = items.sumOf { it.amount }

    fun byCategory(items: List<Expense>): Map<String, Double> =
        items.groupBy { it.category }
            .mapValues { (_, v) -> v.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .associate { it.key to it.value }

    /** Total spent in the same calendar month as [nowMs] (UTC-free approx). */
    fun monthTotal(items: List<Expense>, nowMs: Long): Double {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = nowMs
        val month = cal.get(java.util.Calendar.MONTH)
        val year = cal.get(java.util.Calendar.YEAR)
        return items.filter {
            cal.timeInMillis = it.atMs
            cal.get(java.util.Calendar.MONTH) == month &&
                cal.get(java.util.Calendar.YEAR) == year
        }.sumOf { it.amount }
    }
}

data class Habit(
    val name: String,
    /** Epoch days (local) checked in, newest last. */
    val days: List<Long> = emptyList(),
) {
    fun checkedOn(epochDay: Long): Boolean = epochDay in days

    /** Current streak ending today or yesterday. */
    fun streak(todayEpochDay: Long): Int {
        val set = days.toSet()
        var day = when {
            todayEpochDay in set -> todayEpochDay
            todayEpochDay - 1 in set -> todayEpochDay - 1
            else -> return 0
        }
        var count = 0
        while (day in set) { count++; day-- }
        return count
    }

    fun toggle(todayEpochDay: Long): Habit =
        if (checkedOn(todayEpochDay)) {
            copy(days = days - todayEpochDay)
        } else {
            copy(days = (days + todayEpochDay).sorted().takeLast(365))
        }
}

object HabitTracker {
    fun encode(items: List<Habit>): String = items.joinToString("\n") {
        StoreCodec.escape(it.name) + "\t" + it.days.joinToString(",")
    }

    fun decode(raw: String): List<Habit> = raw.lines().mapNotNull { line ->
        val p = line.split("\t")
        if (p[0].isBlank()) null else Habit(
            StoreCodec.unescape(p[0]),
            p.getOrNull(1).orEmpty().split(",")
                .mapNotNull { it.toLongOrNull() },
        )
    }

    fun todayEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis / 86_400_000L
    }
}

/** Accent themes (gradient start/end). Applied app-wide. */
object AccentThemes {
    data class Accent(val name: String, val start: Int, val end: Int)

    val ALL: List<Accent> = listOf(
        Accent("🔥 Ember", 0xFFE65100.toInt(), 0xFFFFB300.toInt()),
        Accent("🌊 Ocean", 0xFF0277BD.toInt(), 0xFF26C6DA.toInt()),
        Accent("🌿 Forest", 0xFF2E7D32.toInt(), 0xFF9CCC65.toInt()),
        Accent("👑 Royal", 0xFF6A1B9A.toInt(), 0xFFEC407A.toInt()),
        Accent("🌑 Mono", 0xFF37474F.toInt(), 0xFF90A4AE.toInt()),
    )

    fun byName(name: String?): Accent =
        ALL.firstOrNull { it.name == name } ?: ALL.first()
}
