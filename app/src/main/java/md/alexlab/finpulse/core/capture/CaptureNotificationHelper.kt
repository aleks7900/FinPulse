package md.alexlab.finpulse.core.capture

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import md.alexlab.finpulse.MainActivity
import md.alexlab.finpulse.R
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.TransactionType
import md.alexlab.finpulse.domain.usecase.capture.CaptureOutcome

/** Posts "Captured −19,51 MDL · SHOP" with an Undo action after a bank notification is saved. */
object CaptureNotificationHelper {

    const val CHANNEL_ID = "finpulse_bank_capture"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.capture_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = context.getString(R.string.capture_channel_desc) }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    fun notifyOutcome(context: Context, outcome: CaptureOutcome) {
        val tx = outcome.transaction
        val (title, body) = when {
            tx != null -> {
                val sign = if (tx.type == TransactionType.EXPENSE) "−" else "+"
                context.getString(R.string.capture_notif_saved_title, sign + tx.amount.formatted()) to
                    listOfNotNull(tx.merchant, outcome.account?.name).joinToString(" · ")
            }
            outcome.status == CaptureStatus.FAILED || outcome.status == CaptureStatus.PENDING_REVIEW ->
                context.getString(R.string.capture_notif_review_title) to
                    context.getString(R.string.capture_notif_review_body, outcome.source?.displayName ?: "")
            else -> return // Duplicates and ignored texts stay silent.
        }
        try {
            ensureChannel(context)
            // Saved transactions are confirmed in the review inbox; failed ones are handled in the capture log.
            val target = if (tx != null) "finpulse://review-inbox" else "finpulse://bank-notifications"
            val open = PendingIntent.getActivity(
                context,
                outcome.captureId.hashCode(),
                Intent(Intent.ACTION_VIEW, Uri.parse(target), context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(open)
                .setAutoCancel(true)
                // Amounts and merchants stay off the lock screen.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(context.getString(R.string.capture_notif_public_title))
                        .build()
                )
            if (tx != null) {
                val undo = PendingIntent.getBroadcast(
                    context,
                    outcome.captureId.hashCode(),
                    Intent(context, CaptureUndoReceiver::class.java)
                        .setAction(CaptureUndoReceiver.ACTION_UNDO)
                        .putExtra(CaptureUndoReceiver.EXTRA_CAPTURE_ID, outcome.captureId),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, context.getString(R.string.capture_notif_undo), undo)
            }
            NotificationManagerCompat.from(context).notify(notificationId(outcome.captureId), builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted: the capture is still saved and listed in the log.
        }
    }

    fun cancel(context: Context, captureId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(captureId))
    }

    private fun notificationId(captureId: String) = 0x5A000000 or (captureId.hashCode() and 0x00FFFFFF)
}
