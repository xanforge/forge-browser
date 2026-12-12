package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumTest {
    @Test fun privacyScoreRewardsProtection() {
        val strong = PrivacyScore.compute(
            AppSettingsModel(
                adBlockEnabled = true, popupsBlocked = true,
                safeBrowsing = true, doNotTrack = true,
                cookiesEnabled = false, dataSaver = true,
            ),
        )
        assertTrue(strong.score >= 85)
        val weak = PrivacyScore.compute(
            AppSettingsModel(
                adBlockEnabled = false, popupsBlocked = false,
                safeBrowsing = false, doNotTrack = false,
            ),
        )
        assertTrue(weak.score < strong.score)
        assertTrue(weak.tips.isNotEmpty())
    }

    @Test fun dataSaverMeterEstimates() {
        assertEquals(0L, DataSaverMeter.estimatedSavedBytes(0, false))
        assertTrue(
            DataSaverMeter.estimatedSavedBytes(100, true) >
                DataSaverMeter.estimatedSavedBytes(100, false),
        )
        assertTrue(DataSaverMeter.label(100, false).contains("est."))
    }

    @Test fun gestureNavEdgesOnly() {
        assertEquals(GestureNav.Action.BACK,
            GestureNav.decide(10f, 300f, 10f, 1080))
        assertEquals(GestureNav.Action.FORWARD,
            GestureNav.decide(1070f, 780f, 10f, 1080))
        assertEquals(GestureNav.Action.NONE,
            GestureNav.decide(500f, 800f, 10f, 1080))
        assertEquals(GestureNav.Action.NONE,
            GestureNav.decide(10f, 300f, 400f, 1080))
        assertEquals(GestureNav.Action.NONE,
            GestureNav.decide(10f, 60f, 0f, 1080))
    }

    @Test fun dynamicThemeByHour() {
        assertTrue(DynamicTheme.isDarkAtHour(22))
        assertTrue(DynamicTheme.isDarkAtHour(3))
        assertFalse(DynamicTheme.isDarkAtHour(12))
        assertEquals(AppTheme.LIGHT, DynamicTheme.resolve(AppTheme.AUTO, 12))
        assertEquals(AppTheme.FORGE_DARK, DynamicTheme.resolve(AppTheme.AUTO, 23))
        assertEquals(AppTheme.LIGHT, DynamicTheme.resolve(AppTheme.LIGHT, 23))
    }

    @Test fun summarizerPicksKeySentences() {
        val text = buildString {
            append("Forge Browser downloads videos quickly on low end phones. ")
            append("The weather in Lagos is warm and humid during the rainy season. ")
            append("Forge Browser also saves WhatsApp statuses before they expire. ")
            append("Cooking rice properly requires rinsing the grains first. ")
            append("Downloads in Forge Browser resume after network drops. ")
            append("Football fans celebrate goals with loud cheers. ")
            append("Forge Browser blocks ads and trackers to save data. ")
            append("Gardening needs sunlight water and patience every week. ")
        }
        val summary = Summarizer.summarize(text, maxSentences = 3)
        assertEquals(3, summary.size)
        assertTrue(summary.any { it.contains("Forge Browser") })
    }

    @Test fun pinLockHashVerify() {
        val hash = PinLock.hash("1234", "salt")
        assertTrue(PinLock.verify("1234", "salt", hash))
        assertFalse(PinLock.verify("9999", "salt", hash))
        assertFalse(hash.contains("1234"))
        assertTrue(PinLock.isValidPin("123456"))
        assertFalse(PinLock.isValidPin("12"))
        assertFalse(PinLock.isValidPin("abcd"))
    }

    @Test fun converterUnits() {
        assertEquals(1000.0,
            Converter.convert(Converter.Kind.LENGTH, 1.0, "km", "m")!!, 0.001)
        assertEquals(212.0,
            Converter.convert(Converter.Kind.TEMP, 100.0, "°C", "°F")!!, 0.001)
        assertEquals(1000.0,
            Converter.convert(Converter.Kind.DATA, 1.0, "GB", "MB")!!, 0.001)
        assertEquals(1500.0, Converter.currency(1.0, 1500.0), 0.001)
    }

    @Test fun localToolsCodecsAndStreaks() {
        val prices = listOf(PriceItem("Phone", "https://x.example", 100.0, 90.0, 5L))
        assertEquals(prices, PriceTracker.decode(PriceTracker.encode(prices)))
        assertTrue(prices.first().hitTarget)

        val expenses = listOf(
            Expense("Food", 500.0, "Food", 1000L),
            Expense("Bus", 200.0, "Transport", 2000L),
        )
        assertEquals(expenses, ExpenseTracker.decode(ExpenseTracker.encode(expenses)))
        assertEquals(700.0, ExpenseTracker.total(expenses), 0.001)

        var habit = Habit("Code")
        habit = habit.toggle(100).toggle(101).toggle(102)
        assertEquals(3, habit.streak(102))
        assertEquals(3, habit.streak(103))
        assertEquals(0, habit.streak(105))
        assertEquals(listOf(habit), HabitTracker.decode(HabitTracker.encode(listOf(habit))))

        assertEquals("🔥 Ember", AccentThemes.byName(null).name)
        assertEquals(5, AccentThemes.ALL.size)
    }

    @Test fun downloadHubAndGreeting() {
        val stats = DownloadHub.stats(listOf(
            DownloadTask("1", "https://a", "a.mp4", 1000, 500,
                DownloadState.DOWNLOADING),
            DownloadTask("2", "https://b", "b.mp4", 1000, 1000,
                DownloadState.COMPLETED),
        ))
        assertEquals(1, stats.active)
        assertEquals(1, stats.completed)
        assertTrue(PersonalGreeting.headline(9).contains("Blxkhearted"))
        assertTrue(PersonalGreeting.subtitle(10, 0, 0).contains("blocked"))
    }
}
