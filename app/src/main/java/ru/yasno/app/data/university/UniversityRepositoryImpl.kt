package ru.yasno.app.data.university

import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.remote.CreateUniversityRequest
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toUniversity
import ru.yasno.app.domain.university.University
import ru.yasno.app.domain.university.UniversityCatalog
import ru.yasno.app.domain.university.UniversityRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UniversityRepositoryImpl
    @Inject
    constructor(
        private val api: YasnoApi,
    ) : UniversityRepository {
        override suspend fun getUniversities(query: String?): Result<List<University>> =
            runCatching {
                val normalizedQuery = query?.trim()?.takeIf { it.isNotBlank() }
                val remote =
                    api.getUniversities(query = normalizedQuery)
                        .map { it.toUniversity() }
                (UniversityCatalog.initialUniversities + remote)
                    .distinctBy { it.id }
                    .filter { university ->
                        normalizedQuery == null ||
                            university.fullName.contains(normalizedQuery, ignoreCase = true) ||
                            university.shortName.contains(normalizedQuery, ignoreCase = true) ||
                            university.city.contains(normalizedQuery, ignoreCase = true)
                    }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = {
                    val normalizedQuery = query?.trim()?.takeIf { value -> value.isNotBlank() }
                    val fallback =
                        UniversityCatalog.initialUniversities.filter { university ->
                            normalizedQuery == null ||
                                university.fullName.contains(normalizedQuery, ignoreCase = true) ||
                                university.shortName.contains(normalizedQuery, ignoreCase = true) ||
                                university.city.contains(normalizedQuery, ignoreCase = true)
                        }
                    if (fallback.isNotEmpty()) {
                        Result.success(fallback)
                    } else {
                        Result.failure(it.toReadableRepositoryError())
                    }
                },
            )

        override suspend fun createUniversity(name: String): Result<University> =
            runCatching {
                api.createUniversity(CreateUniversityRequest(name = name.trim()))
                    .toUniversity()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )
    }
