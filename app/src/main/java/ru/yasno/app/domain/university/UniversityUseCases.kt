package ru.yasno.app.domain.university

import javax.inject.Inject

class LoadUniversitiesUseCase
    @Inject
    constructor(
        private val universityRepository: UniversityRepository,
    ) {
        suspend operator fun invoke(query: String? = null): Result<List<University>> = universityRepository.getUniversities(query)
    }

class CreateUniversityUseCase
    @Inject
    constructor(
        private val universityRepository: UniversityRepository,
    ) {
        suspend operator fun invoke(name: String): Result<University> = universityRepository.createUniversity(name)
    }
