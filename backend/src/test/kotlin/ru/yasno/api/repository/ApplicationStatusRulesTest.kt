package ru.yasno.api.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApplicationStatusRulesTest {

    @Test
    fun requireReviewApplicationStatus_acceptsOnlyTerminalReviewStatuses() {
        assertEquals("APPROVED", requireReviewApplicationStatus("approved"))
        assertEquals("REJECTED", requireReviewApplicationStatus(" REJECTED "))

        assertFailsWith<IllegalArgumentException> {
            requireReviewApplicationStatus("PENDING")
        }
        assertFailsWith<IllegalArgumentException> {
            requireReviewApplicationStatus("UNKNOWN")
        }
    }
}
