package id.rak.app.data.files

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import id.rak.app.MainActivity
import id.rak.app.R
import id.rak.app.RakApp
import id.rak.app.core.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the process alive while [OperationManager] works, and shows how far it is. It does none of the work itself. */
class OperationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val manager get() = (application as RakApp).container.operations
    private var watcher: Job? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) manager.cancel(intent.getLongExtra(EXTRA_ID, -1))
        val active = manager.operations.value.filterNot { it.phase.ended }.foremost()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(active), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        lastStartId = startId
        if (watcher?.isActive != true) watch()
        return START_NOT_STICKY
    }

    private fun watch() {
        val notifications = getSystemService(NotificationManager::class.java)
        watcher = scope.launch {
            manager.operations.collect { all ->
                val active = all.filterNot { it.phase.ended }.foremost()
                if (active == null) {
                    finish()
                } else {
                    notifications.notify(NOTIFICATION_ID, notification(active))
                    delay(UPDATE_MILLIS)
                }
            }
        }
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId) // with the id, an operation that starts right now keeps the service
        watcher?.cancel()
    }

    /** Android 15 allows six hours a day. The copy goes on for as long as the process lives. */
    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(operation: Operation?): Notification {
        val phase = operation?.phase
        val asks = phase is Phase.NeedsAnswer
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, if (asks) CHANNEL_QUESTION else CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_folder_fill)
            .setContentTitle(operation?.let { title(it.spec) } ?: getString(R.string.app_name))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(!asks)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        when (phase) {
            is Phase.NeedsAnswer -> builder.setContentText(getString(R.string.operation_question, phase.conflict.existing.name))
            is Phase.Running -> {
                val progress = phase.progress
                val percent = progress?.percent ?: 0
                builder.setProgress(100, percent, progress == null).setContentText(progress?.let { it.hold?.let { hold -> getString(hold.textId) } ?: getString(R.string.operation_percent, percent) })
            }
            else -> builder.setProgress(0, 0, true)
        }
        if (operation != null) {
            val cancel = Intent(this, OperationService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, operation.id)
            val pending = PendingIntent.getService(this, operation.id.toInt(), cancel, PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, getString(R.string.action_cancel_operation), pending)
        }
        return builder.build()
    }

    private fun title(spec: OperationSpec) = getString(spec.titleId, Formatters.count(spec.count), spec.targetName)

    companion object {
        private const val ACTION_CANCEL = "id.rak.app.CANCEL_OPERATION"
        private const val EXTRA_ID = "id"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_PROGRESS = "operations"
        private const val CHANNEL_QUESTION = "questions"
        private const val UPDATE_MILLIS = 500L

        fun createChannels(context: Context) = context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.channel_operations), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_QUESTION, context.getString(R.string.channel_questions), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, OperationService::class.java))
            } catch (_: IllegalStateException) {
                // Android refuses this from the background. The operation itself runs in the process either way.
            }
        }
    }
}

/** What the notification and the sheet call this work. */
val OperationSpec.titleId get() = when (kind) {
    OperationKind.Copy -> R.string.operation_copying
    OperationKind.Move -> R.string.operation_moving
    OperationKind.Extract -> R.string.operation_extracting
    OperationKind.Compress -> R.string.operation_compressing
    OperationKind.Upload -> R.string.operation_uploading
    OperationKind.Download -> R.string.operation_downloading
    OperationKind.Open -> R.string.operation_opening
    OperationKind.Lock -> R.string.operation_locking
    OperationKind.Unlock -> R.string.operation_unlocking
    OperationKind.Backup -> R.string.operation_backing_up
    OperationKind.Restore -> R.string.operation_restoring
}

val Hold.textId get() = when (this) {
    Hold.Offline -> R.string.hold_offline
    Hold.NoWifi -> R.string.hold_no_wifi
    Hold.Unreachable -> R.string.hold_unreachable
    Hold.SignIn -> R.string.hold_sign_in
}
