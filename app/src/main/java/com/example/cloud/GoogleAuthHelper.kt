package com.example.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "GoogleAuth"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Silent Credential Manager sign-in attempt for returning authorized Google accounts.
 * Uses GetGoogleIdOption as the single option in GetCredentialRequest.
 */
suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
    val auth = Firebase.auth
    if (auth.currentUser != null) return auth.currentUser

    val webClientId = runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: return null

    val credentialManager = CredentialManager.create(context)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .setServerClientId(webClientId)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    val activityContext: Context = context.findActivity() ?: context
    return try {
        val result = credentialManager.getCredential(activityContext, request)
        val cred = result.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            auth.signInWithCredential(firebaseCred).await().user
        } else {
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Auto sign-in cancelled by user: ${e.message}", e)
        null
    } catch (e: NoCredentialException) {
        Log.d(AUTH_TAG, "No previously authorized Google credentials found")
        null
    } catch (e: Exception) {
        Log.w(AUTH_TAG, "Auto sign-in skipped: ${e.localizedMessage}")
        null
    }
}

/**
 * Explicit interactive Google Sign-In flow via Jetpack Credential Manager.
 * Uses GetSignInWithGoogleOption as the single option in GetCredentialRequest.
 */
suspend fun onGoogleSignInClicked(context: Context): Result<FirebaseUser?> {
    val webClientId = runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: return Result.failure(IllegalStateException("Не найден default_web_client_id в конфигурации Firebase"))

    val credentialManager = CredentialManager.create(context)
    val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    val activityContext: Context = context.findActivity() ?: context
    return try {
        val result = credentialManager.getCredential(activityContext, request)
        val cred = result.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
            Result.success(authResult.user)
        } else {
            Result.failure(IllegalStateException("Неподдерживаемый тип учётных данных"))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Google sign-in cancelled or dismissed: ${e.message}", e)
        Result.success(null)
    } catch (e: NoCredentialException) {
        Log.w(AUTH_TAG, "No Google accounts found on device: ${e.message}", e)
        Result.failure(
            IllegalStateException("На устройстве не добавлен аккаунт Google. Добавьте аккаунт в настройках Android.")
        )
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Google sign-in failed", e)
        Result.failure(e)
    }
}

suspend fun signOutFromGoogle(
    context: Context,
    beforeSignOut: () -> Unit = {}
) {
    beforeSignOut()
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { err ->
            Log.w(AUTH_TAG, "clearCredentialState skipped: ${err.localizedMessage}")
        }
        Firebase.auth.signOut()
    }
}

@Composable
fun GoogleSignInButton(
    modifier: Modifier = Modifier,
    label: String = "Войти через Google",
    onSignInResult: (Result<FirebaseUser?>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }

    Button(
        onClick = {
            if (loading) return@Button
            loading = true
            scope.launch {
                val res = onGoogleSignInClicked(context)
                loading = false
                onSignInResult(res)
            }
        },
        enabled = !loading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("google_sign_in_button")
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp
            )
        } else {
            Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(if (loading) "Подключение к Google..." else label)
    }
}
