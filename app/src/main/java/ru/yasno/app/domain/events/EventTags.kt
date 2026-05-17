package ru.yasno.app.domain.events

enum class EventTagGroup(
    val label: String,
) {
    FORMAT("Формат"),
    SCIENCE("Научное направление"),
    ACTIVITY("Тип активности"),
    LEVEL("Уровень подготовки"),
    AUDIENCE("Целевая аудитория"),
}

data class EventTag(
    val id: String,
    val label: String,
    val group: EventTagGroup,
)

object EventTagCatalog {
    val tags: List<EventTag> =
        listOf(
            EventTag("offline", "очно", EventTagGroup.FORMAT),
            EventTag("online", "онлайн", EventTagGroup.FORMAT),
            EventTag("hybrid", "гибрид", EventTagGroup.FORMAT),
            EventTag("conference", "конференция", EventTagGroup.FORMAT),
            EventTag("seminar", "семинар", EventTagGroup.FORMAT),
            EventTag("lecture", "лекция", EventTagGroup.FORMAT),
            EventTag("master_class", "мастер-класс", EventTagGroup.FORMAT),
            EventTag("workshop", "воркшоп", EventTagGroup.FORMAT),
            EventTag("round_table", "круглый стол", EventTagGroup.FORMAT),
            EventTag("hackathon", "хакатон", EventTagGroup.FORMAT),
            EventTag("scientific_school", "научная школа", EventTagGroup.FORMAT),
            EventTag("contest", "конкурс", EventTagGroup.FORMAT),
            EventTag("olympiad", "олимпиада", EventTagGroup.FORMAT),
            EventTag("it", "ИТ", EventTagGroup.SCIENCE),
            EventTag("ai", "искусственный интеллект", EventTagGroup.SCIENCE),
            EventTag("data_analysis", "анализ данных", EventTagGroup.SCIENCE),
            EventTag("robotics", "робототехника", EventTagGroup.SCIENCE),
            EventTag("engineering", "инженерия", EventTagGroup.SCIENCE),
            EventTag("physics", "физика", EventTagGroup.SCIENCE),
            EventTag("chemistry", "химия", EventTagGroup.SCIENCE),
            EventTag("biotech", "биотехнологии", EventTagGroup.SCIENCE),
            EventTag("medicine", "медицина", EventTagGroup.SCIENCE),
            EventTag("economics", "экономика", EventTagGroup.SCIENCE),
            EventTag("management", "управление", EventTagGroup.SCIENCE),
            EventTag("humanities", "гуманитарные науки", EventTagGroup.SCIENCE),
            EventTag("social_sciences", "социальные науки", EventTagGroup.SCIENCE),
            EventTag("interdisciplinary", "междисциплинарные исследования", EventTagGroup.SCIENCE),
            EventTag("project_work", "проектная работа", EventTagGroup.ACTIVITY),
            EventTag("publication", "публикация", EventTagGroup.ACTIVITY),
            EventTag("talk", "доклад", EventTagGroup.ACTIVITY),
            EventTag("grants", "гранты", EventTagGroup.ACTIVITY),
            EventTag("startups", "стартапы", EventTagGroup.ACTIVITY),
            EventTag("career", "карьера", EventTagGroup.ACTIVITY),
            EventTag("networking", "нетворкинг", EventTagGroup.ACTIVITY),
            EventTag("beginner", "для начинающих", EventTagGroup.LEVEL),
            EventTag("basic", "базовый уровень", EventTagGroup.LEVEL),
            EventTag("advanced", "продвинутый уровень", EventTagGroup.LEVEL),
            EventTag("students", "для студентов", EventTagGroup.AUDIENCE),
            EventTag("postgraduates", "для аспирантов", EventTagGroup.AUDIENCE),
            EventTag("young_scientists", "для молодых ученых", EventTagGroup.AUDIENCE),
            EventTag("sno_members", "для участников СНО", EventTagGroup.AUDIENCE),
            EventTag("public", "открыто для всех", EventTagGroup.AUDIENCE),
        )

    fun normalize(ids: Collection<String>): List<String> {
        val knownIds = tags.map { it.id }.toSet()
        return ids.map { it.trim() }
            .filter { it in knownIds }
            .distinct()
            .take(MAX_SELECTED_TAGS)
    }

    const val MAX_SELECTED_TAGS = 7
}
