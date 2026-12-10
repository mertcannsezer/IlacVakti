package com.ilacvakti.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ilacvakti.data.IlacDb
import com.ilacvakti.ui.MainActivity
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Tek "ana" alarm: her zaman sıradaki en yakın ilaç saatine kurulur. Çaldığında bir sonrakine kurulur.
 * Aynı saatteki ilaçlar tek alarmda toplanır, çift alarm oluşmaz.
 * Ertelemeler saat başına ayrı kodla kurulur (aynı doz için ikinci erteleme eskisinin yerine geçer).
 */
object AlarmPlanlayici {
    const val EXTRA_TARIH = "tarih"
    const val EXTRA_SAAT = "saat"
    const val EXTRA_DENEME = "deneme"
    private const val ACTION = "com.ilacvakti.ALARM"
    private const val KOD_ANA = 1
    private const val KOD_DENEME = 2
    private const val KOD_ERTELE_TABAN = 10_000

    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)

    fun tamIzinVar(c: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(c).canScheduleExactAlarms()

    private fun pi(c: Context, kod: Int, tarih: String?, saat: String?, deneme: Boolean): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).setAction(ACTION)
            .putExtra(EXTRA_TARIH, tarih).putExtra(EXTRA_SAAT, saat).putExtra(EXTRA_DENEME, deneme)
        return PendingIntent.getBroadcast(c, kod, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun kur(c: Context, zaman: LocalDateTime, p: PendingIntent) {
        val ms = zaman.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (tamIzinVar(c)) {
            val goster = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE)
            am(c).setAlarmClock(AlarmManager.AlarmClockInfo(ms, goster), p)
        } else {
            am(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
        }
    }

    /** Sıradaki en yakın ilaç saatini bulur ve kurar. Yoksa ana alarmı iptal eder. */
    suspend fun sonrakiniKur(c: Context): LocalDateTime? {
        val ilaclar = IlacDb.al(c).dao().aktifler()
        val simdi = LocalDateTime.now()
        var en: LocalDateTime? = null
        for (g in 0L..62L) {
            val gun = simdi.toLocalDate().plusDays(g)
            for (i in ilaclar) if (i.buGunMu(gun)) for (s in i.saatListesi()) {
                val z = LocalDateTime.of(gun, LocalTime.parse(s))
                if (z.isAfter(simdi) && (en == null || z.isBefore(en))) en = z
            }
            if (en != null) break
        }
        val sonuc = en
        if (sonuc == null) {
            am(c).cancel(pi(c, KOD_ANA, null, null, false))
        } else {
            kur(c, sonuc, pi(c, KOD_ANA, sonuc.toLocalDate().toString(),
                "%02d:%02d".format(sonuc.hour, sonuc.minute), false))
        }
        return sonuc
    }

    private fun erteleKodu(saat: String): Int {
        val t = LocalTime.parse(saat)
        return KOD_ERTELE_TABAN + t.hour * 60 + t.minute
    }

    fun erteleKur(c: Context, tarih: String, saat: String, dakika: Int) =
        kur(c, LocalDateTime.now().plusMinutes(dakika.toLong()), pi(c, erteleKodu(saat), tarih, saat, false))

    fun erteleIptal(c: Context, saat: String) =
        am(c).cancel(pi(c, erteleKodu(saat), null, null, false))

    fun denemeKur(c: Context) =
        kur(c, LocalDateTime.now().plusMinutes(1), pi(c, KOD_DENEME, null, null, true))
}
