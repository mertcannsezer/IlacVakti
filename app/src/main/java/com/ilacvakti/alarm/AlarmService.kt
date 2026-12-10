package com.ilacvakti.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import com.ilacvakti.R
import com.ilacvakti.data.IlacDb
import com.ilacvakti.data.bekleyenler
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Alarmı çalan ön plan servisi: alarm kanalından ses, titreşim, Türkçe seslendirme ve tam ekran bildirim. */
class AlarmService : Service(), TextToSpeech.OnInitListener {
    companion object {
        const val KANAL = "ilac_alarm_kanali"
        const val BILDIRIM_ID = 4242
        const val ACT_DURDUR = "com.ilacvakti.DURDUR"
        const val CALMA_DAKIKA = 5L
    }

    private val alarmAttr = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var oynatici: MediaPlayer? = null
    private var titresim: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var ttsHazir = false
    private var konusma: String? = null
    private var isler: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACT_DURDUR) { durdur(); return START_NOT_STICKY }
        val deneme = intent?.getBooleanExtra(AlarmPlanlayici.EXTRA_DENEME, false) ?: false
        val tarih = intent?.getStringExtra(AlarmPlanlayici.EXTRA_TARIH) ?: LocalDate.now().toString()
        val saat = intent?.getStringExtra(AlarmPlanlayici.EXTRA_SAAT)
            ?: LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }

        kanalOlustur()
        val ilk = bildirim("İlaç Vaktim", tarih, saat, deneme)
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(BILDIRIM_ID, ilk, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(BILDIRIM_ID, ilk)

        isler?.cancel()
        isler = scope.launch {
            val baslik = if (deneme) "Deneme alarmı çalışıyor" else {
                val liste = withContext(Dispatchers.IO) { IlacDb.al(this@AlarmService).dao().bekleyenler(tarih, saat) }
                if (liste.isEmpty()) { durdur(); return@launch }
                liste.joinToString(", ") { it.ad } + " içme vakti!"
            }
            getSystemService(NotificationManager::class.java)
                .notify(BILDIRIM_ID, bildirim(baslik, tarih, saat, deneme))
            sesiBaslat()
            titresimBaslat()
            konusma = baslik
            if (tts == null) tts = TextToSpeech(this@AlarmService, this@AlarmService)
            launch { konusmaDongusu() }
            delay(CALMA_DAKIKA * 60_000)
            durdur()
        }
        return START_NOT_STICKY
    }

    private fun kanalOlustur() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(KANAL) != null) return
        val k = NotificationChannel(KANAL, "İlaç alarmları", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "İlaç saati geldiğinde çalan alarm"
            setSound(null, null)          // sesi servis kendisi alarm kanalından çalıyor
            enableVibration(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(k)
    }

    private fun bildirim(baslik: String, tarih: String, saat: String, deneme: Boolean): android.app.Notification {
        val ekran = Intent(this, AlarmActivity::class.java)
            .putExtra(AlarmPlanlayici.EXTRA_TARIH, tarih)
            .putExtra(AlarmPlanlayici.EXTRA_SAAT, saat)
            .putExtra(AlarmPlanlayici.EXTRA_DENEME, deneme)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val ekranPi = PendingIntent.getActivity(this, 5, ekran,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val susturPi = PendingIntent.getService(this, 6,
            Intent(this, AlarmService::class.java).setAction(ACT_DURDUR), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, KANAL)
            .setSmallIcon(R.drawable.ic_bildirim)
            .setContentTitle(baslik)
            .setContentText("Saat $saat • Açmak için dokunun")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(ekranPi, true)
            .setContentIntent(ekranPi)
            .setOngoing(true)
            .addAction(0, "Alarmı sustur", susturPi)
            .build()
    }

    private fun sesiBaslat() {
        if (oynatici != null) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        try {
            oynatici = MediaPlayer().apply {
                setAudioAttributes(alarmAttr)
                setDataSource(this@AlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) { oynatici?.release(); oynatici = null }
    }

    private fun titresimBaslat() {
        val v = getSystemService(Vibrator::class.java) ?: return
        if (!v.hasVibrator()) return
        titresim = v
        @Suppress("DEPRECATION")
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 900, 700), 0), alarmAttr)
    }

    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        val r = t.setLanguage(Locale("tr", "TR"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) return
        t.setAudioAttributes(alarmAttr)
        t.setSpeechRate(0.9f)
        ttsHazir = true
    }

    /** Alarm sesini kısıp ilaç adını söyler, sonra sesi geri açar. Seslendirme çalışmasa da alarm devam eder. */
    private suspend fun konusmaDongusu() {
        delay(2500)
        while (true) {
            val metin = konusma
            if (ttsHazir && metin != null) {
                oynatici?.setVolume(0.15f, 0.15f)
                tts?.speak(metin, TextToSpeech.QUEUE_FLUSH, null, "ilac")
                delay(5000)
                oynatici?.setVolume(1f, 1f)
            }
            delay(15000)
        }
    }

    private fun durdur() {
        isler?.cancel(); isler = null
        try { oynatici?.stop() } catch (_: Exception) {}
        oynatici?.release(); oynatici = null
        titresim?.cancel(); titresim = null
        tts?.stop(); tts?.shutdown(); tts = null; ttsHazir = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { durdur(); scope.cancel(); super.onDestroy() }
}
