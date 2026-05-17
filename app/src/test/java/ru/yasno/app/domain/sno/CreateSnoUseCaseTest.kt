package ru.yasno.app.domain.sno

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Test

class CreateSnoUseCaseTest {
    @Test
    fun createSno_normalizesCategoryAndTagsBeforeRepositoryCall() =
        runTest {
            val repository = mockk<SnoRepository>()
            val capturedSno = slot<Sno>()
            coEvery { repository.checkSnoExists(any()) } returns false
            coEvery { repository.createSno(capture(capturedSno)) } answers {
                Result.success(capturedSno.captured.copy(id = "sno-created"))
            }

            val result =
                CreateSnoUseCase(repository)(
                    CreateSnoInput(
                        name = " Новое СНО ",
                        universityId = " university-1 ",
                        description = " Описание ",
                        category = " Информационные технологии ",
                        tagsInput = " AI, mobile, , AI, data ",
                    ),
                )

            assertThat(result).isInstanceOf(CreateSnoResult.Success::class.java)
            assertThat(capturedSno.captured.category).isEqualTo("Информационные технологии")
            assertThat(capturedSno.captured.tags).containsExactly("AI", "mobile", "data").inOrder()
        }
}
