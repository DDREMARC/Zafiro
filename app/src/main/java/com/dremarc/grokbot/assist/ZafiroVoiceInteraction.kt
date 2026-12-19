package com.dremarc.grokbot.assist

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * The always-on "digital assistant" service. Android lists an app under
 * Settings > Digital assistant app when it has this service (like Gemini does), and
 * calls it when the user long-presses home or power.
 */
class ZafiroVoiceInteractionService : VoiceInteractionService()

/** Creates one [ZafiroSession] each time the assistant is invoked. */
class ZafiroSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = ZafiroSession(this)
}

/**
 * The session draws nothing itself: it opens [AssistActivity], the quick assistant card,
 * as an "assistant activity" so it appears over the current app with the right flags.
 */
class ZafiroSession(context: Context) : VoiceInteractionSession(context) {

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        // Our UI is an activity, so the session's own window stays disabled.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        closeSystemDialogs()
        val intent = Intent(context, AssistActivity::class.java)
            .putExtra(AssistActivity.EXTRA_FROM_SESSION, true)
        try {
            startAssistantActivity(intent)
        } catch (e: RuntimeException) {
            // Some OEM builds refuse assistant activities: open it as a normal activity.
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            hide()
        }
    }
}
