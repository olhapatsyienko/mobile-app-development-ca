package com.olha.ca1

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

// starts the Firebase project already used for /trails. does not write anything.
object AppFirebase {
    fun ready(context: Context): Boolean {
        return context.getString(R.string.firebase_api_key).isNotBlank() &&
            context.getString(R.string.firebase_app_id).isNotBlank() &&
            context.getString(R.string.firebase_project_id).isNotBlank() &&
            context.getString(R.string.firebase_database_url).isNotBlank()
    }

    @Synchronized
    fun start(context: Context): FirebaseApp? {
        val appContext = context.applicationContext
        if (!ready(appContext)) return null
        return try {
            FirebaseApp.getApps(appContext).firstOrNull() ?: FirebaseApp.initializeApp(
                appContext,
                FirebaseOptions.Builder()
                    .setApiKey(appContext.getString(R.string.firebase_api_key))
                    .setApplicationId(appContext.getString(R.string.firebase_app_id))
                    .setProjectId(appContext.getString(R.string.firebase_project_id))
                    .setDatabaseUrl(
                        appContext.getString(R.string.firebase_database_url).trim().trimEnd('/')
                    )
                    .build()
            )
        } catch (_: Exception) {
            null
        }
    }
}
