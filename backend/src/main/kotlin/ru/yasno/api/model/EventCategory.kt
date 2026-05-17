package ru.yasno.api.model

enum class EventCategory(val code: String) {
    CONFERENCE("conference"),
    WEBINAR("webinar"),
    ROUND_TABLE("round_table"),
    WORKSHOP("workshop"),
    OTHER("other");

    companion object {
        fun fromCodeOrLegacy(value: String?): EventCategory? {
            val normalized = value.normalizeEventCategoryValue()
            if (normalized.isBlank()) return null

            return when (normalized) {
                CONFERENCE.code, "conf", "conference", "конференция" -> CONFERENCE
                WEBINAR.code, "webinar", "вебинар" -> WEBINAR
                ROUND_TABLE.code, "roundtable", "round_table", "круглый_стол" -> ROUND_TABLE
                WORKSHOP.code, "workshop", "masterclass", "master_class", "мастер_класс" -> WORKSHOP
                OTHER.code, "other", "другое" -> OTHER
                else -> null
            }
        }
    }
}

fun canonicalEventCategoryOrNull(value: String?): String? =
    EventCategory.fromCodeOrLegacy(value)?.code

fun requireCanonicalEventCategory(value: String?): String? {
    val raw = value?.trim()
    if (raw.isNullOrBlank()) return null
    return canonicalEventCategoryOrNull(raw)
        ?: throw IllegalArgumentException("Unsupported event category")
}

private fun String?.normalizeEventCategoryValue(): String =
    orEmpty()
        .trim()
        .lowercase()
        .replace('ё', 'е')
        .replace("-", "_")
        .replace(" ", "_")
