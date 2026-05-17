package ru.yasno.app.data.events

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.io.File

class MediaAttachmentProcessorTest {
    @Test
    fun sanitizeAsciiFileName_normalizesUnsafeCharacters() {
        assertThat(sanitizeAsciiFileName("фото profile 01!!.jpg".substringBeforeLast('.')))
            .isEqualTo("profile_01")
    }

    @Test
    fun calculateTargetDimensions_scalesLargestSideOnly() {
        val (width, height) =
            calculateTargetDimensions(
                width = 4096,
                height = 3072,
                maxDimension = 2048,
            )

        assertThat(width).isEqualTo(2048)
        assertThat(height).isEqualTo(1536)
    }

    @Test
    fun calculateInSampleSize_returnsPowerOfTwoFactor() {
        val sampleSize =
            calculateInSampleSize(
                width = 6000,
                height = 4000,
                maxDimension = 2048,
            )

        assertThat(sampleSize).isEqualTo(4)
    }

    @Test
    fun calculateCenterCropWindow_returnsSquareAvatarCrop() {
        val crop = calculateCenterCropWindow(width = 1080, height = 2400, targetAspectRatio = 1f)

        assertThat(crop).isEqualTo(CropWindow(x = 0, y = 660, width = 1080, height = 1080))
    }

    @Test
    fun calculateCenterCropWindow_returnsEventCoverCrop() {
        val crop = calculateCenterCropWindow(width = 1080, height = 2400, targetAspectRatio = 16f / 9f)

        assertThat(crop).isEqualTo(CropWindow(x = 0, y = 896, width = 1080, height = 608))
    }

    @Test
    fun uploadPresets_matchExpectedAutomaticProcessingRules() {
        assertThat(ImageProcessingPreset.ProfileAvatar.maxDimensionPx).isEqualTo(1024)
        assertThat(ImageProcessingPreset.ProfileAvatar.targetAspectRatio).isEqualTo(1f)
        assertThat(ImageProcessingPreset.EventCover.maxDimensionPx).isEqualTo(1600)
        assertThat(ImageProcessingPreset.EventCover.targetAspectRatio).isEqualTo(16f / 9f)
        assertThat(ImageProcessingPreset.Media.targetAspectRatio).isNull()
    }

    @Test
    fun qualitySequence_reachesMinimumQualityWithoutDroppingBelowIt() {
        assertThat(qualitySequence(initialQuality = 90, minQuality = 58, qualityStep = 8))
            .containsExactly(90, 82, 74, 66, 58)
            .inOrder()
    }

    @Test
    fun sniffImageFormat_detectsGifBeforeExtensionFallback() {
        val header = "GIF89a".toByteArray() + ByteArray(26)

        assertThat(sniffImageFormat(header)).isEqualTo(ImageFileFormat.Gif)
    }

    @Test
    fun requireReadableImageFile_rejectsEmptyFileWithoutSizeLimitMessage() {
        val file = File.createTempFile("empty-image", ".jpg").apply { writeBytes(ByteArray(0)) }
        try {
            val error =
                runCatching {
                    file.requireReadableImageFile()
                }.exceptionOrNull()

            assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
            assertThat(error?.message).isEqualTo("Файл изображения пуст или не удалось его прочитать")
            assertWithMessage("empty files must not be reported as 10 MB limit failures")
                .that(error?.message)
                .doesNotContain("10 МБ")
        } finally {
            file.delete()
        }
    }

    @Test
    fun requireReadableImageFile_returnsNonZeroSize() {
        val file = File.createTempFile("small-image", ".jpg").apply { writeText("bytes") }
        try {
            assertThat(file.requireReadableImageFile()).isEqualTo(5L)
        } finally {
            file.delete()
        }
    }
}
