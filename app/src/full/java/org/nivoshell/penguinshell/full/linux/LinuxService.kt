package org.nivoshell.penguinshell.full.linux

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
import android.os.Handler
import android.os.Looper
import java.lang.ref.WeakReference

/**
 * Servicio en primer plano (specialUse) solo mientras Linux está abierto o instalándose,
 * para que Android no lo mate. Se para al acabar (`exit`) o con la acción «Cerrar Linux».
 */
class LinuxService : Service() {

    private var promotedId = 0

    // This method and all reads of the service instance are confined to the main looper.
    private fun finishIfIdle() {
        if (promotedId == 0 || !mayStop(FullLinux.tabCount())) return
        if (shouldStopSelf(FullLinux.alive)) stopSelfResult(promotedId)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
        promotedId = startId
        promoted = WeakReference(this)
        if (intent?.action == ACTION_CLOSE) FullLinux.closeActive()
        finishIfIdle()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (promoted?.get() === this) promoted = null
        promotedId = 0
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Sesión de Linux", NotificationManager.IMPORTANCE_LOW))
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val closeIntent = Intent(this, LinuxService::class.java).setAction(ACTION_CLOSE)
        val close = PendingIntent.getService(this, 1, closeIntent, flags)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 2, it, flags) }
        val closeAction = Notification.Action.Builder(null, "Cerrar Linux", close).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Linux en ejecución")
            .setContentText(contentText(FullLinux.tabCount(), FullLinux.mainRunning()))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(closeAction)
            .build()
    }

    companion object {
        const val ACTION_CLOSE = "org.nivoshell.penguinshell.full.CLOSE_LINUX"
        private const val CHANNEL = "linux"
        private const val ID = 7
        private var promoted: WeakReference<LinuxService>? = null

        fun start(context: Context) {
            context.startForegroundService(Intent(context, LinuxService::class.java))
        }

        fun stop() {
            if (!mayStop(FullLinux.tabCount())) return
            // A short installation can finish before onStartCommand (e.g. low storage).
            // If not promoted yet, onStartCommand will recheck liveness after promotion.
            // stopSelfResult also protects any newer start still queued by Android.
            Handler(Looper.getMainLooper()).post { promoted?.get()?.finishIfIdle() }
        }

        fun mayStop(tabs: Int): Boolean = tabs == 0
        fun shouldStopSelf(alive: Boolean): Boolean = !alive

 /** «n pestañas» con más de un terminal (la principal cuenta si sigue en marcha); null con uno solo. */
        fun contentText(extraTabs: Int, mainRunning: Boolean): String? {
            val n = extraTabs + if (mainRunning) 1 else 0
            return if (n > 1) "$n pestañas" else null
        }
    }
}
