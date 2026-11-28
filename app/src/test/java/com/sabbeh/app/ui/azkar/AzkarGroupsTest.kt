package com.sabbeh.app.ui.azkar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AzkarGroupsTest {
    @Test
    fun `known chapter titles land in their thematic group`() {
        val expected = mapOf(
            "أَذْكَارُ الصَّبَاحِ" to AzkarGroup.MORNING_EVENING,
            "أَذْكَارُ النَّوْمِ" to AzkarGroup.SLEEP_WAKING,
            "دُعَاءُ الرُّكُوعِ" to AzkarGroup.PRAYER,
            "الأَذْكَارُ بَعْدَ السَّلَامِ مِنَ الصَّلَاةِ" to AzkarGroup.PRAYER,
            "الدُّعَاءُ قَبْلَ الطَّعَامِ" to AzkarGroup.FOOD_DRINK,
            "دُعَاءُ السَّفَرِ" to AzkarGroup.TRAVEL_HAJJ,
            "الدُّعَاءُ إِذَا نَزَلَ مَنْزِلًا فِي سَفَرٍ أَوْ غَيْرِهِ" to
                AzkarGroup.TRAVEL_HAJJ,
            "دُعَاءُ لُبْسِ الثَّوْبِ" to AzkarGroup.CLEANSING_HOME,
            "الدُّعَاءُ لِلْمَرِيضِ فِي عِيَادَتِهِ" to AzkarGroup.ILLNESS_DEATH,
            "الدُّعَاءُ لِلْمَيِّتِ فِي الصَّلَاةِ عَلَيْهِ" to AzkarGroup.ILLNESS_DEATH,
            "دُعَاءُ الهَمِّ والحُزْنِ" to AzkarGroup.DISTRESS_PROTECTION,
            "دُعَاءُ قَضَاءِ الدَّيْنِ" to AzkarGroup.DAILY_LIFE,
            "الدُّعَاءُ لِمَنْ سَقَاهُ" to AzkarGroup.FOOD_DRINK,
            "دُعَاءُ الرِّيحِ" to AzkarGroup.NATURE,
            "مِنْ أَدْعِيَةِ الاسْتِسْقَاءِ" to AzkarGroup.NATURE,
            "عنوان غير معروف" to AzkarGroup.OTHER
        )

        expected.forEach { (title, group) ->
            assertEquals(title, group, AzkarGroups.groupFor(title))
        }
    }

    @Test
    fun `groups keep enum order and place uncategorized last`() {
        val sections = listOf(
            section(null, "uncategorized"),
            section("دعاء الريح", "nature"),
            section("دعاء السفر", "travel")
        )

        val groups = AzkarGroups.group(sections)

        assertEquals(
            listOf(AzkarGroup.TRAVEL_HAJJ, AzkarGroup.NATURE, AzkarGroup.UNCATEGORIZED),
            groups.map { it.group }
        )
    }

    @Test
    fun `every section is assigned exactly once`() {
        val sections = listOf(
            section("أذكار الصباح", "morning"),
            section("دعاء الطعام", "food"),
            section("دعاء السفر", "travel"),
            section(null, "uncategorized"),
            section("عنوان غير معروف", "other")
        )

        val groups = AzkarGroups.group(sections)

        assertEquals(sections.size, groups.sumOf { it.sections.size })
        assertTrue(groups.all { it.sections.isNotEmpty() })
    }

    private fun section(title: String?, key: String) =
        AzkarSection(title = title, zekrs = emptyList(), key = key)
}
