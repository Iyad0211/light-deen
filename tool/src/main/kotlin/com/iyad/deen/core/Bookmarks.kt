package com.iyad.deen.core

import com.thelightphone.sdk.LightFileShare

/** One saved place in the Quran. */
data class Bookmark(val surah: Int, val ayah: Int)

/**
 * Quran bookmarks, kept as a small text file in the tool's shared folder so LightOS can show it
 * in the Tool Manager and include it in the user's cloud backups (LightOS 6.10).
 * One "surah:ayah" per line, oldest first.
 */
object Bookmarks {
    const val DIR = "bookmarks"
    private const val FILE = "$DIR/quran-bookmarks.txt"

    fun parse(text: String): List<Bookmark> =
        text.lineSequence().mapNotNull { line ->
            val p = line.trim().split(':')
            val s = p.getOrNull(0)?.trim()?.toIntOrNull()
            val a = p.getOrNull(1)?.trim()?.toIntOrNull()
            if (s != null && a != null && s in 1..114 && a >= 1) Bookmark(s, a) else null
        }.distinct().toList()

    fun format(list: List<Bookmark>): String =
        "# Deen Quran bookmarks: surah:ayah per line\n" + list.joinToString("\n") { "${it.surah}:${it.ayah}" } + "\n"

    fun read(share: LightFileShare): List<Bookmark> =
        share.read(FILE) { it.readText() }?.let(::parse).orEmpty()

    fun write(share: LightFileShare, list: List<Bookmark>) {
        share.write(FILE) { it.write(format(list)) }
    }
}

/**
 * Where a "Go to" query points: "2:255", "2 255" or "2.255" (surah and ayah), "36" (a surah),
 * or part of a surah's name ("yasin", "kahf", "الملك", "the cow"). Null if nothing matches.
 */
fun resolveGoTo(query: String, quran: List<Surah>): Bookmark? {
    val q = query.trim()
    if (q.isEmpty()) return null
    Regex("""^(\d{1,3})\s*[:.\s]\s*(\d{1,3})$""").find(q)?.let { m ->
        val s = m.groupValues[1].toInt()
        val a = m.groupValues[2].toInt()
        val surah = quran.getOrNull(s - 1) ?: return null
        return Bookmark(s, a.coerceIn(1, surah.verses.size))
    }
    q.toIntOrNull()?.let { n -> return if (n in 1..quran.size) Bookmark(n, 1) else null }

    fun norm(x: String) = x.lowercase()
        .replace(Regex("^(al|an|ar|as|ash|at|az|ad|adh)[- ]"), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")
        .replace("ـ", "")
    fun normAr(x: String) = x.replace(Regex("^ال"), "").replace(Regex("[\\u064B-\\u065F\\u0670]"), "")

    val nq = norm(q)
    val nqAr = normAr(q)
    val hit = quran.firstOrNull { norm(it.transliteration) == nq || normAr(it.arabicName) == nqAr || norm(it.english) == nq }
        ?: quran.firstOrNull {
            (nq.length >= 3 && (norm(it.transliteration).contains(nq) || norm(it.english).contains(nq))) ||
                (nqAr.length >= 2 && normAr(it.arabicName).contains(nqAr))
        }
    return hit?.let { Bookmark(it.number, 1) }
}
