package com.dremarc.grokbot.data.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.speech.RecognitionService

/**
 * Chooses the phone's real speech recognizer, never Zafiro's own forwarding service
 * (which becomes the default recognizer once Zafiro is the digital assistant).
 */
object RecognizerPicker {

    private val preferred = listOf(
        "com.google.android.googlequicksearchbox",
        "com.google.android.as",
        "com.google.android.tts",
    )

    fun pick(context: Context): ComponentName? {
        val services = context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            .mapNotNull { it.serviceInfo }
            .filter { it.packageName != context.packageName }
        val best = preferred.firstNotNullOfOrNull { pkg -> services.firstOrNull { it.packageName == pkg } }
            ?: services.firstOrNull()
            ?: return null
        return ComponentName(best.packageName, best.name)
    }
}
