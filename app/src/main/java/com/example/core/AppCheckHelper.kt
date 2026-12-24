package com.example.core

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

/**
 * Returns the SDK-generated debug token only in debug builds.
 * Production builds use Play Integrity and never expose a debug token.
 */
fun getAppCheckDebugSecret(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    return context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    ).getString(DEBUG_SECRET_KEY, null)
}

fun configureAppCheck(context: Context) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val providerFactory = if (BuildConfig.DEBUG) {
            Log.d(TAG, "Installing App Check debug provider for development builds.")
            DebugAppCheckProviderFactory.getInstance()
        } else {
            Log.d(TAG, "Installing Play Integrity App Check provider for production builds.")
            PlayIntegrityAppCheckProviderFactory.getInstance()
        }

        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(providerFactory)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
