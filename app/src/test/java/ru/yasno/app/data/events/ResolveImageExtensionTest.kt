package ru.yasno.app.data.events

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Tests for [resolveImageExtension].
 *
 * Three-tier resolution:
 *   1. MimeTypeMap: ContentResolver.getType → MimeTypeMap.getExtensionFromMimeType
 *   2. Subtype direct: "image/heic" → "heic"  ← the fix for HTTP 400 on HEIC uploads
 *   3. URI path segment: last path component after '.'
 *   4. Default: "jpg"
 */
class ResolveImageExtensionTest {
    private lateinit var resolver: ContentResolver
    private lateinit var uri: Uri
    private lateinit var mimeTypeMap: MimeTypeMap

    @Before
    fun setUp() {
        resolver = mockk()
        uri = mockk()
        mimeTypeMap = mockk(relaxed = true)
        mockkStatic(MimeTypeMap::class)
        every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // ── Tier 1: MimeTypeMap resolves correctly ──────────────────────────────

    @Test
    fun `jpeg via MimeTypeMap returns jpg`() {
        every { resolver.getType(uri) } returns "image/jpeg"
        every { mimeTypeMap.getExtensionFromMimeType("image/jpeg") } returns "jpg"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    @Test
    fun `png via MimeTypeMap returns png`() {
        every { resolver.getType(uri) } returns "image/png"
        every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("png")
    }

    @Test
    fun `webp via MimeTypeMap returns webp`() {
        every { resolver.getType(uri) } returns "image/webp"
        every { mimeTypeMap.getExtensionFromMimeType("image/webp") } returns "webp"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("webp")
    }

    @Test
    fun `gif via MimeTypeMap returns gif`() {
        every { resolver.getType(uri) } returns "image/gif"
        every { mimeTypeMap.getExtensionFromMimeType("image/gif") } returns "gif"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("gif")
    }

    @Test
    fun `uppercase MIME type is normalised before lookup`() {
        every { resolver.getType(uri) } returns "IMAGE/JPEG"
        every { mimeTypeMap.getExtensionFromMimeType("image/jpeg") } returns "jpg"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    // ── Tier 2: HEIC / HEIF via subtype fallback (the HTTP-400 fix) ────────

    @Test
    fun `heic when MimeTypeMap returns null falls back to subtype`() {
        every { resolver.getType(uri) } returns "image/heic"
        every { mimeTypeMap.getExtensionFromMimeType("image/heic") } returns null

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("heic")
    }

    @Test
    fun `heif when MimeTypeMap returns null falls back to subtype`() {
        every { resolver.getType(uri) } returns "image/heif"
        every { mimeTypeMap.getExtensionFromMimeType("image/heif") } returns null

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("heif")
    }

    @Test
    fun `heic when MimeTypeMap returns heif uses the MimeTypeMap result`() {
        // Some devices: MimeTypeMap maps heic → heif; we accept either.
        every { resolver.getType(uri) } returns "image/heic"
        every { mimeTypeMap.getExtensionFromMimeType("image/heic") } returns "heif"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("heif")
    }

    @Test
    fun `heic subtype fallback never returns jpg`() {
        every { resolver.getType(uri) } returns "image/heic"
        every { mimeTypeMap.getExtensionFromMimeType("image/heic") } returns null

        val result = resolver.resolveImageExtension(uri)

        assertThat(result).isNotEqualTo("jpg")
    }

    @Test
    fun `heic result is in supported upload extensions`() {
        every { resolver.getType(uri) } returns "image/heic"
        every { mimeTypeMap.getExtensionFromMimeType("image/heic") } returns null

        val result = resolver.resolveImageExtension(uri)

        assertThat(result).isIn(supportedUploadImageExtensions)
    }

    // ── Tier 3: MIME type null → URI path segment fallback ─────────────────

    @Test
    fun `null ContentResolver type with jpg in URI path returns jpg`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns "uuid_photo.jpg"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    @Test
    fun `null ContentResolver type with png in URI path returns png`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns "photo.png"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("png")
    }

    @Test
    fun `null ContentResolver type with heic in URI path returns heic`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns "IMG_0001.heic"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("heic")
    }

    @Test
    fun `null ContentResolver type with uppercase extension in URI path is normalised`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns "photo.JPG"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    // ── Tier 4: all detection fails → default "jpg" ─────────────────────────

    @Test
    fun `null ContentResolver type and no extension in URI path returns default jpg`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns "content_12345"

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    @Test
    fun `null ContentResolver type and null URI segment returns default jpg`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns null

        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    @Test
    fun `unsupported subtype with no URI extension returns default jpg`() {
        every { resolver.getType(uri) } returns "image/jfif"
        every { mimeTypeMap.getExtensionFromMimeType("image/jfif") } returns null
        every { uri.lastPathSegment } returns "photo"

        // "jfif" not in supportedUploadImageExtensions → falls through to default
        assertThat(resolver.resolveImageExtension(uri)).isEqualTo("jpg")
    }

    // ── Result is always in the supported set ───────────────────────────────

    @Test
    fun `result for jpeg is always in supportedUploadImageExtensions`() {
        every { resolver.getType(uri) } returns "image/jpeg"
        every { mimeTypeMap.getExtensionFromMimeType("image/jpeg") } returns "jpg"

        assertThat(resolver.resolveImageExtension(uri)).isIn(supportedUploadImageExtensions)
    }

    @Test
    fun `default result jpg is in supportedUploadImageExtensions`() {
        every { resolver.getType(uri) } returns null
        every { uri.lastPathSegment } returns null

        assertThat(resolver.resolveImageExtension(uri)).isIn(supportedUploadImageExtensions)
    }
}
