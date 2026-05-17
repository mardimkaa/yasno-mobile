package ru.yasno.api.repository

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertFailsWith
import ru.yasno.api.plugins.VersionConflictException

class ExpectedVersionValidationTest {

    @Test
    fun requireExpectedVersion_rejectsMissingVersion() {
        assertFailsWith<VersionConflictException> {
            requireExpectedVersion(
                entityType = "event",
                entityId = "event-1",
                expectedVersion = null,
                actualVersion = 2,
                updatedAt = Instant.EPOCH,
                updatedBy = null,
            )
        }
    }

    @Test
    fun requireExpectedVersion_rejectsStaleVersion() {
        assertFailsWith<VersionConflictException> {
            requireExpectedVersion(
                entityType = "post_comment",
                entityId = "comment-1",
                expectedVersion = 1,
                actualVersion = 2,
                updatedAt = Instant.EPOCH,
                updatedBy = null,
            )
        }
    }

    @Test
    fun requireExpectedVersion_acceptsExactVersion() {
        requireExpectedVersion(
            entityType = "event_responsibilities",
            entityId = "event-1",
            expectedVersion = 2,
            actualVersion = 2,
            updatedAt = Instant.EPOCH,
            updatedBy = null,
        )
    }
}
