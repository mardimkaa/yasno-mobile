package ru.yasno.app.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

data class PkcePair(
    val codeVerifier: String,
    val codeChallenge: String,
)

interface PkceGenerator {
    fun generate(): PkcePair
}

@Singleton
class SecurePkceGenerator
    @Inject
    constructor() : PkceGenerator {
        private val secureRandom = SecureRandom()

        override fun generate(): PkcePair {
            val verifierBytes = ByteArray(CODE_VERIFIER_BYTES)
            secureRandom.nextBytes(verifierBytes)
            val codeVerifier = verifierBytes.base64Url()
            val digest =
                MessageDigest.getInstance("SHA-256")
                    .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
            return PkcePair(
                codeVerifier = codeVerifier,
                codeChallenge = digest.base64Url(),
            )
        }

        private fun ByteArray.base64Url(): String =
            Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(this)

        private companion object {
            const val CODE_VERIFIER_BYTES = 32
        }
    }
