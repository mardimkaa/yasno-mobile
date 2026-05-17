package ru.yasno.api.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class EventCategoryTest {

    @Test
    fun canonicalEventCategoryOrNull_mapsLegacyLabels() {
        assertEquals("conference", canonicalEventCategoryOrNull("Конференция"))
        assertEquals("webinar", canonicalEventCategoryOrNull("Вебинар"))
        assertEquals("round_table", canonicalEventCategoryOrNull("Круглый стол"))
        assertEquals("workshop", canonicalEventCategoryOrNull("Мастер-класс"))
    }

    @Test
    fun requireCanonicalEventCategory_acceptsCodesAndBlank() {
        assertEquals("conference", requireCanonicalEventCategory("conference"))
        assertEquals("round_table", requireCanonicalEventCategory("round-table"))
        assertNull(requireCanonicalEventCategory(null))
        assertNull(requireCanonicalEventCategory(" "))
    }

    @Test
    fun requireCanonicalEventCategory_rejectsUnknownValues() {
        assertFailsWith<IllegalArgumentException> {
            requireCanonicalEventCategory("meetup")
        }
    }
}
