package com.example.util

import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import okhttp3.Request

object AppCheckTokenProvider {

    const val HEADER_NAME = "X-Firebase-AppCheck"
    private const val TAG = "AppCheckTokenProvider"

    suspend fun getToken(forceRefresh: Boolean = false): String? {
        return try {
            FirebaseAppCheck.getInstance()
                .getAppCheckToken(forceRefresh)
                .await()
                .token
                .trim()
                .takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gagal mengambil token App Check (forceRefresh=$forceRefresh): ${e.message}")
            null
        }
    }

    fun Request.Builder.withAppCheckHeader(token: String?): Request.Builder {
        if (!token.isNullOrBlank()) {
            header(HEADER_NAME, token)
        }
        return this
    }
}
