package com.nashrulmalik.awqat.data

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import androidx.core.content.edit

/*
 * After a restart Android keeps an app's normal files locked until the phone is unlocked for the first time.
 * Alarms must ring before that, so everything is kept in the storage that is open from the start.
 */

private val FILES = listOf("settings", "alarms", "silence")
private const val READY = "ready"

fun isUnlocked(context: Context): Boolean = context.getSystemService(UserManager::class.java).isUserUnlocked

fun Context.preferences(name: String): SharedPreferences {
    storageReady(this)
    return createDeviceProtectedStorageContext().getSharedPreferences(name, Context.MODE_PRIVATE)
}

/** False until the files of versions before 2.8 have been moved, which needs an unlocked phone. */
@Synchronized
fun storageReady(context: Context): Boolean {
    val open = context.createDeviceProtectedStorageContext()
    val state = open.getSharedPreferences("storage", Context.MODE_PRIVATE)
    if (state.getBoolean(READY, false)) return true
    if (!isUnlocked(context)) return false
    if (!FILES.map { open.moveSharedPreferencesFrom(context, it) }.all { it }) return false
    state.edit(commit = true) { putBoolean(READY, true) }
    return true
}
