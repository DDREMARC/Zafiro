package com.dremarc.grokbot.assist

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.dremarc.grokbot.GrokBotApplication
import com.dremarc.grokbot.data.device.DeviceToolSpecs
import kotlinx.coroutines.launch

/**
 * Invisible entry point for zafiro:// links (the MCP bridge from Claude Code on the laptop).
 * It checks the token, runs the action and writes the result to logcat with the tag
 * [LOG_TAG], where the MCP server reads it back.
 */
class BridgeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as GrokBotApplication).container
        val link = intent?.dataString.orEmpty()
        val token = container.settingsRepository.settings.value.bridgeToken

        when (val request = BridgeRequest.parse(link, token, DeviceToolSpecs.names)) {
            is BridgeRequest.Rejected -> {
                report(request.requestId, "ERROR", request.reason)
                Toast.makeText(this, "Zafiro: ${request.reason}", Toast.LENGTH_LONG).show()
                finish()
            }
            is BridgeRequest.Ask -> {
                report(request.requestId, "OK", "Pregunta abierta en el asistente")
                startActivity(
                    Intent(this, AssistActivity::class.java)
                        .putExtra(AssistActivity.EXTRA_QUERY, request.text)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                finish()
            }
            is BridgeRequest.Action -> {
                if (!container.settingsRepository.settings.value.deviceActionsEnabled) {
                    report(request.requestId, "ERROR", "Las acciones del teléfono están desactivadas en Ajustes")
                    finish()
                    return
                }
                lifecycleScope.launch {
                    val label = container.deviceActions.label(request.name, request.args)
                    val result = container.deviceActions.execute(request.name, request.args)
                    report(request.requestId, if (result.isError) "ERROR" else "OK", result.text)
                    Toast.makeText(this@BridgeActivity, "Zafiro · $label", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    private fun report(id: String, status: String, text: String) {
        Log.i(LOG_TAG, "$id|$status|${text.replace('\n', ' ')}")
    }

    companion object {
        const val LOG_TAG = "ZafiroBridge"
    }
}
