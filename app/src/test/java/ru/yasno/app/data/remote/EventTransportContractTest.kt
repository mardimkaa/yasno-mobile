package ru.yasno.app.data.remote

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestTokenStorage
import ru.yasno.app.testutil.enqueueJsonFixture

class EventTransportContractTest {
    private lateinit var mockWebServer: MockWebServer
    private lateinit var api: YasnoApi

    @Before
    fun setUp() {
        mockWebServer = MockWebServer().apply { start() }
        api =
            TestApiFactory.createApi(
                baseUrl = mockWebServer.url("/"),
                tokenStorage = TestTokenStorage(accessToken = "access-token"),
            )
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun getEvents_sendsBackendQueryContract() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")

            api.getEvents(
                status = "published",
                category = "conference",
                isOnline = true,
                snoId = "sno-42",
                query = "science",
                page = 2,
                size = 40,
            )

            val request = mockWebServer.takeRequest()
            val url = request.requestUrl
            assertThat(url?.encodedPath).isEqualTo("/api/v1/events")
            assertThat(url?.queryParameter("status")).isEqualTo("published")
            assertThat(url?.queryParameter("category")).isEqualTo("conference")
            assertThat(url?.queryParameter("is_online")).isEqualTo("true")
            assertThat(url?.queryParameter("sno_id")).isEqualTo("sno-42")
            assertThat(url?.queryParameter("q")).isEqualTo("science")
            assertThat(url?.queryParameter("page")).isEqualTo("2")
            assertThat(url?.queryParameter("size")).isEqualTo("40")
        }

    @Test
    fun getEvents_omitsNullableFiltersWhenTheyAreNull() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")

            api.getEvents(
                status = null,
                category = null,
                isOnline = null,
                snoId = null,
                query = null,
                page = 0,
                size = 20,
            )

            val request = mockWebServer.takeRequest()
            val url = request.requestUrl
            assertThat(url?.encodedPath).isEqualTo("/api/v1/events")
            assertThat(url?.queryParameter("status")).isNull()
            assertThat(url?.queryParameter("category")).isNull()
            assertThat(url?.queryParameter("is_online")).isNull()
            assertThat(url?.queryParameter("sno_id")).isNull()
            assertThat(url?.queryParameter("q")).isNull()
            assertThat(url?.queryParameter("page")).isEqualTo("0")
            assertThat(url?.queryParameter("size")).isEqualTo("20")
        }

    @Test
    fun getRecommendedEvents_sendsRecommendationsQueryContract() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")

            api.getRecommendedEvents(page = 3, size = 30)

            val request = mockWebServer.takeRequest()
            val url = request.requestUrl
            assertThat(url?.encodedPath).isEqualTo("/api/v1/events/recommendations")
            assertThat(url?.queryParameter("page")).isEqualTo("3")
            assertThat(url?.queryParameter("size")).isEqualTo("30")
        }
}
