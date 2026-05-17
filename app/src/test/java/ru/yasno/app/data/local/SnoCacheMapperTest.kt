package ru.yasno.app.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.domain.sno.Sno

class SnoCacheMapperTest {
    @Test
    fun snoCacheRoundTrip_preservesAvatarUrl() {
        val sno =
            Sno(
                id = "sno-1",
                name = "Science Club",
                description = "Research",
                university = "ITMO",
                headName = "Owner",
                membersCount = 12,
                eventsCount = 3,
                avatarUrl = "https://cdn.example/sno.jpg",
                category = "Информационные технологии",
                tags = listOf("AI", "mobile"),
            )

        val mapped = sno.toEntity().toSno()

        assertThat(mapped.avatarUrl).isEqualTo("https://cdn.example/sno.jpg")
        assertThat(mapped.category).isEqualTo("Информационные технологии")
        assertThat(mapped.tags).containsExactly("AI", "mobile").inOrder()
    }

    @Test
    fun snoCacheRoundTrip_rewritesUploadedAvatarToCurrentServerOrigin() {
        val sno =
            Sno(
                id = "sno-1",
                name = "Science Club",
                description = "",
                university = "",
                headName = "",
                membersCount = 0,
                eventsCount = 0,
                avatarUrl = "http://localhost:8080/uploads/images/sno.jpg",
            )

        val entity = sno.toEntity()
        val mapped = entity.toSno()

        assertThat(entity.avatarUrl).isEqualTo("/uploads/images/sno.jpg")
        assertThat(mapped.avatarUrl).isEqualTo(ServerAssetUrlResolver().toDisplayUrl("/uploads/images/sno.jpg"))
    }
}
