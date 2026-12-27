package com.github.mikan.workout.recorder.sheet

import android.content.Context
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.github.mikan.workout.recorder.LoginState
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** トークンは保存せず、毎回 Play Services に聞く */
internal class GoogleAuth(context: Context) {
    private val client = Identity.getAuthorizationClient(context)
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.file")))
        .build()

    suspend fun accessToken(): Either<SheetFailure, String> = try {
        val result = client.authorize(request).await()
        when {
            result.hasResolution() -> SheetFailure.NeedsLogin.left()
            else -> result.accessToken?.right() ?: SheetFailure.Unavailable.left()
        }
    } catch (_: ApiException) {
        SheetFailure.Unavailable.left()
    }

    /** 消せなくても、次の取得で同じトークンが返り 401 で NeedsLogin になる */
    suspend fun invalidate(token: String) {
        try {
            clearToken(token)
        } catch (_: ApiException) {
        }
    }

    suspend fun loginState(): LoginState = try {
        val result = client.authorize(request).await()
        result.pendingIntent?.takeIf { result.hasResolution() }?.let { LoginState.NeedsLogin(it.intentSender) } ?: LoginState.LoggedIn
    } catch (_: ApiException) {
        LoginState.Unknown
    }

    /**
     * 同意が要る状態なら、取り消すものがないので何もしない。失効済みのトークンは 400 が返るが、目的は達している。
     * [IOException] は通信の失敗、[ApiException] は Play Services の失敗。
     */
    suspend fun revoke() {
        val result = client.authorize(request).await()
        if (result.hasResolution()) return
        val token = result.accessToken ?: return
        val status = withContext(Dispatchers.IO) {
            sendOverHttp(HttpRequest("POST", "https://oauth2.googleapis.com/revoke?token=$token", token, null)).status
        }
        if (status != 400 && status !in 200..299) throw IOException("revoke failed: $status")
        // 省くと authorize が失効したトークンを返し続ける
        clearToken(token)
    }

    private suspend fun clearToken(token: String) {
        client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
