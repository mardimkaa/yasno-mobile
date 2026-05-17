package ru.yasno.app.data.sno

import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.data.local.SnoCacheDao
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.shared.UserRelationsSyncSupport
import java.io.IOException

class SnoRepositoryImplTest {
    @Test
    fun getSno_callsApiWhenNetworkAvailable() =
        runTest {
            val cacheDao = mockk<SnoCacheDao>(relaxed = true)
            val api = mockk<YasnoApi>(relaxed = true)
            val sessionStateStore = mockk<SessionStateStore>(relaxed = true)
            val syncSupport = mockk<UserRelationsSyncSupport>(relaxed = true)
            val authRepository = mockk<AuthRepository>(relaxed = true)

            val repository =
                SnoRepositoryImpl(
                    snoCacheDao = cacheDao,
                    api = api,
                    sessionStateStore = sessionStateStore,
                    userRelationsSyncSupport = syncSupport,
                    authRepository = authRepository,
                )

            try {
                repository.getSno("sno-1")
            } catch (_: Exception) {
                // Expected since we're not mocking the mapper
            }

            // Verify API is called
            coVerify { api.getSno("sno-1") }
        }

    @Test
    fun getSno_triesCacheFallbackOnNetworkError() =
        runTest {
            val cacheDao = mockk<SnoCacheDao>(relaxed = true)
            val api = mockk<YasnoApi>()
            val sessionStateStore = mockk<SessionStateStore>(relaxed = true)
            val syncSupport = mockk<UserRelationsSyncSupport>(relaxed = true)
            val authRepository = mockk<AuthRepository>(relaxed = true)

            // Simulate network error
            io.mockk.coEvery { api.getSno("sno-1") } throws IOException("Network error")
            // Simulate empty cache
            io.mockk.coEvery { cacheDao.getById("sno-1") } returns null

            val repository =
                SnoRepositoryImpl(
                    snoCacheDao = cacheDao,
                    api = api,
                    sessionStateStore = sessionStateStore,
                    userRelationsSyncSupport = syncSupport,
                    authRepository = authRepository,
                )

            val result = repository.getSno("sno-1")

            // Should fail because no cache and network error
            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).contains("связаться с сервером")
            coVerify { api.getSno("sno-1") }
            coVerify { cacheDao.getById("sno-1") }
        }
}
