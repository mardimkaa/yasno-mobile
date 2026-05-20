package ru.yasno.app.data.remote

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ServerAssetUrlResolverTest {
    private val resolver = ServerAssetUrlResolver("http://192.168.0.236:8081/")

    @Test
    fun toDisplayUrl_rewritesUploadHostsToCurrentApiOrigin() {
        assertThat(resolver.toDisplayUrl("/uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("/api/v1/uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("//uploads//images//a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("http://localhost:8080/uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("http://127.0.0.1:8080/uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("http://10.0.2.2:8080/uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
        assertThat(resolver.toDisplayUrl("http://192.168.1.35:8080/uploads/images/a.jpg"))
            .isEqualTo("http://192.168.0.236:8081/uploads/images/a.jpg")
    }

    @Test
    fun toPortableUploadReference_stripsHostFromUploadedImages() {
        assertThat(resolver.toPortableUploadReference("http://localhost:8080/uploads/images/a.webp"))
            .isEqualTo("/uploads/images/a.webp")
        assertThat(resolver.toPortableUploadReference("/uploads/images/a.webp"))
            .isEqualTo("/uploads/images/a.webp")
        assertThat(resolver.toPortableUploadReference("uploads/images/a.webp"))
            .isEqualTo("/uploads/images/a.webp")
        assertThat(resolver.toPortableUploadReference("https://api.yasno.ru/api/v1/uploads/images/a.webp"))
            .isEqualTo("/uploads/images/a.webp")
        assertThat(resolver.toPortableUploadReference("https://cdn.example/assets/a.webp"))
            .isEqualTo("https://cdn.example/assets/a.webp")
    }
}
