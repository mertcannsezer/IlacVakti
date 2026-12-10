package com.ilacvakti.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object Durum {
    const val ALINDI = "ALINDI"
    const val ERTELENDI = "ERTELENDI"
}

object Siklik {
    const val HER_GUN = "HER_GUN"
    const val BELIRLI_GUNLER = "BELIRLI_GUNLER"
    const val GUN_ASIRI = "GUN_ASIRI"
}

@Entity(tableName = "ilaclar")
data class Ilac(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ad: String,
    val doz: String,
    val tur: String = "Tablet",
    val aclik: String = "Farketmez",
    val saatler: String,              // "08:00,14:00,20:00"
    val siklik: String = Siklik.HER_GUN,
    val gunMaskesi: Int = 127,        // bit0 = Pazartesi ... bit6 = Pazar
    val baslangic: String,            // yyyy-MM-dd
    val bitis: String? = null,
    val notlar: String = "",
    val aktif: Boolean = true,
) {
    fun saatListesi(): List<String> =
        saatler.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()

    fun buGunMu(t: LocalDate): Boolean {
        if (!aktif) return false
        val b = LocalDate.parse(baslangic)
        if (t.isBefore(b)) return false
        if (bitis != null && t.isAfter(LocalDate.parse(bitis))) return false
        return when (siklik) {
            Siklik.BELIRLI_GUNLER -> (gunMaskesi and (1 shl (t.dayOfWeek.value - 1))) != 0
            Siklik.GUN_ASIRI -> ChronoUnit.DAYS.between(b, t) % 2 == 0L
            else -> true
        }
    }
}

/** Her doz için tek kayıt: (ilacId, tarih, saat) benzersiz. İlaç adı/dozu kopyalanır, böylece
 *  ilaç sonradan değişse de geçmiş bozulmaz. */
@Entity(
    tableName = "doz_kayitlari",
    indices = [Index(value = ["ilacId", "tarih", "saat"], unique = true)]
)
data class DozKaydi(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ilacId: Long,
    val ilacAdi: String,
    val doz: String,
    val tarih: String,
    val saat: String,
    val durum: String,
    val islemZamani: Long,
)

@Dao
interface IlacDao {
    @Query("SELECT * FROM ilaclar ORDER BY ad COLLATE NOCASE")
    fun tumuAkis(): Flow<List<Ilac>>

    @Query("SELECT * FROM ilaclar WHERE aktif = 1")
    suspend fun aktifler(): List<Ilac>

    @Insert suspend fun ekle(i: Ilac): Long
    @Update suspend fun guncelle(i: Ilac)
    @Delete suspend fun sil(i: Ilac)

    @Query("SELECT * FROM doz_kayitlari WHERE tarih = :tarih")
    fun gunKayitlari(tarih: String): Flow<List<DozKaydi>>

    @Query("SELECT * FROM doz_kayitlari WHERE tarih = :tarih AND saat = :saat")
    suspend fun slotKayitlari(tarih: String, saat: String): List<DozKaydi>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun kaydet(k: DozKaydi)
}

@Database(entities = [Ilac::class, DozKaydi::class], version = 1, exportSchema = false)
abstract class IlacDb : RoomDatabase() {
    abstract fun dao(): IlacDao

    companion object {
        @Volatile private var ornek: IlacDb? = null
        fun al(c: Context): IlacDb = ornek ?: synchronized(this) {
            ornek ?: Room.databaseBuilder(c.applicationContext, IlacDb::class.java, "ilacvakti.db")
                .build().also { ornek = it }
        }
    }
}

/** Belirli tarih+saatte alınması gereken ve henüz alınmamış ilaçlar. */
suspend fun IlacDao.bekleyenler(tarih: String, saat: String): List<Ilac> {
    val gun = LocalDate.parse(tarih)
    val alinan = slotKayitlari(tarih, saat).filter { it.durum == Durum.ALINDI }.map { it.ilacId }.toSet()
    return aktifler().filter { it.buGunMu(gun) && saat in it.saatListesi() && it.id !in alinan }
}

suspend fun IlacDao.isaretle(i: Ilac, tarih: String, saat: String, durum: String) =
    kaydet(DozKaydi(ilacId = i.id, ilacAdi = i.ad, doz = i.doz, tarih = tarih, saat = saat,
        durum = durum, islemZamani = System.currentTimeMillis()))
