package ru.yasno.app.domain.events

import javax.inject.Inject

class UploadEventImageUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(localUri: String): Result<String> = eventsRepository.uploadEventBanner(localUri)
    }
