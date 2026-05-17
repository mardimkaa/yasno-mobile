package ru.yasno.app.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventStatus

class EventCacheMapperTest {
    @Test
    fun eventCacheRoundTrip_rewritesUploadedBannerToCurrentServerOrigin() {
        val event =
            Event(
                id = "event-1",
                title = "Event",
                description = "",
                date = "12.06.2026",
                time = "10:00",
                location = "Hall",
                isOnline = false,
                organizerName = "Owner",
                snoName = "SNO",
                category = "conference",
                status = EventStatus.CANCELLED,
                bannerUrl = "http://localhost:8080/uploads/images/banner.jpg",
            )

        val entity = event.toEntity()
        val mapped = entity.toEvent()

        assertThat(entity.bannerUrl).isEqualTo("/uploads/images/banner.jpg")
        assertThat(entity.status).isEqualTo(EventStatus.CANCELLED.name)
        assertThat(mapped.bannerUrl).isEqualTo(ServerAssetUrlResolver().toDisplayUrl("/uploads/images/banner.jpg"))
        assertThat(mapped.status).isEqualTo(EventStatus.CANCELLED)
    }

    @Test
    fun eventCacheMapper_readsLegacyLocalizedStatusValues() {
        val entity =
            EventCacheEntity(
                id = "event-1",
                title = "Event",
                description = "",
                date = "12.06.2026",
                time = "10:00",
                location = "Hall",
                isOnline = false,
                organizerName = "Owner",
                snoName = "SNO",
                category = "conference",
                status = "Отменено",
            )

        val mapped = entity.toEvent()

        assertThat(mapped.status).isEqualTo(EventStatus.CANCELLED)
    }
}
