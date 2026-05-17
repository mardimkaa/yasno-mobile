package ru.yasno.app.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Result of a Google credential request via the system Credential Manager.
 * Cancelled is reported separately so callers don't surface user-cancellation as an error.
 */
sealed interface GoogleCredentialResult {
    data class Success(val idToken: String) : GoogleCredentialResult

    data class Failure(val message: String) : GoogleCredentialResult

    data object Cancelled : GoogleCredentialResult
}

/**
 * Requests a Google ID token using AndroidX Credential Manager.
 * Used both by the sign-in flow ([ru.yasno.app.ui.screen.auth.LoginScreen]) and the
 * linking flow on the LinkedAccounts screen.
 *
 * @param serverClientId Web OAuth client ID configured for the backend
 *   (matches what backend uses to verify the idToken). On Android we don't pass an
 *   Android client ID — the SHA-1 fingerprint of the signing key is enough.
 */
suspend fun requestGoogleIdToken(
    context: Context,
    serverClientId: String,
): GoogleCredentialResult =
    try {
        val googleOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
        val request =
            GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()
        val response = CredentialManager.create(context).getCredential(context, request)
        val credential = response.credential

        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            GoogleCredentialResult.Success(googleCredential.idToken)
        } else {
            GoogleCredentialResult.Failure("Не удалось получить Google ID token")
        }
    } catch (_: GetCredentialCancellationException) {
        GoogleCredentialResult.Cancelled
    } catch (_: GoogleIdTokenParsingException) {
        GoogleCredentialResult.Failure("Не удалось обработать Google ID token")
    } catch (error: GetCredentialException) {
        GoogleCredentialResult.Failure(error.localizedMessage ?: "Не удалось выполнить вход через Google")
    }
