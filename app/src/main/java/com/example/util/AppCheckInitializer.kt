package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val DEBUG_FACTORY_CLASS = "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"

fun configureAppCheck(context: Context, intent: Intent?) {
    val mode = if (BuildConfig.DEBUG) "DEBUG" else "PLAY_INTEGRITY"
    StartupBreadcrumbs.record("AppCheck.init.start(mode=$mode)")
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            installDebugAppCheckProvider(context, intent, appCheck)
        } else {
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
        }
        StartupBreadcrumbs.record("AppCheck.init.ok(mode=$mode)")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        StartupBreadcrumbs.record("AppCheck.init.error(${e::class.java.simpleName})")
    }
}

private fun installDebugAppCheckProvider(
    context: Context,
    intent: Intent?,
    appCheck: FirebaseAppCheck
) {
    val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
    if (!debugToken.isNullOrEmpty()) {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.edit()
            .putString(DEBUG_SECRET_KEY, debugToken)
            .commit()
        Log.d(TAG, "App Check debug secret configured successfully.")
    } else {
        Log.w(TAG, "No debug token found in Intent extra.")
    }

    val debugFactory = Class.forName(DEBUG_FACTORY_CLASS)
        .getMethod("getInstance")
        .invoke(null) as AppCheckProviderFactory
    appCheck.installAppCheckProviderFactory(debugFactory)
    Log.d(TAG, "DebugAppCheckProviderFactory installed.")
}
