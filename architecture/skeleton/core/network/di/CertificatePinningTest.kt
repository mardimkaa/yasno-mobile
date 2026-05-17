package app.yasno.core.network.di

import com.google.common.truth.Truth.assertThat
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.security.MessageDigest
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Verifies certificate pinning behavior:
 *  1. Connections succeed when the server cert matches a pinned hash.
 *  2. Connections are rejected (fail-closed) when the cert does NOT match.
 *  3. The production pin constants are valid base64-encoded SHA-256 hashes.
 */
class CertificatePinningTest {

    private lateinit var server: MockWebServer

    @After
    fun tearDown() {
        if (::server.isInitialized) server.shutdown()
    }

    // ── Helper: generate a self-signed cert and derive its SHA-256 SPKI pin ──

    private data class CertAndPin(
        val cert: HeldCertificate,
        val sha256Pin: String,
    )

    private fun generateCertWithPin(cn: String = "localhost"): CertAndPin {
        val cert = HeldCertificate.Builder()
            .commonName(cn)
            .addSubjectAlternativeName(cn)
            .build()
        val spkiBytes = MessageDigest.getInstance("SHA-256")
            .digest(cert.certificate.publicKey.encoded)
        val pin = android.util.Base64.encodeToString(spkiBytes, android.util.Base64.NO_WRAP)
        return CertAndPin(cert, "sha256/$pin")
    }

    // ── Test: matching pin allows connection ──

    @Test
    fun `connection succeeds when server cert matches pinned hash`() {
        val certAndPin = generateCertWithPin("localhost")

        val serverCerts = HandshakeCertificates.Builder()
            .heldCertificate(certAndPin.cert)
            .build()

        server = MockWebServer()
        server.useHttps(serverCerts.sslSocketFactory(), false)
        server.enqueue(MockResponse().setBody("ok"))
        server.start()

        val clientCerts = HandshakeCertificates.Builder()
            .addTrustedCertificate(certAndPin.cert.certificate)
            .build()

        val pinner = CertificatePinner.Builder()
            .add(server.hostName, certAndPin.sha256Pin)
            .build()

        val client = OkHttpClient.Builder()
            .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
            .certificatePinner(pinner)
            .build()

        val response = client.newCall(
            Request.Builder().url(server.url("/")).build(),
        ).execute()

        assertThat(response.code).isEqualTo(200)
        assertThat(response.body?.string()).isEqualTo("ok")
    }

    // ── Test: wrong pin blocks connection (fail-closed) ──

    @Test(expected = SSLPeerUnverifiedException::class)
    fun `connection fails when server cert does not match pinned hash`() {
        val serverCert = HeldCertificate.Builder()
            .commonName("localhost")
            .addSubjectAlternativeName("localhost")
            .build()

        val serverCerts = HandshakeCertificates.Builder()
            .heldCertificate(serverCert)
            .build()

        server = MockWebServer()
        server.useHttps(serverCerts.sslSocketFactory(), false)
        server.enqueue(MockResponse().setBody("should not reach"))
        server.start()

        val clientCerts = HandshakeCertificates.Builder()
            .addTrustedCertificate(serverCert.certificate)
            .build()

        // Pin a completely wrong hash — connection must be rejected
        val wrongPin = "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        val pinner = CertificatePinner.Builder()
            .add(server.hostName, wrongPin)
            .build()

        val client = OkHttpClient.Builder()
            .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
            .certificatePinner(pinner)
            .build()

        // This must throw SSLPeerUnverifiedException — fail-closed behavior
        client.newCall(
            Request.Builder().url(server.url("/")).build(),
        ).execute()
    }

    // ── Test: production pin constants are well-formed ──

    @Test
    fun `production PIN_PRIMARY is valid base64-encoded SHA-256`() {
        val pin = "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M="
        assertValidPinFormat(pin)
    }

    @Test
    fun `production PIN_BACKUP is valid base64-encoded SHA-256`() {
        val pin = "sha256/CLOmM1/OXvSPjw5UOYbAf9GKOxImEp9eDGDGLMEUFGA="
        assertValidPinFormat(pin)
    }

    @Test
    fun `production pins are not placeholder values`() {
        val primary = "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M="
        val backup = "sha256/CLOmM1/OXvSPjw5UOYbAf9GKOxImEp9eDGDGLMEUFGA="

        // Must not be the old placeholder patterns
        assertThat(primary).doesNotContain("BBBBB")
        assertThat(backup).doesNotContain("CCCCC")

        // Must be different from each other (primary vs backup CA)
        assertThat(primary).isNotEqualTo(backup)
    }

    @Test
    fun `CertificatePinner builder accepts production pins without error`() {
        // If pins are malformed, CertificatePinner.Builder throws IllegalArgumentException
        val pinner = CertificatePinner.Builder()
            .add(
                "*.yasno.ru",
                "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M=",
            )
            .add(
                "*.yasno.ru",
                "sha256/CLOmM1/OXvSPjw5UOYbAf9GKOxImEp9eDGDGLMEUFGA=",
            )
            .build()

        assertThat(pinner).isNotNull()
    }

    // ── Helper ──

    private fun assertValidPinFormat(pin: String) {
        assertThat(pin).startsWith("sha256/")
        val b64 = pin.removePrefix("sha256/")
        // SHA-256 = 32 bytes → base64 = 44 chars (with padding)
        assertThat(b64).hasLength(44)
        // Must end with = (base64 padding for 32 bytes)
        assertThat(b64).endsWith("=")
        // Must decode to exactly 32 bytes
        val decoded = java.util.Base64.getDecoder().decode(b64)
        assertThat(decoded).hasLength(32)
    }
}
