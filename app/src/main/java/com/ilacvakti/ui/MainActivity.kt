package com.ilacvakti.ui

import android.Manifest
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.ilacvakti.alarm.AlarmPlanlayici
import com.ilacvakti.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val yenile = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch(Dispatchers.IO) { AlarmPlanlayici.sonrakiniKur(applicationContext) }
        setContent { IlacTema { AnaEkran(yenile.intValue) } }
    }

    override fun onResume() { super.onResume(); yenile.intValue++ }
}

private val TR = Locale("tr", "TR")
private data class GunDoz(val ilac: Ilac, val saat: String, val kayit: DozKaydi?)

@Composable
private fun AnaEkran(yenile: Int) {
    val c = LocalContext.current
    val dao = remember { IlacDb.al(c).dao() }
    val scope = rememberCoroutineScope()
    val ilacAkis = remember { dao.tumuAkis() }
    val ilaclar by ilacAkis.collectAsStateWithLifecycle(emptyList())

    var simdi by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { simdi = LocalDateTime.now(); delay(1000) } }
    val bugun = simdi.toLocalDate()
    val kayitAkis = remember(bugun) { dao.gunKayitlari(bugun.toString()) }
    val kayitlar by kayitAkis.collectAsStateWithLifecycle(emptyList())

    val dozlar = ilaclar.filter { it.buGunMu(bugun) }.flatMap { i ->
        i.saatListesi().map { s -> GunDoz(i, s, kayitlar.find { it.ilacId == i.id && it.saat == s }) }
    }.sortedBy { it.saat }
    val alinanSayi = dozlar.count { it.kayit?.durum == Durum.ALINDI }
    val siradaki = dozlar.firstOrNull {
        it.kayit?.durum != Durum.ALINDI && LocalTime.parse(it.saat).isAfter(simdi.toLocalTime())
    }

    var ekleAcik by remember { mutableStateOf(false) }
    var silinecek by remember { mutableStateOf<Ilac?>(null) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { ekleAcik = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("İlaç ekle", fontSize = 20.sp) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
    ) { ic ->
        LazyColumn(
            Modifier.fillMaxSize().padding(ic),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(bugun.format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)),
                    fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
                Text(simdi.format(DateTimeFormatter.ofPattern("HH:mm:ss")), fontSize = 48.sp,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            item { IzinUyarilari(yenile) }
            item { SiradakiKart(siradaki, simdi, alinanSayi, dozlar.size) }
            if (dozlar.isNotEmpty()) item {
                Text("Bugünkü ilaçlar", fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground)
            }
            items(dozlar, key = { "${it.ilac.id}-${it.saat}" }) { d ->
                DozSatiri(d, simdi.toLocalTime()) {
                    scope.launch(Dispatchers.IO) { dao.isaretle(d.ilac, bugun.toString(), d.saat, Durum.ALINDI) }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("İlaçlarım", fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground)
                if (ilaclar.isEmpty()) Text("Henüz ilaç eklenmedi. Sağ alttaki “İlaç ekle” ile başlayın.",
                    fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
            }
            items(ilaclar, key = { "i${it.id}" }) { i ->
                Card(shape = RoundedCornerShape(20.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(i.ad, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text("${i.doz} • ${i.aclik}", fontSize = 18.sp)
                            Text("Saatler: ${i.saatListesi().joinToString(", ")}", fontSize = 18.sp)
                        }
                        IconButton(onClick = { silinecek = i }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Filled.Delete, "Sil", tint = Kirmizi)
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        AlarmPlanlayici.denemeKur(c)
                        Toast.makeText(c, "Deneme alarmı 1 dakika sonra çalacak", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                ) { Text("1 dakika sonra deneme alarmı çal", fontSize = 18.sp) }
            }
        }
    }

    if (ekleAcik) IlacEkleDialog(kapat = { ekleAcik = false }) { yeni ->
        ekleAcik = false
        scope.launch(Dispatchers.IO) { dao.ekle(yeni); AlarmPlanlayici.sonrakiniKur(c.applicationContext) }
    }
    silinecek?.let { i ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("${i.ad} silinsin mi?", fontSize = 22.sp) },
            text = { Text("İlacın tüm alarmları iptal edilir. Geçmiş kayıtları korunur.", fontSize = 18.sp) },
            confirmButton = {
                TextButton(onClick = {
                    silinecek = null
                    scope.launch(Dispatchers.IO) {
                        dao.sil(i)
                        i.saatListesi().forEach { AlarmPlanlayici.erteleIptal(c, it) }
                        AlarmPlanlayici.sonrakiniKur(c.applicationContext)
                    }
                }) { Text("Sil", fontSize = 20.sp, color = Kirmizi) }
            },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç", fontSize = 20.sp) } },
        )
    }
}

@Composable
private fun SiradakiKart(d: GunDoz?, simdi: LocalDateTime, alinan: Int, toplam: Int) {
    Card(shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val renk = MaterialTheme.colorScheme.onPrimaryContainer
            if (toplam > 0) {
                Text("$alinan/$toplam ilaç alındı", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = renk)
                LinearProgressIndicator(
                    progress = { alinan.toFloat() / toplam },
                    modifier = Modifier.fillMaxWidth().height(14.dp),
                )
            }
            when {
                toplam > 0 && alinan == toplam ->
                    Text("Bugünkü tüm ilaçlarınızı aldınız.", fontSize = 22.sp, color = renk)
                d != null -> {
                    val kalan = Duration.between(simdi.toLocalTime(), LocalTime.parse(d.saat))
                    Text("Sıradaki: ${d.ilac.ad}", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = renk)
                    Text("Saat ${d.saat} • ${d.ilac.doz}", fontSize = 22.sp, color = renk)
                    Text("Kalan süre: %d sa %02d dk %02d sn".format(
                        kalan.toHours(), kalan.toMinutes() % 60, kalan.seconds % 60), fontSize = 22.sp, color = renk)
                }
                toplam > 0 -> Text("Bugün için saati gelmemiş ilaç kalmadı.", fontSize = 22.sp, color = renk)
                else -> Text("Bugün planlı ilaç yok.", fontSize = 22.sp, color = renk)
            }
        }
    }
}

@Composable
private fun DozSatiri(d: GunDoz, simdi: LocalTime, aldim: () -> Unit) {
    val gecti = LocalTime.parse(d.saat).isBefore(simdi)
    val (renk, yazi, ikon) = when {
        d.kayit?.durum == Durum.ALINDI -> Triple(Yesil, "Alındı", Icons.Filled.CheckCircle)
        d.kayit?.durum == Durum.ERTELENDI -> Triple(Turuncu, "Ertelendi", Icons.Filled.Refresh)
        gecti -> Triple(Kirmizi, "Saati geçti", Icons.Filled.Warning)
        else -> Triple(Gri, "Bekliyor", Icons.Filled.DateRange)
    }
    Card(shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ikon, null, tint = renk, modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${d.saat}  ${d.ilac.ad}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(yazi, fontSize = 18.sp, color = renk, fontWeight = FontWeight.SemiBold)
            }
            if (d.kayit?.durum != Durum.ALINDI)
                Button(onClick = aldim, colors = ButtonDefaults.buttonColors(containerColor = Yesil),
                    modifier = Modifier.heightIn(min = 52.dp)) { Text("Aldım", fontSize = 18.sp, color = Color.White) }
        }
    }
}

@Composable
private fun IzinUyarilari(yenile: Int) {
    val c = LocalContext.current
    var bildirimTik by remember { mutableIntStateOf(0) }
    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bildirimTik++ }
    val pkt = Uri.parse("package:${c.packageName}")
    val sorunlar = remember(yenile, bildirimTik) { buildList<Pair<String, () -> Unit>> {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED)
            add("Bildirim izni kapalı" to { izinIste.launch(Manifest.permission.POST_NOTIFICATIONS) })
        if (Build.VERSION.SDK_INT >= 31 && !AlarmPlanlayici.tamIzinVar(c))
            add("Zamanında alarm izni kapalı" to {
                c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkt)) })
        if (Build.VERSION.SDK_INT >= 34 &&
            !c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
            add("Tam ekran alarm izni kapalı" to {
                c.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkt)) })
        if (!c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName))
            add("Pil optimizasyonu alarmı geciktirebilir" to {
                @Suppress("BatteryLife")
                c.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkt)) })
    } }
    if (sorunlar.isEmpty()) return
    Card(shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE9E6))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, null, tint = Kirmizi, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(8.dp))
                Text("Alarm düzgün çalışmayabilir", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Kirmizi)
            }
            sorunlar.forEach { (yazi, duzelt) ->
                Text(yazi, fontSize = 18.sp, color = Color(0xFF410E0B))
                Button(onClick = duzelt, colors = ButtonDefaults.buttonColors(containerColor = Kirmizi),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Düzelt", fontSize = 18.sp) }
            }
        }
    }
}

@Composable
private fun IlacEkleDialog(kapat: () -> Unit, kaydet: (Ilac) -> Unit) {
    val c = LocalContext.current
    var ad by remember { mutableStateOf("") }
    var doz by remember { mutableStateOf("1 tablet") }
    var aclik by remember { mutableStateOf("Tok karnına") }
    var notlar by remember { mutableStateOf("") }
    val saatler = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = kapat,
        title = { Text("Yeni ilaç", fontSize = 24.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(ad, { ad = it }, label = { Text("İlaç adı") }, singleLine = true)
                OutlinedTextField(doz, { doz = it }, label = { Text("Doz (ör. 1 tablet)") }, singleLine = true)
                Text("Kullanım", fontSize = 18.sp)
                listOf("Aç karnına", "Tok karnına", "Farketmez").forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = aclik == s, onClick = { aclik = s })
                        Text(s, fontSize = 18.sp)
                    }
                }
                Text("Saatler: " + if (saatler.isEmpty()) "henüz yok" else saatler.sorted().joinToString(", "),
                    fontSize = 18.sp)
                OutlinedButton(onClick = {
                    TimePickerDialog(c, { _, h, m ->
                        val s = "%02d:%02d".format(h, m); if (s !in saatler) saatler.add(s)
                    }, 8, 0, true).show()
                }) { Text("Saat ekle", fontSize = 18.sp) }
                if (saatler.isNotEmpty()) TextButton(onClick = { saatler.clear() }) { Text("Saatleri temizle") }
                OutlinedTextField(notlar, { notlar = it }, label = { Text("Not (isteğe bağlı)") })
            }
        },
        confirmButton = {
            TextButton(enabled = ad.isNotBlank() && saatler.isNotEmpty(), onClick = {
                kaydet(Ilac(ad = ad.trim(), doz = doz.trim(), aclik = aclik, notlar = notlar.trim(),
                    saatler = saatler.sorted().joinToString(","), baslangic = LocalDate.now().toString()))
            }) { Text("Kaydet", fontSize = 20.sp) }
        },
        dismissButton = { TextButton(onClick = kapat) { Text("Vazgeç", fontSize = 20.sp) } },
    )
}
