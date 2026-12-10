package com.ilacvakti.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val KoyuYesil = Color(0xFF14532D)
val Yesil = Color(0xFF1F7A4D)
val AcikYesil = Color(0xFFDDF3E4)
val Turuncu = Color(0xFFC25E00)
val Kirmizi = Color(0xFFB3261E)
val Gri = Color(0xFF5F6368)

@Composable
fun IlacTema(icerik: @Composable () -> Unit) {
    val sema = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF7EDCA6), onPrimary = Color(0xFF00391C),
        primaryContainer = Color(0xFF1F4D33), onPrimaryContainer = AcikYesil,
        background = Color(0xFF0E1712), onBackground = Color(0xFFE6F2EA),
        surface = Color(0xFF15221A), onSurface = Color(0xFFE6F2EA),
    ) else lightColorScheme(
        primary = Yesil, onPrimary = Color.White,
        primaryContainer = AcikYesil, onPrimaryContainer = KoyuYesil,
        background = Color.White, onBackground = Color(0xFF10241A),
        surface = Color(0xFFF4FAF6), onSurface = Color(0xFF10241A),
    )
    MaterialTheme(colorScheme = sema, content = icerik)
}

/** Yaşlı kullanıcı için büyük, tam genişlik buton. */
@Composable
fun BuyukButon(yazi: String, renk: Color, modifier: Modifier = Modifier, tikla: () -> Unit) {
    Button(
        onClick = tikla,
        modifier = modifier.fillMaxWidth().heightIn(min = 68.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = renk, contentColor = Color.White),
    ) { Text(yazi, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}
