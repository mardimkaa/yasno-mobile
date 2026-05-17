package ru.yasno.api.repository

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.CreateUniversityRequest
import ru.yasno.api.model.Universities
import ru.yasno.api.model.UniversityDto
import java.time.Instant
import java.util.UUID

data class CreateUniversityOutcome(
    val university: UniversityDto,
    val created: Boolean,
)

object UniversityRepository {

    fun findAll(query: String? = null): List<UniversityDto> = transaction {
        val normalizedQuery = query?.trim()?.takeIf { it.isNotBlank() }?.lowercase()
        val selection = if (normalizedQuery == null) {
            Universities.selectAll()
        } else {
            Universities.selectAll()
                .where { Universities.name.lowerCase() like "%$normalizedQuery%" }
        }

        selection
            .orderBy(Universities.name, SortOrder.ASC)
            .map { it.toUniversityDto() }
    }

    fun findById(id: String): UniversityDto? = transaction {
        findByIdInternal(id)
    }

    fun ensurePopularSeeded() {
        POPULAR_UNIVERSITIES.forEach { university ->
            findOrCreate(CreateUniversityRequest(name = university.name, city = university.city))
        }
    }

    fun findOrCreate(request: CreateUniversityRequest): CreateUniversityOutcome = transaction {
        val name = normalizeUniversityName(request.name)
        require(name.length >= MIN_UNIVERSITY_NAME_LENGTH) { "University name must be at least 2 characters" }

        val existing = findByNormalizedNameInternal(name)
        if (existing != null) {
            return@transaction CreateUniversityOutcome(existing, created = false)
        }

        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        Universities.insert {
            it[Universities.id] = id
            it[Universities.name] = name
            it[city] = request.city?.trim()?.takeIf { value -> value.isNotBlank() }
            it[status] = "ACTIVE"
            it[createdAt] = now
        }

        CreateUniversityOutcome(
            university = findByIdInternal(id)!!,
            created = true,
        )
    }

    private fun findByIdInternal(id: String): UniversityDto? =
        Universities.selectAll()
            .where { Universities.id eq id }
            .singleOrNull()
            ?.toUniversityDto()

    private fun findByNormalizedNameInternal(name: String): UniversityDto? =
        Universities.selectAll()
            .where { Universities.name.lowerCase() eq name.lowercase() }
            .singleOrNull()
            ?.toUniversityDto()

    private fun normalizeUniversityName(raw: String): String =
        raw.trim().replace(WHITESPACE_REGEX, " ")

    private fun org.jetbrains.exposed.sql.ResultRow.toUniversityDto(): UniversityDto = UniversityDto(
        id = this[Universities.id],
        name = this[Universities.name],
        city = this[Universities.city],
        status = this[Universities.status],
        createdAt = this[Universities.createdAt].toString(),
    )

    private const val MIN_UNIVERSITY_NAME_LENGTH = 2
    private val WHITESPACE_REGEX = Regex("\\s+")

    private data class PopularUniversity(val name: String, val city: String)

    private val POPULAR_UNIVERSITIES = listOf(
        PopularUniversity("Московский государственный университет имени М. В. Ломоносова", "Москва"),
        PopularUniversity("Московский Политехнический университет", "Москва"),
        PopularUniversity("Национальный исследовательский университет «Высшая школа экономики»", "Москва"),
        PopularUniversity("Московский физико-технический институт", "Москва"),
        PopularUniversity("Национальный исследовательский ядерный университет «МИФИ»", "Москва"),
        PopularUniversity("Московский государственный технический университет имени Н. Э. Баумана", "Москва"),
        PopularUniversity("Российский университет дружбы народов имени Патриса Лумумбы", "Москва"),
        PopularUniversity("Российский государственный социальный университет", "Москва"),
        PopularUniversity("Российская академия народного хозяйства и государственной службы при Президенте РФ", "Москва"),
        PopularUniversity("Финансовый университет при Правительстве Российской Федерации", "Москва"),
        PopularUniversity("Санкт-Петербургский государственный университет", "Санкт-Петербург"),
        PopularUniversity("Университет ИТМО", "Санкт-Петербург"),
        PopularUniversity("Новосибирский государственный университет", "Новосибирск"),
        PopularUniversity("Казанский федеральный университет", "Казань"),
        PopularUniversity("Уральский федеральный университет имени первого Президента России Б. Н. Ельцина", "Екатеринбург"),
    )
}
