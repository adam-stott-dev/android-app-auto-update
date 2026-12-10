package io.github.adamstottdev.updater

/**
 * Compares version names such as "1.2.10", "v0.1.42" or "2.0.0-beta.1".
 *
 * Numbers are compared as numbers, a missing part counts as 0, and a version with a
 * pre-release suffix ("-beta") is older than the same version without one.
 */
object Version {
    fun compare(a: String, b: String): Int {
        val pa = parse(a)
        val pb = parse(b)
        for (i in 0 until maxOf(pa.numbers.size, pb.numbers.size)) {
            val x = pa.numbers.getOrElse(i) { 0L }
            val y = pb.numbers.getOrElse(i) { 0L }
            if (x != y) return x.compareTo(y)
        }
        return when {
            pa.suffix == pb.suffix -> 0
            pa.suffix.isEmpty() -> 1
            pb.suffix.isEmpty() -> -1
            else -> comparePreRelease(pa.suffix, pb.suffix)
        }
    }

    fun isNewer(candidate: String, current: String) = compare(candidate, current) > 0

    /** "v1.2.3" and "release-1.2.3" become "1.2.3". */
    fun clean(tag: String): String {
        val start = tag.indexOfFirst { it.isDigit() }
        return if (start < 0) tag.trim() else tag.substring(start).trim()
    }

    private class Parsed(val numbers: List<Long>, val suffix: String)

    private fun parse(raw: String): Parsed {
        val v = clean(raw).substringBefore('+') // build metadata doesn't count
        val core = v.takeWhile { it.isDigit() || it == '.' }.trimEnd('.')
        val suffix = v.substring(core.length).trimStart('-', '.', '_').lowercase()
        val numbers = core.split('.').filter { it.isNotEmpty() }.map { it.toLongOrNull() ?: 0L }
        return Parsed(numbers, suffix)
    }

    private fun comparePreRelease(a: String, b: String): Int {
        val xa = a.split('.', '-')
        val xb = b.split('.', '-')
        for (i in 0 until maxOf(xa.size, xb.size)) {
            val x = xa.getOrNull(i) ?: return -1
            val y = xb.getOrNull(i) ?: return 1
            val nx = x.toLongOrNull()
            val ny = y.toLongOrNull()
            val c = when {
                nx != null && ny != null -> nx.compareTo(ny)
                nx != null -> -1
                ny != null -> 1
                else -> x.compareTo(y)
            }
            if (c != 0) return c
        }
        return 0
    }
}
