package app.schwa.voice.models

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
import androidx.core.content.ContextCompat
import app.schwa.voice.AppLanguage
import app.schwa.voice.MainActivity
import app.schwa.voice.R
import app.schwa.voice.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps a model download going when the user leaves the app. One download at a time. */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var current: SpeechModel? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val model = ModelCatalog.byId(intent?.getStringExtra(EXTRA_MODEL))
        if (intent?.action == ACTION_CANCEL) {
            if (model == null || model == current) job?.cancel()
            if (job == null) stopSelf()
            return START_NOT_STICKY
        }
        if (model == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(model, 0f),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (model == current) return START_NOT_STICKY

        val previous = job
        current = model
        job = scope.launch {
            previous?.cancel()
            previous?.join()
            val progress = launch {
                var shown = -1
                graph.models.states.collect { states ->
                    val state = states[model.id] as? ModelState.Downloading ?: return@collect
                    val percent = (state.fraction * 100).toInt()
                    if (percent != shown) {
                        shown = percent
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, notification(model, state.fraction))
                    }
                }
            }
            try {
                graph.models.download(model)
                if (graph.models.isInstalled(model)) graph.onModelInstalled(model)
            } finally {
                progress.cancel()
                if (current == model) {
                    current = null
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15 and later stop long data transfers; the partial file is kept for next time. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        job?.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(model: SpeechModel, fraction: Float): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.model_downloads), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_schwa)
            .setContentTitle(getString(R.string.downloading, model.title))
            .setProgress(100, (fraction * 100).toInt(), false)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_MODEL = "model"
        private const val ACTION_CANCEL = "cancel"

        fun start(context: Context, model: SpeechModel) {
            context.graph.models.markQueued(model)
            ContextCompat.startForegroundService(
                context, Intent(context, DownloadService::class.java).putExtra(EXTRA_MODEL, model.id),
            )
        }

        fun cancel(context: Context, model: SpeechModel) {
            context.startService(
                Intent(context, DownloadService::class.java)
                    .setAction(ACTION_CANCEL)
                    .putExtra(EXTRA_MODEL, model.id),
            )
        }
    }
}
