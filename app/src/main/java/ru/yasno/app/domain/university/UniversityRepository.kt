package ru.yasno.app.domain.university

interface UniversityRepository {
    suspend fun getUniversities(query: String? = null): Result<List<University>>

    suspend fun createUniversity(name: String): Result<University>
}
