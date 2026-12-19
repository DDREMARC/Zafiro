package com.dremarc.grokbot.assist

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

/** Helpers to make Zafiro the phone's digital assistant (long press on home / power). */
object AssistantRole {

    /** True when the system assistant role is held by Zafiro (Android 10+). */
    fun isZafiroAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = context.getSystemService(RoleManager::class.java) ?: return false
            return roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        }
        // Before Android 10 the choice is stored in a secure setting.
        val current = Settings.Secure.getString(context.contentResolver, "assistant").orEmpty()
        return current.startsWith(context.packageName)
    }

    /**
     * Opens the screen where the user picks the assistant. The assistant role cannot be
     * requested with a dialog, so we try the most direct settings screens in order.
     * On Xiaomi/Redmi (HyperOS/MIUI) it is usually under
     * Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital.
     */
    fun openSettings(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // Try the next one.
            } catch (e: SecurityException) {
                // Try the next one.
            }
        }
    }
}
