package com.ilacvakti.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ilacvakti.data.*
import com.ilacvakti.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val tarih = intent.getStringExtra(AlarmPlanlayici.EXTRA_TARIH) ?: LocalDate.now().toString()
        val saat = intent.getStringExtra(AlarmPlanlayici.EXTRA_SAAT) ?: ""
        val deneme = intent.getBooleanExtra(AlarmPlanlayici.EXTRA_DENEME, false)
        setContent { IlacTema { AlarmEkrani(tarih, saat, deneme) { kapat() } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent); recreate()
    }

    private fun kapat() {
        startService(Intent(this, AlarmService::class.java).setAction(AlarmService.ACT_DURDUR))
        finish()
    }
}

@Composable
private fun AlarmEkrani(tarih: String, saat: String, deneme: Boolean, kapat: () -> Unit) {
    val c = LocalContext.current
    val dao = remember { IlacDb.al(c).dao() }
    val scope = rememberCoroutineScope()
    var ilaclar by remember { mutableStateOf<List<Ilac>?>(null) }
    LaunchedEffect(Unit) {
        ilaclar = if (deneme || saat.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            val gun = LocalDate.parse(tarih)
            dao.aktifler().filter { it.buGunMu(gun) && saat in it.saatListesi() }
        }
    }
    val kayitAkis = remember { dao.gunKayitlari(tarih) }
    val kayitlar by kayitAkis.collectAsStateWithLifecycle(emptyList())
    val liste = ilaclar ?: return
    val alinan = kayitlar.filter { it.saat == saat && it.durum == Durum.ALINDI }.map { it.ilacId }.toSet()
    val bekleyen = liste.filter { it.id !in alinan }
    val hepsiAlindi = !deneme && liste.isNotEmpty() && bekleyen.isEmpty()

    LaunchedEffect(hepsiAlindi) {
        if (hepsiAlindi) { AlarmPlanlayici.erteleIptal(c, saat); delay(1800); kapat() }
    }

    val zil = rememberInfiniteTransition(label = "zil")
    val aci by zil.animateFloat(-14f, 14f,
        infiniteRepeatable(tween(280), RepeatMode.Reverse), label = "aci")

    val baslik = when {
        deneme -> "Deneme alarmı"
        liste.isEmpty() -> "Bu saatte bekleyen ilaç yok"
        else -> liste.joinToString(", ") { it.ad } + " içme vakti!"
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .systemBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Notifications, null,
            Modifier.size(96.dp).rotate(if (hepsiAlindi) 0f else aci),
            tint = MaterialTheme.colorScheme.primary)
        Text(baslik, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
        if (saat.isNotEmpty() && !deneme)
            Text("Saat $saat", fontSize = 24.sp, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (deneme) item {
                Text("Bu bir denemedir. Alarm sistemi çalışıyor. İlaç geçmişine kaydedilmez.",
                    fontSize = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onBackground)
            }
            if (hepsiAlindi) item {
                Text("Bu saatteki tüm ilaçlarınızı aldınız.", fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, color = Yesil, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
            }
            items(liste, key = { it.id }) { ilac ->
                val alindi = ilac.id in alinan
                Card(shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(ilac.ad, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Doz: ${ilac.doz} (${ilac.tur})", fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Kullanım: ${ilac.aclik}", fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (ilac.notlar.isNotBlank()) Text(ilac.notlar, fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(4.dp))
                        if (alindi) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, tint = Yesil, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Alındı", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Yesil)
                        } else BuyukButon("İlacımı aldım", Yesil) {
                            scope.launch(Dispatchers.IO) { dao.isaretle(ilac, tarih, saat, Durum.ALINDI) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        if (!deneme && bekleyen.isNotEmpty()) {
            BuyukButon("5 dakika sonra hatırlat", Turuncu) {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        bekleyen.forEach { dao.isaretle(it, tarih, saat, Durum.ERTELENDI) }
                    }
                    AlarmPlanlayici.erteleKur(c, tarih, saat, 5)
                    kapat()
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        BuyukButon("Alarmı sustur", Gri) { kapat() }
    }
}
