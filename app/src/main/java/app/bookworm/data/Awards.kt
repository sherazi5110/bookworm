package app.bookworm.data

import java.time.DayOfWeek
import java.time.LocalDate

class Award(val n: Int, val set: Int, val goal: Int, val big: String, val small: String, val how: String, val again: String, val base: String)

/** 1,000 awards in 20 sets of 50. Every one is worked out from what was really read. */
class Awards(val sets: List<String>, val all: List<Award>) {
    fun inSet(set: Int) = all.subList(set * 50, set * 50 + 50)

    /** How far the reader is with each set, in that set's own unit. */
    fun best(m: Memory, books: List<Book>): IntArray {
        val best = IntArray(20); val read = m.days.filterValues { it.seconds >= 60 }
        val done = books.filter { it.id in m.finished }
        best[0] = (m.days.values.maxOfOrNull { it.seconds } ?: 0) / 60
        val ears = m.days.filterValues { it.heard >= 60 }
        best[1] = (m.days.values.maxOfOrNull { it.heard } ?: 0) / 60
        best[3] = (m.days.values.sumOf { it.heard.toLong() } / 3600).toInt()
        best[5] = longestRun(ears.keys)
        best[7] = ears.size
        best[9] = done.count { it.id in m.heard }
        best[2] = (m.days.values.sumOf { it.seconds.toLong() } / 3600).toInt()
        best[4] = longestRun(read.keys)
        best[6] = read.size
        best[8] = done.size
        best[10] = m.days.values.sumOf { it.pages }
        best[11] = done.maxOfOrNull { it.pages } ?: 0
        best[12] = m.days.values.count { it.early }
        best[13] = m.days.values.count { it.late }
        best[14] = read.keys.count { LocalDate.ofEpochDay(it).dayOfWeek == DayOfWeek.SATURDAY && it + 1 in read }
        best[16] = done.map { it.author }.filter { it.isNotBlank() }.distinct().size
        best[17] = m.days.values.sumOf { it.notes }
        // a week counts when it holds WEEK_GOAL minutes of reading; weeks start on Monday (1970-01-01 was a Thursday)
        best[18] = m.days.entries.groupBy { Math.floorDiv(it.key + 3, 7L) }.count { w -> w.value.sumOf { it.value.seconds } >= WEEK_GOAL * 60 }
        return best
    }

    fun earned(m: Memory, books: List<Book>): Set<Int> {
        val best = best(m, books); val out = HashSet<Int>()
        val genres = books.filter { it.id in m.finished }.groupingBy { it.genre }.eachCount()
        val months = m.days.filterValues { it.seconds >= 60 }.keys.map(LocalDate::ofEpochDay).groupBy { it.year to it.monthValue }.mapValues { it.value.size }
        val fullYears = months.keys.groupBy { it.first }.count { it.value.size == 12 }
        for (a in all) {
            val k = a.n % 50
            val got = when (a.set) {
                15 -> (genres[a.small] ?: 0) >= a.goal
                19 -> if (k >= 48) fullYears >= a.goal else months.any { (ym, n) -> ym.second == k / 4 + 1 && n >= if (k % 4 == 3) LocalDate.of(ym.first, ym.second, 1).lengthOfMonth() else a.goal }
                else -> best[a.set] >= a.goal
            }
            if (got) out += a.n
        }
        return out
    }

    companion object {
        const val WEEK_GOAL = 150

        fun longestRun(days: Set<Long>): Int = days.filter { it - 1 !in days }.maxOfOrNull { start -> generateSequence(start) { it + 1 }.takeWhile { it in days }.count() } ?: 0
    }
}
