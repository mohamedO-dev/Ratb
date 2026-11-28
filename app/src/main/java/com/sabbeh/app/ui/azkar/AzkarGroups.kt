package com.sabbeh.app.ui.azkar

import androidx.annotation.StringRes
import com.sabbeh.app.R
import com.sabbeh.core.arabic.ArabicNormalizer

/** Thematic group shown above one or more category cards on the Azkar screen. */
enum class AzkarGroup(@param:StringRes val titleRes: Int) {
    MORNING_EVENING(R.string.azkar_group_morning_evening),
    SLEEP_WAKING(R.string.azkar_group_sleep_waking),
    PRAYER(R.string.azkar_group_prayer),
    FOOD_DRINK(R.string.azkar_group_food),
    TRAVEL_HAJJ(R.string.azkar_group_travel),
    CLEANSING_HOME(R.string.azkar_group_cleansing),
    ILLNESS_DEATH(R.string.azkar_group_illness),
    DISTRESS_PROTECTION(R.string.azkar_group_distress),
    DAILY_LIFE(R.string.azkar_group_daily),
    NATURE(R.string.azkar_group_nature),
    OTHER(R.string.azkar_group_other),
    UNCATEGORIZED(R.string.azkar_uncategorized)
}

data class AzkarGroupSection(val group: AzkarGroup, val sections: List<AzkarSection>)

/**
 * Assigns every category to one thematic group using normalized keywords in
 * the category title. The assignment is deterministic: the first matching
 * group in [AzkarGroup] order wins, and anything unmatched falls back to
 * [AzkarGroup.OTHER] or [AzkarGroup.UNCATEGORIZED].
 */
object AzkarGroups {
    fun group(sections: List<AzkarSection>): List<AzkarGroupSection> {
        val grouped = LinkedHashMap<AzkarGroup, MutableList<AzkarSection>>()
        sections.forEach { section ->
            val group = groupFor(section.title)
            grouped.getOrPut(group) { mutableListOf() } += section
        }
        return AzkarGroup.entries.mapNotNull { group ->
            grouped[group]?.let { AzkarGroupSection(group = group, sections = it) }
        }
    }

    fun groupFor(title: String?): AzkarGroup {
        if (title == null) return AzkarGroup.UNCATEGORIZED
        val normalized = ArabicNormalizer.normalizeForSearch(title)
        return NORMALIZED_KEYWORDS
            .firstOrNull { (_, keywords) -> keywords.any(normalized::contains) }
            ?.first
            ?: AzkarGroup.OTHER
    }

    private val GROUP_KEYWORDS: List<Pair<AzkarGroup, List<String>>> = listOf(
        AzkarGroup.MORNING_EVENING to listOf("صباح", "مساء"),
        AzkarGroup.SLEEP_WAKING to listOf(
            "نوم",
            "استيقاظ",
            "تقلب",
            "رؤيا",
            "حلم",
            "فزع",
            "منام"
        ),
        AzkarGroup.PRAYER to listOf(
            "استفتاح",
            "ركوع",
            "سجود",
            "تشهد",
            "اذان",
            "مسجد",
            "وتر",
            "قنوت",
            "استخار",
            "جلسة بين السجدتين",
            "بعد السلام",
            "الصلاة على النبي",
            "سجود التلاوة"
        ),
        AzkarGroup.FOOD_DRINK to listOf(
            "طعام",
            "افطار",
            "افطر",
            "صائم",
            "ضيف",
            "سقاه",
            "باكورة",
            "عطاس",
            "عطس",
            "شراب",
            "اكل"
        ),
        AzkarGroup.TRAVEL_HAJJ to listOf(
            "سفر",
            "ركوب",
            "قرية",
            "بلدة",
            "سوق",
            "مركوب",
            "مسافر",
            "مقيم",
            "اسحر",
            "حج",
            "عمرة",
            "احرم",
            "اسود",
            "صفا",
            "مروة",
            "عرفة",
            "مشعر",
            "جمار"
        ),
        AzkarGroup.CLEANSING_HOME to listOf(
            "وضوء",
            "خلاء",
            "ثوب",
            "لبس",
            "منزل",
            "بيت"
        ),
        AzkarGroup.ILLNESS_DEATH to listOf(
            "مريض",
            "عيادة",
            "محتضر",
            "ميت",
            "مصيبة",
            "تعزية",
            "قبر",
            "قبور",
            "جناز",
            "فرط"
        ),
        AzkarGroup.DISTRESS_PROTECTION to listOf(
            "هم",
            "حزن",
            "كرب",
            "غضب",
            "وسوس",
            "شيطان",
            "شياطين",
            "خوف",
            "خاف",
            "ظلم",
            "عدو",
            "سلطان",
            "طيرة",
            "شرك",
            "دجال",
            "عين",
            "وجع",
            "مبتلى",
            "شك",
            "غلب"
        ),
        AzkarGroup.DAILY_LIFE to listOf(
            "مولود",
            "اولاد",
            "متزوج",
            "زوجة",
            "مجلس",
            "سلام",
            "مدح",
            "زكي",
            "احبك",
            "ماله",
            "اقرض",
            "بارك",
            "سببت",
            "امر",
            "دين",
            "استغفر",
            "توبة",
            "تسبيح",
            "تحميد",
            "تهليل",
            "خير",
            "اداب",
            "تهنئة",
            "صنع",
            "غفر",
            "عرض",
            "رد",
            "يسبح",
            "اذنب",
            "ذبح",
            "نحر"
        ),
        AzkarGroup.NATURE to listOf(
            "ريح",
            "رعد",
            "استسقاء",
            "مطر",
            "استصحاء",
            "هلال",
            "ديك",
            "كلاب",
            "حمار",
            "نباح"
        )
    )

    private val NORMALIZED_KEYWORDS: List<Pair<AzkarGroup, List<String>>> =
        GROUP_KEYWORDS.map { (group, keywords) ->
            group to keywords.map(ArabicNormalizer::normalizeForSearch)
        }
}
