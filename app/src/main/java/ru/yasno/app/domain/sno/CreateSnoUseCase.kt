package ru.yasno.app.domain.sno

import javax.inject.Inject

data class CreateSnoInput(
    val name: String,
    val universityId: String,
    val description: String,
    val category: String,
    val tagsInput: String,
    /**
     * Server URL returned by the upload pipeline ([SmartImageUploader] →
     * `POST /api/v1/uploads/images`), or empty if the user did not pick a logo. The
     * use-case forwards the value as-is; the repository decides whether to send it.
     */
    val avatarUrl: String = "",
)

data class CreateSnoValidationErrors(
    val nameError: String? = null,
    val universityError: String? = null,
)

sealed interface CreateSnoResult {
    data class Success(val sno: Sno) : CreateSnoResult

    data class ValidationFailed(val errors: CreateSnoValidationErrors) : CreateSnoResult

    data object DuplicateExists : CreateSnoResult

    data class Failure(val message: String) : CreateSnoResult
}

class CheckSnoNameAvailabilityUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(name: String): Boolean {
            val normalizedName = name.trim()
            if (normalizedName.length < 3) {
                return false
            }
            return snoRepository.checkSnoExists(normalizedName)
        }
    }

class CreateSnoUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(input: CreateSnoInput): CreateSnoResult {
            val validationErrors = validate(input)
            if (validationErrors != null) {
                return CreateSnoResult.ValidationFailed(validationErrors)
            }

            if (snoRepository.checkSnoExists(input.name.trim())) {
                return CreateSnoResult.DuplicateExists
            }

            val sno =
                Sno(
                    id = "",
                    name = input.name.trim(),
                    description = input.description.trim(),
                    university = input.universityId.trim(),
                    headName = "",
                    membersCount = 1,
                    eventsCount = 0,
                    category = normalizeSnoCategoryInput(input.category),
                    tags = normalizeSnoTagsInput(input.tagsInput),
                    avatarUrl = input.avatarUrl.trim(),
                )

            return snoRepository.createSno(sno).fold(
                onSuccess = { CreateSnoResult.Success(it) },
                onFailure = { error ->
                    CreateSnoResult.Failure(error.message ?: "Ошибка создания")
                },
            )
        }

        private fun validate(input: CreateSnoInput): CreateSnoValidationErrors? {
            var hasErrors = false

            val nameError =
                when {
                    input.name.isBlank() -> {
                        hasErrors = true
                        "Введите название сообщества"
                    }
                    input.name.trim().length < 3 -> {
                        hasErrors = true
                        "Название должно быть не менее 3 символов"
                    }
                    else -> null
                }

            val universityError =
                if (input.universityId.isBlank()) {
                    hasErrors = true
                    "Укажите университет"
                } else {
                    null
                }

            if (!hasErrors) {
                return null
            }

            return CreateSnoValidationErrors(
                nameError = nameError,
                universityError = universityError,
            )
        }
    }

internal fun normalizeSnoCategoryInput(category: String): String = category.trim()

internal fun normalizeSnoTagsInput(tagsInput: String): List<String> =
    tagsInput.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
