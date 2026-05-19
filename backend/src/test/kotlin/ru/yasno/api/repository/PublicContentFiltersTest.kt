package ru.yasno.api.repository

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PublicContentFiltersTest {

    @Test
    fun isPublicFeedItemType_allowsOnlyCreatedContentCards() {
        val publicTypes = listOf("POST_CREATED", "EVENT_CREATED")
        val serviceTypes = listOf(
            "POST_UPDATED",
            "POST_DELETED",
            "POST_HIDDEN",
            "POST_RESTORED",
            "EVENT_UPDATED",
            "EVENT_RESPONSIBLES_CHANGED",
            "EVENT_HIDDEN",
            "EVENT_RESTORED",
        )

        publicTypes.forEach { type -> assertTrue(isPublicFeedItemType(type), type) }
        serviceTypes.forEach { type -> assertFalse(isPublicFeedItemType(type), type) }
    }

    @Test
    fun isPublicWallItemType_allowsOnlyPostAndEventContent() {
        val publicTypes = listOf("POST", "EVENT")
        val serviceTypes = listOf(
            "ACTIVITY",
            "POST_UPDATED",
            "POST_DELETED",
            "POST_HIDDEN",
            "POST_RESTORED",
            "EVENT_UPDATED",
            "EVENT_RESPONSIBLES_CHANGED",
            "EVENT_HIDDEN",
            "EVENT_RESTORED",
        )

        publicTypes.forEach { type -> assertTrue(isPublicWallItemType(type), type) }
        serviceTypes.forEach { type -> assertFalse(isPublicWallItemType(type), type) }
    }

    @Test
    fun isCatalogEventApprovalVisible_hidesOnlyRejectedEvents() {
        assertTrue(isCatalogEventApprovalVisible("APPROVED"))
        assertTrue(isCatalogEventApprovalVisible("PENDING"))
        assertFalse(isCatalogEventApprovalVisible("REJECTED"))
    }
}
