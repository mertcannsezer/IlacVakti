package com.ilacvakti.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ilacvakti.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val s = Intent(c, AlarmService::class.java).putExtras(intent)
        try {
            ContextCompat.startForegroundService(c, s)
        } catch (e: Exception) {
            // Sistem arka planda servis başlatmaya izin vermediyse en azından bildirim göster
            yedekBildirim(c, intent)
        }
        val p = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { AlarmPlanlayici.sonrakiniKur(c.applicationContext) } finally { p.finish() }
        }
    }
}

/** Yeniden başlatma, saat/saat dilimi değişimi, güncelleme ve izin değişiminde alarmı yeniden kurar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val p = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { AlarmPlanlayici.sonrakiniKur(c.applicationContext) } finally { p.finish() }
        }
    }
}

private fun yedekBildirim(c: Context, intent: Intent) {
    val nm = c.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("ilac_yedek", "İlaç hatırlatma (yedek)",
        NotificationManager.IMPORTANCE_HIGH))
    val ekran = Intent(c, AlarmActivity::class.java).putExtras(intent)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val pi = PendingIntent.getActivity(c, 7, ekran, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(c, "ilac_yedek")
        .setSmallIcon(R.drawable.ic_bildirim)
        .setContentTitle("İlaç saatiniz geldi")
        .setContentText("Açmak için dokunun")
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setFullScreenIntent(pi, true).setContentIntent(pi).setAutoCancel(true).build()
    try { nm.notify(4343, n) } catch (_: SecurityException) {}
}
