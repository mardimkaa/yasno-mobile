package ru.yasno.app.domain.events

enum class EventCategory(
    val code: String,
    private val searchAliases: Set<String>,
) {
    CONFERENCE("conference", setOf("conference", "conf", "конференция")),
    WEBINAR("webinar", setOf("webinar", "вебинар")),
    ROUND_TABLE("round_table", setOf("roundtable", "round_table", "круглый_стол", "круглый стол")),
    WORKSHOP("workshop", setOf("workshop", "masterclass", "master_class", "мастер_класс", "мастер-класс")),
    OTHER("other", setOf("other", "другое")),
    ;

    fun matchesQuery(query: String): Boolean {
        val normalizedQuery = query.normalizeCategoryValue()
        return code.contains(normalizedQuery) ||
            searchAliases.any { it.normalizeCategoryValue().contains(normalizedQuery) }
    }

    companion object {
        val default: EventCategory = CONFERENCE

        fun fromCodeOrLegacy(value: String?): EventCategory {
            val normalized = value.normalizeCategoryValue()

            return when (normalized) {
                CONFERENCE.code, "conf", "conference", "конференция" -> CONFERENCE
                WEBINAR.code, "webinar", "вебинар" -> WEBINAR
                ROUND_TABLE.code, "roundtable", "round_table", "круглый_стол" -> ROUND_TABLE
                WORKSHOP.code, "workshop", "masterclass", "master_class", "мастер_класс" -> WORKSHOP
                OTHER.code, "other", "другое" -> OTHER
                else -> OTHER
            }
        }
    }
}

fun String?.toEventCategory(): EventCategory = EventCategory.fromCodeOrLegacy(this)

private fun String?.normalizeCategoryValue(): String =
    orEmpty()
        .trim()
        .lowercase()
        .replace('ё', 'е')
        .replace("-", "_")
        .replace(" ", "_")
