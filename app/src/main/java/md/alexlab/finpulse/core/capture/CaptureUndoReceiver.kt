package md.alexlab.finpulse.core.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import md.alexlab.finpulse.FinPulseApplication

/** Handles Undo on the "transaction captured" notification. */
class CaptureUndoReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UNDO) return
        val captureId = intent.getStringExtra(EXTRA_CAPTURE_ID) ?: return
        val app = context.applicationContext as FinPulseApplication
        val pending = goAsync()
        app.applicationScope.launch {
            try {
                app.container.captureBankNotificationUseCase.undo(captureId)
                CaptureNotificationHelper.cancel(context, captureId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_UNDO = "md.alexlab.finpulse.action.UNDO_CAPTURE"
        const val EXTRA_CAPTURE_ID = "capture_id"
    }
}
