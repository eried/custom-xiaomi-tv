package no.ried.riedtv.service

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import no.ried.riedtv.MainActivity

/**
 * RIEDTV as the box's assistant: the remote's Voice button (handled by the system before any accessibility
 * service sees it) then opens RIEDTV search instead of Google Assistant. Speech-to-text itself still uses
 * Google's recognizer. Enabled by install.ps1; restore.ps1 -Launcher puts Google back.
 */
class RiedVoiceInteractionService : VoiceInteractionService()

class RiedVoiceSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = object : VoiceInteractionSession(this) {
        override fun onShow(args: Bundle?, showFlags: Int) {
            super.onShow(args, showFlags)
            if (MainActivity.inFront) context.startActivity(
                Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SEARCH, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            else no.ried.riedtv.QuickActivity.search(context)
            finish()
        }
    }
}
