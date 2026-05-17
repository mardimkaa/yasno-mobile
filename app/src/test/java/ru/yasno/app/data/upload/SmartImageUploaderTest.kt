package ru.yasno.app.data.upload

import com.google.common.truth.Truth.assertThat
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.yasno.app.data.local.UploadedImageCacheEntity
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestTokenStorage

class SmartImageUploaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun upload_ignoresStaleLocalCacheAfterServer404AndPerformsFullUpload() =
        runTest {
            val sha = "a".repeat(64)
            val preparedFile = temporaryFolder.newFile("avatar.jpg").apply { writeText("image-bytes") }
            val preparedSize = preparedFile.length()
            val compressor =
                mockk<ClientImageCompressor> {
                    coEvery {
                        compress(
                            localUri = "content://avatar",
                            scope = UploadScope.ProfileAvatar,
                        )
                    } returns
                        ImageCompressionResult(
                            file = preparedFile,
                            finalMimeType = "image/jpeg",
                            originalSizeBytes = preparedSize * 4,
                            compressedSizeBytes = preparedSize,
                            width = 64,
                            height = 64,
                            sha256 = sha,
                        )
                }
            val cache =
                mockk<UploadCacheRepository> {
                    coEvery { find(sha) } returns
                        UploadedImageCacheEntity(
                            sha256 = sha,
                            url = "/uploads/images/stale.jpg",
                            mimeType = "image/jpeg",
                            sizeBytes = 10L,
                            width = 64,
                            height = 64,
                            lastUsedAt = 1L,
                        )
                    coEvery {
                        save(
                            sha256 = sha,
                            url = "/uploads/images/fresh.jpg",
                            mimeType = "image/jpeg",
                            sizeBytes = preparedSize,
                            width = 64,
                            height = 64,
                        )
                    } just Runs
                }
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """
                        {
                          "image_url": "/uploads/images/fresh.jpg",
                          "sha256": "$sha",
                          "mime_type": "image/jpeg",
                          "size_bytes": $preparedSize,
                          "width": 64,
                          "height": 64,
                          "deduplicated": false
                        }
                        """.trimIndent(),
                    ),
            )
            val uploader =
                SmartImageUploader(
                    api = TestApiFactory.createApi(server.url("/"), TestTokenStorage(accessToken = "token")),
                    compressor = compressor,
                    cache = cache,
                )

            val result = uploader.upload("content://avatar", UploadScope.ProfileAvatar)

            assertThat(result.url).isEqualTo("/uploads/images/fresh.jpg")
            assertThat(result.deduplicatedLocally).isFalse()
            assertThat(result.originalSizeBytes).isEqualTo(preparedSize * 4)
            val probeRequest = server.takeRequest()
            assertThat(probeRequest.method).isEqualTo("GET")
            assertThat(probeRequest.path).isEqualTo("/api/v1/uploads/images/$sha")
            val uploadRequest = server.takeRequest()
            assertThat(uploadRequest.method).isEqualTo("POST")
            assertThat(uploadRequest.path).isEqualTo("/api/v1/uploads/images")
            val body = uploadRequest.body.readUtf8()
            assertThat(body).contains("name=\"file\"")
            assertThat(body).contains("name=\"sha256\"")
            coVerify(exactly = 1) {
                cache.save(
                    sha256 = sha,
                    url = "/uploads/images/fresh.jpg",
                    mimeType = "image/jpeg",
                    sizeBytes = preparedSize,
                    width = 64,
                    height = 64,
                )
            }
        }

    @Test
    fun upload_serverProbeHitSkipsMultipartAndReturnsCachedUrl() =
        runTest {
            val sha = "b".repeat(64)
            val preparedFile = temporaryFolder.newFile("avatar2.jpg").apply { writeText("image-bytes") }
            val preparedSize = preparedFile.length()
            val compressor =
                mockk<ClientImageCompressor> {
                    coEvery {
                        compress(
                            localUri = "content://avatar2",
                            scope = UploadScope.ProfileAvatar,
                        )
                    } returns
                        ImageCompressionResult(
                            file = preparedFile,
                            finalMimeType = "image/jpeg",
                            originalSizeBytes = preparedSize,
                            compressedSizeBytes = preparedSize,
                            width = 64,
                            height = 64,
                            sha256 = sha,
                        )
                }
            val cache =
                mockk<UploadCacheRepository> {
                    coEvery { find(sha) } returns null
                    coEvery {
                        save(
                            sha256 = sha,
                            url = "/uploads/images/existing.jpg",
                            mimeType = "image/jpeg",
                            sizeBytes = preparedSize,
                            width = 64,
                            height = 64,
                        )
                    } just Runs
                }
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """
                        {
                          "image_url": "/uploads/images/existing.jpg",
                          "sha256": "$sha",
                          "mime_type": "image/jpeg",
                          "size_bytes": $preparedSize,
                          "width": 64,
                          "height": 64,
                          "deduplicated": true
                        }
                        """.trimIndent(),
                    ),
            )
            val uploader =
                SmartImageUploader(
                    api = TestApiFactory.createApi(server.url("/"), TestTokenStorage(accessToken = "token")),
                    compressor = compressor,
                    cache = cache,
                )

            val result = uploader.upload("content://avatar2", UploadScope.ProfileAvatar)

            assertThat(result.url).isEqualTo("/uploads/images/existing.jpg")
            assertThat(result.deduplicatedRemotely).isTrue()
            // Only the probe request hit the server — no multipart upload was performed.
            val probe = server.takeRequest()
            assertThat(probe.method).isEqualTo("GET")
            assertThat(server.requestCount).isEqualTo(1)
        }
}
