package com.iyad.deen

import com.iyad.deen.core.Bookmark
import com.iyad.deen.core.Bookmarks
import com.iyad.deen.core.CalculationMethod
import com.iyad.deen.core.DeenSettings
import com.iyad.deen.core.Prayer
import com.iyad.deen.core.SavedPlace
import com.iyad.deen.core.Surah
import com.iyad.deen.core.buildAlerts
import com.iyad.deen.core.prayerOf
import com.iyad.deen.core.recentAlerts
import com.iyad.deen.core.resolveGoTo
import com.iyad.deen.core.upcomingAlerts
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeaturesTest {
    private val quran = listOf(
        Surah(1, "الفاتحة", "Al-Fatihah", "The Opener", true, List(7) { "v" }),
        Surah(2, "البقرة", "Al-Baqarah", "The Cow", false, List(286) { "v" }),
        Surah(18, "الكهف", "Al-Kahf", "The Cave", true, List(110) { "v" }),
        Surah(36, "يس", "Ya-Sin", "Ya Sin", true, List(83) { "v" }),
    ).let { known -> (1..114).map { n -> known.firstOrNull { it.number == n } ?: Surah(n, "س$n", "Surah$n", "S$n", true, List(10) { "v" }) } }

    @Test fun goTo() {
        assertEquals(Bookmark(2, 255), resolveGoTo("2:255", quran))
        assertEquals(Bookmark(2, 255), resolveGoTo(" 2 255 ", quran))
        assertEquals(Bookmark(1, 7), resolveGoTo("1:99", quran))
        assertEquals(Bookmark(36, 1), resolveGoTo("36", quran))
        assertEquals(Bookmark(18, 1), resolveGoTo("kahf", quran))
        assertEquals(Bookmark(18, 1), resolveGoTo("Al-Kahf", quran))
        assertEquals(Bookmark(2, 1), resolveGoTo("the cow", quran))
        assertEquals(Bookmark(18, 1), resolveGoTo("الكهف", quran))
        assertNull(resolveGoTo("200", quran))
        assertNull(resolveGoTo("", quran))
    }

    @Test fun bookmarksRoundTrip() {
        val list = listOf(Bookmark(2, 255), Bookmark(36, 1))
        assertEquals(list, Bookmarks.parse(Bookmarks.format(list)))
        assertEquals(listOf(Bookmark(1, 1)), Bookmarks.parse("junk\n1:1\n1:1\n999:2\n"))
    }

    @Test fun notificationsLists() {
        val s = DeenSettings(place = SavedPlace(25.2854, 51.5310, "Doha", "QA"), method = CalculationMethod.Qatar)
        val zone = ZoneId.of("Asia/Qatar")
        val now = Instant.parse("2026-12-08T12:00:00Z") // 3 pm in Doha, after Dhuhr
        val planned = buildAlerts(s, now, zone)
        assertTrue(planned.isNotEmpty() && planned.all { it.atMillis > now.toEpochMilli() })
        val recent = recentAlerts(s, now.toEpochMilli())
        assertTrue(recent.isNotEmpty() && recent.all { it.atMillis <= now.toEpochMilli() })
        assertTrue(recent.any { prayerOf(it.id) == Prayer.Dhuhr })
        val cleared = recentAlerts(s.copy(dismissedAlerts = recent.map { it.id }.toSet()), now.toEpochMilli())
        assertTrue(cleared.isEmpty())
        val upcoming = upcomingAlerts(s, now.toEpochMilli())
        assertTrue(upcoming.all { it.atMillis <= now.toEpochMilli() + 48 * 3_600_000L })
    }
}
