package com.example.pixelart.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

data class GoogleSignInUser(
    val idToken: String,
    val email: String,
    val displayName: String?
)

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object GoogleAuthHelper {
    const val WEB_CLIENT_ID = "440541130072-1itl483m11jrnuinets4ano5ldo0eg1i.apps.googleusercontent.com"

    suspend fun signIn(context: Context): Result<GoogleSignInUser> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Не найден Activity для входа"))
        val cm = CredentialManager.create(activity)

        // Try standard Sign-In-With-Google button flow first, with generous 45s timeout
        val primary = try {
            val signInOpt = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
            val req = GetCredentialRequest.Builder().addCredentialOption(signInOpt).build()
            val res = withTimeout(20_000L) {
                cm.getCredential(context = activity, request = req)
            }
            extractGoogleUser(res.credential)
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                Result.failure(IllegalStateException("Превышено время ожидания Google — попробуйте ещё раз"))
            } else {
                throw ce
            }
        } catch (cancel: GetCredentialCancellationException) {
            return Result.failure(IllegalStateException("Вход отменён"))
        } catch (t: Throwable) {
            // Fallback to GetGoogleIdOption (works on some devices/networks where SignInWithGoogle fails)
            try {
                val idOpt = GetGoogleIdOption.Builder()
                    .setServerClientId(WEB_CLIENT_ID)
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .build()
                val req = GetCredentialRequest.Builder().addCredentialOption(idOpt).build()
                val res = withTimeout(20_000L) {
                    cm.getCredential(context = activity, request = req)
                }
                extractGoogleUser(res.credential)
            } catch (ce2: CancellationException) {
                if (ce2 is TimeoutCancellationException) {
                    Result.failure(IllegalStateException("Превышено время ожидания Google — попробуйте ещё раз"))
                } else {
                    throw ce2
                }
            } catch (_: GetCredentialCancellationException) {
                Result.failure(IllegalStateException("Вход отменён"))
            } catch (t2: Throwable) {
                val msg = t.localizedMessage ?: t2.localizedMessage ?: "Ошибка подключения к Google"
                Result.failure(IllegalStateException(msg))
            }
        }
        return primary
    }

    private fun extractGoogleUser(cred: androidx.credentials.Credential): Result<GoogleSignInUser> {
        return if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val tokenCred = GoogleIdTokenCredential.createFrom(cred.data)
            Result.success(
                GoogleSignInUser(
                    idToken = tokenCred.idToken,
                    email = tokenCred.id,
                    displayName = tokenCred.displayName
                )
            )
        } else {
            Result.failure(IllegalStateException("Неизвестный тип учётных данных"))
        }
    }
}
