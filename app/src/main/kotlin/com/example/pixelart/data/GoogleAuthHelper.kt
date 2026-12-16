package com.example.pixelart.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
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
        return try {
            val signInOpt = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
            val req = GetCredentialRequest.Builder().addCredentialOption(signInOpt).build()
            val res = withTimeout(15_000L) {
                cm.getCredential(context = activity, request = req)
            }
            val cred = res.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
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
        } catch (_: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Превышено время ожидания Google (проверьте VPN / Happ)"))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
