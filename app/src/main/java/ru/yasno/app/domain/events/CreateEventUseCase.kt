package ru.yasno.app.domain.events

import java.util.Calendar
import java.util.GregorianCalendar
import javax.inject.Inject

data class CreateEventInput(
    val title: String,
    val shortDescription: String = "",
    val description: String,
    val date: String,
    val time: String,
    val endDate: String = "",
    val endTime: String = "",
    val registrationDeadline: String = "",
    val location: String,
    val onlineLink: String,
    val isOnline: Boolean = false,
    val format: EventFormat = if (isOnline) EventFormat.ONLINE else EventFormat.OFFLINE,
    val universityId: String = "",
    val contactName: String = "",
    val contactTelegramOrEmail: String = "",
    val participantRequirements: String = "",
    val program: String = "",
    val certificateInfo: String = "",
    val category: EventCategory,
    val tagsInput: String,
    val selectedTagIds: Set<String> = emptySet(),
    val maxParticipants: String,
    val snoId: String,
    val bannerImageUrl: String,
    val registrationFields: List<RegistrationFieldConfig> = emptyList(),
)

data class CreateEventValidationErrors(
    val titleError: String? = null,
    val shortDescriptionError: String? = null,
    val descriptionError: String? = null,
    val dateError: String? = null,
    val timeError: String? = null,
    val endDateError: String? = null,
    val endTimeError: String? = null,
    val registrationDeadlineError: String? = null,
    val locationError: String? = null,
    val onlineLinkError: String? = null,
    val universityError: String? = null,
    val contactError: String? = null,
    val tagsError: String? = null,
    val maxParticipantsError: String? = null,
)

sealed interface CreateEventResult {
    data object Success : CreateEventResult

    data class ValidationFailed(val errors: CreateEventValidationErrors) : CreateEventResult

    data class Failure(val message: String) : CreateEventResult
}

class CreateEventUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(input: CreateEventInput): CreateEventResult {
            val validationErrors = validateCreateEventInput(input)
            if (validationErrors != null) {
                return CreateEventResult.ValidationFailed(validationErrors)
            }

            val event =
                Event(
                    id = "",
                    title = input.title.trim(),
                    shortDescription = input.shortDescription.trim(),
                    description = input.description.trim(),
                    date = input.date.trim(),
                    time = input.time.trim(),
                    endDate = input.endDate.trim().ifBlank { input.date.trim() },
                    endTime = input.endTime.trim(),
                    location = if (input.format == EventFormat.ONLINE) "" else input.location.trim(),
                    isOnline = input.format != EventFormat.OFFLINE,
                    format = input.format,
                    onlineLink = if (input.format == EventFormat.OFFLINE) "" else input.onlineLink.trim(),
                    universityId = input.universityId.trim(),
                    organizerName = "",
                    contactName = input.contactName.trim(),
                    contactEmail = input.contactTelegramOrEmail.trim().takeIf { "@" in it }.orEmpty(),
                    contactTelegram = input.contactTelegramOrEmail.trim().takeIf { "@" !in it }.orEmpty(),
                    snoName = "",
                    snoId = input.snoId.trim(),
                    category = input.category.code,
                    tags = input.normalizedTags(),
                    registrationDeadline = input.registrationDeadline.trim(),
                    maxParticipants = input.maxParticipants.toIntOrNull() ?: 0,
                    participantRequirements = input.participantRequirements.trim(),
                    program = input.program.trim(),
                    certificateInfo = input.certificateInfo.trim(),
                    bannerUrl = input.bannerImageUrl.trim(),
                    registrationFields = input.registrationFields,
                )

            return eventsRepository.createEvent(event).fold(
                onSuccess = { CreateEventResult.Success },
                onFailure = { error ->
                    CreateEventResult.Failure(error.message ?: "Ошибка публикации")
                },
            )
        }
    }

class LoadEventForEditUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(eventId: String): Result<Event> = eventsRepository.getEvent(eventId)
    }

class UpdateEventUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            expectedVersion: Int,
            input: CreateEventInput,
        ): CreateEventResult {
            val validationErrors = validateCreateEventInput(input)
            if (validationErrors != null) {
                return CreateEventResult.ValidationFailed(validationErrors)
            }

            val event =
                Event(
                    id = eventId,
                    title = input.title.trim(),
                    shortDescription = input.shortDescription.trim(),
                    description = input.description.trim(),
                    date = input.date.trim(),
                    time = input.time.trim(),
                    endDate = input.endDate.trim().ifBlank { input.date.trim() },
                    endTime = input.endTime.trim(),
                    location = if (input.format == EventFormat.ONLINE) "" else input.location.trim(),
                    isOnline = input.format != EventFormat.OFFLINE,
                    format = input.format,
                    onlineLink = if (input.format == EventFormat.OFFLINE) "" else input.onlineLink.trim(),
                    universityId = input.universityId.trim(),
                    organizerName = "",
                    contactName = input.contactName.trim(),
                    contactEmail = input.contactTelegramOrEmail.trim().takeIf { "@" in it }.orEmpty(),
                    contactTelegram = input.contactTelegramOrEmail.trim().takeIf { "@" !in it }.orEmpty(),
                    snoName = "",
                    snoId = input.snoId.trim(),
                    category = input.category.code,
                    tags = input.normalizedTags(),
                    registrationDeadline = input.registrationDeadline.trim(),
                    maxParticipants = input.maxParticipants.toIntOrNull() ?: 0,
                    participantRequirements = input.participantRequirements.trim(),
                    program = input.program.trim(),
                    certificateInfo = input.certificateInfo.trim(),
                    bannerUrl = input.bannerImageUrl.trim(),
                    registrationFields = input.registrationFields,
                )

            return eventsRepository.updateEvent(event, expectedVersion).fold(
                onSuccess = { CreateEventResult.Success },
                onFailure = { error -> CreateEventResult.Failure(error.message ?: "Ошибка сохранения") },
            )
        }
    }

private fun validateCreateEventInput(input: CreateEventInput): CreateEventValidationErrors? {
    var hasErrors = false

    val titleError =
        when {
            input.title.isBlank() -> {
                hasErrors = true
                "Введите название мероприятия"
            }
            input.title.trim().length !in 5..120 -> {
                hasErrors = true
                "Название должно быть от 5 до 120 символов"
            }
            else -> null
        }

    val shortDescriptionError =
        when {
            input.shortDescription.isBlank() -> {
                hasErrors = true
                "Добавьте краткое описание"
            }
            input.shortDescription.trim().length !in 30..180 -> {
                hasErrors = true
                "Краткое описание должно быть от 30 до 180 символов"
            }
            else -> null
        }

    val descriptionError =
        if (input.description.length > 3000) {
            hasErrors = true
            "Описание не должно превышать 3000 символов"
        } else {
            null
        }

    val startDateTime = input.startCalendarOrNull()
    val endDateTime = input.endCalendarOrNull()
    val deadlineDateTime = input.deadlineCalendarOrNull()
    val startDate = calendarDateOrNull(input.date)
    val endDate = calendarDateOrNull(input.endDate.ifBlank { input.date })

    val dateError =
        when {
            input.date.isBlank() -> {
                hasErrors = true
                "Укажите дату"
            }
            !isValidCalendarDate(input.date) -> {
                hasErrors = true
                "Формат: дд.мм.гггг"
            }
            startDateTime != null && startDateTime.before(Calendar.getInstance()) -> {
                hasErrors = true
                "Дата и время начала не могут быть в прошлом"
            }
            else -> null
        }

    val timeError =
        when {
            input.time.isBlank() -> {
                hasErrors = true
                "Укажите время"
            }
            !isValidTime(input.time) -> {
                hasErrors = true
                "Формат: чч:мм"
            }
            else -> null
        }

    val endDateError =
        when {
            input.endDate.isNotBlank() && !isValidCalendarDate(input.endDate) -> {
                hasErrors = true
                "Формат: дд.мм.гггг"
            }
            startDate != null && endDate != null && endDate.before(startDate) -> {
                hasErrors = true
                "Дата окончания не может быть раньше даты начала"
            }
            else -> null
        }

    val endTimeError =
        when {
            input.endTime.isBlank() -> {
                hasErrors = true
                "Укажите время окончания"
            }
            !isValidTime(input.endTime) -> {
                hasErrors = true
                "Формат: чч:мм"
            }
            startDateTime != null && endDateTime != null && !endDateTime.after(startDateTime) -> {
                hasErrors = true
                "Окончание должно быть позже начала"
            }
            else -> null
        }

    val registrationDeadlineError =
        when {
            input.registrationDeadline.isBlank() -> {
                hasErrors = true
                "Укажите дедлайн регистрации"
            }
            deadlineDateTime == null -> {
                hasErrors = true
                "Формат: дд.мм.гггг чч:мм"
            }
            startDateTime != null && deadlineDateTime.after(startDateTime) -> {
                hasErrors = true
                "Дедлайн должен быть не позже начала"
            }
            else -> null
        }

    val locationError =
        if (input.format != EventFormat.ONLINE) {
            validateAddress(input.location)?.also { hasErrors = true }
        } else {
            null
        }

    val onlineLinkError =
        if (input.format != EventFormat.OFFLINE) {
            when {
                input.onlineLink.isBlank() -> {
                    hasErrors = true
                    "Укажите ссылку на трансляцию"
                }
                !isValidEventUrl(input.onlineLink) -> {
                    hasErrors = true
                    "Введите корректную ссылку (https://...)"
                }
                else -> null
            }
        } else {
            null
        }

    val universityError =
        if (input.universityId.isBlank()) {
            hasErrors = true
            "Выберите ВУЗ"
        } else {
            null
        }

    val contactError =
        when {
            input.contactName.isBlank() || input.contactTelegramOrEmail.isBlank() -> {
                hasErrors = true
                "Укажите ответственное лицо и контакт"
            }
            !isValidContact(input.contactTelegramOrEmail) -> {
                hasErrors = true
                "Укажите email или Telegram"
            }
            else -> null
        }

    val tagsError =
        if (input.normalizedTags().isEmpty()) {
            hasErrors = true
            "Выберите хотя бы один тег"
        } else {
            null
        }

    val maxParticipantsError =
        if (input.maxParticipants.isBlank()) {
            null
        } else {
            val count = input.maxParticipants.toIntOrNull()
            when {
                count == null -> {
                    hasErrors = true
                    "Введите число"
                }
                count !in 1..9999 -> {
                    hasErrors = true
                    "Лимит должен быть от 1 до 9999"
                }
                else -> null
            }
        }

    if (!hasErrors) {
        return null
    }

    return CreateEventValidationErrors(
        titleError = titleError,
        shortDescriptionError = shortDescriptionError,
        descriptionError = descriptionError,
        dateError = dateError,
        timeError = timeError,
        endDateError = endDateError,
        endTimeError = endTimeError,
        registrationDeadlineError = registrationDeadlineError,
        locationError = locationError,
        onlineLinkError = onlineLinkError,
        universityError = universityError,
        contactError = contactError,
        tagsError = tagsError,
        maxParticipantsError = maxParticipantsError,
    )
}

private fun isValidEventUrl(url: String): Boolean = url.startsWith("http://") || url.startsWith("https://")

private fun isValidContact(value: String): Boolean {
    val trimmed = value.trim()
    return EMAIL_REGEX.matches(trimmed) || TELEGRAM_REGEX.matches(trimmed)
}

private fun validateAddress(address: String): String? {
    val trimmed = address.trim()
    if (trimmed.isBlank()) return "Укажите адрес проведения"
    if (trimmed.length < 10) return "Адрес должен быть не короче 10 символов"
    if (trimmed.split(Regex("""\s+""")).size < 2) return "Адрес должен содержать город и улицу или площадку"
    if (trimmed.all { it.isDigit() || it.isWhitespace() }) return "Адрес не может состоять только из цифр"
    if (trimmed.none { it.isLetter() }) return "Адрес должен содержать буквы"
    val normalized = trimmed.lowercase().replace('ё', 'е')
    val hasAddressMarker =
        ADDRESS_MARKERS.any { marker -> normalized.contains(marker) }
    return if (hasAddressMarker) null else "Добавьте город, улицу, дом или корпус"
}

private fun isValidCalendarDate(value: String): Boolean {
    if (!DATE_REGEX.matches(value)) return false
    val (day, month, year) = value.split(".").map { it.toIntOrNull() ?: return false }
    return try {
        GregorianCalendar().apply {
            isLenient = false
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            time
        }
        true
    } catch (_: IllegalArgumentException) {
        false
    }
}

private fun calendarDateOrNull(value: String): Calendar? {
    if (!isValidCalendarDate(value)) return null
    val (day, month, year) = value.split(".").map { it.toIntOrNull() ?: return null }
    return GregorianCalendar(year, month - 1, day)
}

private fun isValidTime(value: String): Boolean {
    if (!TIME_REGEX.matches(value)) return false
    val hour = value.substringBefore(':').toIntOrNull() ?: return false
    val minute = value.substringAfter(':').toIntOrNull() ?: return false
    return hour in 0..23 && minute in 0..59
}

private fun CreateEventInput.normalizedTags(): List<String> =
    if (selectedTagIds.isNotEmpty()) {
        EventTagCatalog.normalize(selectedTagIds)
    } else {
        tagsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(EventTagCatalog.MAX_SELECTED_TAGS)
    }

private fun CreateEventInput.startCalendarOrNull(): Calendar? = dateTimeCalendarOrNull(date, time)

private fun CreateEventInput.endCalendarOrNull(): Calendar? = dateTimeCalendarOrNull(endDate.ifBlank { date }, endTime)

private fun CreateEventInput.deadlineCalendarOrNull(): Calendar? {
    val parts = registrationDeadline.trim().split(Regex("""\s+"""))
    if (parts.isEmpty()) return null
    return dateTimeCalendarOrNull(parts[0], parts.getOrNull(1).orEmpty())
}

private fun dateTimeCalendarOrNull(
    dateValue: String,
    timeValue: String,
): Calendar? {
    if (!isValidCalendarDate(dateValue) || !isValidTime(timeValue)) return null
    val (day, month, year) = dateValue.split(".").map { it.toIntOrNull() ?: return null }
    val hour = timeValue.substringBefore(':').toIntOrNull() ?: return null
    val minute = timeValue.substringAfter(':').toIntOrNull() ?: return null
    return GregorianCalendar(year, month - 1, day, hour, minute)
}

private val DATE_REGEX = Regex("""\d{2}\.\d{2}\.\d{4}""")
private val TIME_REGEX = Regex("""\d{2}:\d{2}""")
private val EMAIL_REGEX = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")
private val TELEGRAM_REGEX = Regex("""^@?[A-Za-z0-9_]{5,32}$""")
private val ADDRESS_MARKERS =
    listOf(
        "г.",
        "город",
        "ул.",
        "улица",
        "проспект",
        "пр-т",
        "шоссе",
        "пер.",
        "наб.",
        "дом",
        "д.",
    )
