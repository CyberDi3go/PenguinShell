package io.github.cyberdi3go.penguinshell.full.linux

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

/**
 * Servicio en primer plano (specialUse) solo mientras Linux está abierto o instalándose,
 * para que Android no lo mate. Se para al acabar (`exit`) o con la acción «Close Linux».
 */
class LinuxService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
        if (intent?.action == ACTION_CLOSE) FullLinux.closeActive()
 // nunca se para con pestañas vivas (FullLinux.alive las cuenta).
        if (shouldStopSelf(FullLinux.alive)) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Linux session", NotificationManager.IMPORTANCE_LOW))
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val closeIntent = Intent(this, LinuxService::class.java).setAction(ACTION_CLOSE)
        val close = PendingIntent.getService(this, 1, closeIntent, flags)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 2, it, flags) }
        val closeAction = Notification.Action.Builder(null, "Close Linux", close).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Linux is running")
            .setContentText(contentText(FullLinux.tabCount(), FullLinux.mainRunning()))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(closeAction)
            .build()
    }

    companion object {
        const val ACTION_CLOSE = "io.github.cyberdi3go.penguinshell.full.CLOSE_LINUX"
        private const val CHANNEL = "linux"
        private const val ID = 7

        fun start(context: Context) {
            context.startForegroundService(Intent(context, LinuxService::class.java))
        }

        fun stop(context: Context) {
 // con pestañas vivas no se para nunca (ni por una llamada tardía de otra sesión).
            if (!mayStop(FullLinux.tabCount())) return
            context.stopService(Intent(context, LinuxService::class.java))
        }

        fun mayStop(tabs: Int): Boolean = tabs == 0
        fun shouldStopSelf(alive: Boolean): Boolean = !alive

 /** «n tabs» con más de un terminal (la principal cuenta si sigue en marcha); null con uno solo. */
        fun contentText(extraTabs: Int, mainRunning: Boolean): String? {
            val n = extraTabs + if (mainRunning) 1 else 0
            return if (n > 1) "$n tabs" else null
        }
    }
}
