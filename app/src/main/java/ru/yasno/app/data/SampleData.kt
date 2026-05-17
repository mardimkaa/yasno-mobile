package ru.yasno.app.data

import ru.yasno.app.domain.common.Contact
import ru.yasno.app.domain.common.SocialLink
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.profile.UserProfile
import ru.yasno.app.domain.sno.Sno

/**
 * UI placeholder data for screens that are not yet connected to a real backend.
 *
 * ALL values are fictional and do not represent real people, organizations,
 * or events. No PII (personal identifiable information) is present.
 *
 * When backend integration is complete, replace all SampleData references
 * with ViewModel-driven data from the repository layer.
 */

object SampleData {
    val universities =
        listOf(
            "Университет Наук",
            "Технический Университет",
            "Гуманитарный Университет",
            "Инженерная Академия",
        )

    val snoNames =
        listOf(
            "СНО Университета Наук",
            "СНО Технического Университета",
            "СНО Инженерной Академии",
        )

    val events =
        listOf(
            Event(
                id = "1",
                title = "XIV Научно-техническая конференция",
                description =
                    "Ежегодная межвузовская научная конференция для студентов и аспирантов. " +
                        "Доклады по направлениям: IT, инженерия, естественные науки. " +
                        "Лучшие работы будут рекомендованы к публикации в сборнике.",
                date = "15 апреля 2026",
                time = "10:00",
                location = "Университет Наук, ауд. Б-301",
                isOnline = false,
                organizerName = "Организатор А.В.",
                snoName = "СНО Университета Наук",
                snoId = "1",
                category = EventCategory.CONFERENCE.code,
                tags = listOf("наука", "доклады", "публикации"),
                participantsCount = 45,
                maxParticipants = 100,
                registrationDeadline = "10 апреля 2026",
                isFeatured = true,
                isRecommended = true,
                latitude = 55.7558,
                longitude = 37.6173,
                organizerEmail = "organizer@example.com",
                organizerPhone = "+7 (999) 123-45-67",
                participantNames = listOf("Иванов И.", "Петрова А.", "Сидоров К.", "Козлова М.", "Новиков Д."),
            ),
            Event(
                id = "2",
                title = "Закрытие Студенческой научной конференции",
                description =
                    "Торжественное закрытие конференции с награждением лучших " +
                        "участников и презентацией итогов года.",
                date = "22 апреля 2026",
                time = "18:00",
                location = "Технопарк, 3 этаж",
                isOnline = false,
                organizerName = "Организатор М.С.",
                snoName = "СНО Технического Университета",
                snoId = "2",
                category = EventCategory.CONFERENCE.code,
                tags = listOf("закрытие", "награждение", "итоги"),
                participantsCount = 60,
                maxParticipants = 80,
                registrationDeadline = "20 апреля 2026",
                isFeatured = true,
                latitude = 55.7612,
                longitude = 37.6322,
                organizerEmail = "tech@example.com",
                participantNames = listOf("Алексеев В.", "Борисова Е.", "Громов С."),
                isPast = true,
            ),
            Event(
                id = "3",
                title = "Вебинар: Основы научного письма",
                description =
                    "Онлайн-семинар о правилах оформления научных статей, " +
                        "структуре публикации и работе с научными журналами.",
                date = "5 мая 2026",
                time = "15:00",
                location = "",
                isOnline = true,
                onlineLink = "https://example.com/meeting/demo",
                organizerName = "Организатор К.Л.",
                snoName = "СНО Университета Наук",
                snoId = "1",
                category = EventCategory.WEBINAR.code,
                tags = listOf("научное письмо", "публикации", "онлайн"),
                participantsCount = 30,
                maxParticipants = 50,
                registrationDeadline = "4 мая 2026",
                isRecommended = true,
            ),
            Event(
                id = "4",
                title = "Круглый стол: ИИ в образовании",
                description =
                    "Дискуссия о применении искусственного интеллекта в учебном процессе. " +
                        "Приглашены эксперты из ведущих технологических компаний.",
                date = "12 мая 2026",
                time = "14:00",
                location = "Инженерная Академия, конференц-зал",
                isOnline = false,
                organizerName = "Организатор А.Н.",
                snoName = "СНО Инженерной Академии",
                snoId = "3",
                category = EventCategory.ROUND_TABLE.code,
                tags = listOf("ИИ", "образование", "дискуссия"),
                participantsCount = 25,
                maxParticipants = 30,
                registrationDeadline = "10 мая 2026",
                latitude = 55.7520,
                longitude = 37.6100,
                organizerEmail = "ai@example.com",
                organizerPhone = "+7 (999) 765-43-21",
                participantNames = listOf("Федоров А.", "Яковлева О."),
            ),
            Event(
                id = "5",
                title = "Мастер-класс по грантовым заявкам",
                description =
                    "Практический семинар по подготовке заявок на гранты. " +
                        "Разбор успешных примеров и типичных ошибок.",
                date = "20 мая 2026",
                time = "11:00",
                location = "Университет Наук, ауд. А-205",
                isOnline = false,
                organizerName = "Организатор А.В.",
                snoName = "СНО Университета Наук",
                snoId = "1",
                category = EventCategory.WORKSHOP.code,
                tags = listOf("гранты", "финансирование", "наука"),
                participantsCount = 20,
                maxParticipants = 40,
                registrationDeadline = "18 мая 2026",
                isRecommended = true,
                latitude = 55.7558,
                longitude = 37.6173,
            ),
        )

    val snoList =
        listOf(
            Sno(
                id = "1",
                name = "СНО Университета Наук",
                description =
                    "Студенческое научное общество факультета информационных технологий. " +
                        "Занимаемся организацией конференций, хакатонов и научных семинаров. " +
                        "Помогаем студентам с публикациями и грантовыми заявками.",
                university = "Университет Наук",
                headName = "Руководитель А.В.",
                membersCount = 35,
                eventsCount = 4,
                socialLinks =
                    listOf(
                        SocialLink("telegram", "https://t.me/example_sno_1"),
                        SocialLink("vk", "https://vk.com/example_sno_1"),
                    ),
                contacts =
                    listOf(
                        Contact("Руководитель А.В.", "Руководитель"),
                    ),
                category = "Информационные технологии",
                createdAt = "2022-09-01",
                announcements =
                    listOf(
                        "Открыт приём заявок на XIV конференцию до 10 апреля",
                        "Новый грантовый конкурс — подробности на канале в Telegram",
                    ),
                memberNames = listOf("Иванов И.", "Петрова А.", "Сидоров К.", "Козлова М.", "Новиков Д."),
                email = "sno_science@example.com",
                phone = "+7 (999) 111-22-33",
            ),
            Sno(
                id = "2",
                name = "СНО Технического Университета",
                description =
                    "Научное общество студентов технического университета. " +
                        "Проводим межвузовские мероприятия, конкурсы и проектные сессии.",
                university = "Технический Университет",
                headName = "Руководитель М.С.",
                membersCount = 50,
                eventsCount = 18,
                socialLinks =
                    listOf(
                        SocialLink("telegram", "https://t.me/example_sno_2"),
                        SocialLink("vk", "https://vk.com/example_sno_2"),
                    ),
                contacts =
                    listOf(
                        Contact("Руководитель М.С.", "Руководитель"),
                    ),
                category = "Инженерия",
                createdAt = "2021-03-15",
                announcements =
                    listOf(
                        "Результаты хакатона опубликованы — проверяйте рейтинг",
                    ),
                memberNames = listOf("Алексеев В.", "Борисова Е.", "Громов С.", "Дмитриева О."),
                email = "sno_tech@example.com",
            ),
            Sno(
                id = "3",
                name = "СНО Инженерной Академии",
                description =
                    "Студенческое научное общество Инженерной Академии. " +
                        "Фокус на фундаментальных исследованиях и прикладных проектах. " +
                        "Сотрудничество с ведущими лабораториями.",
                university = "Инженерная Академия",
                headName = "Руководитель А.Н.",
                membersCount = 40,
                eventsCount = 15,
                socialLinks =
                    listOf(
                        SocialLink("telegram", "https://t.me/example_sno_3"),
                        SocialLink("vk", "https://vk.com/example_sno_3"),
                    ),
                contacts =
                    listOf(
                        Contact("Руководитель А.Н.", "Руководитель"),
                    ),
                category = "Естественные науки",
                createdAt = "2023-01-10",
                announcements = emptyList(),
                memberNames = listOf("Федоров А.", "Яковлева О.", "Кузнецов П."),
                email = "sno_eng@example.com",
                phone = "+7 (999) 333-44-55",
            ),
        )

    val currentUser =
        UserProfile(
            id = "user_demo",
            firstName = "Анна",
            lastName = "Примерова",
            middleName = "Сергеевна",
            email = "user@example.com",
            university = "Университет Наук",
            snoName = "СНО Университета Наук",
            role = "Студент",
            scientificSupervisor = "Наставников И.П.",
            profileDescription = "Секретарь студенческого научного общества",
            socialLinks =
                listOf(
                    SocialLink("telegram", "https://t.me/example_user"),
                    SocialLink("vk", "https://vk.com/example_user"),
                ),
        )
}
