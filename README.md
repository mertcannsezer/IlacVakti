# İlaç Vaktim

Dede için çevrimdışı ilaç takip ve alarm uygulaması (Kotlin, Jetpack Compose, Room).

## Bölüm 1 (bu sürüm, v0.1.0)
- İlaç ekleme (ad, doz, aç/tok, birden fazla saat, not) ve silme
- Ana ekran: tarih, canlı saat, sıradaki ilaç ve geri sayım, "3/5 ilaç alındı" göstergesi,
  bugünkü dozlar (Alındı / Bekliyor / Saati geçti / Ertelendi, renk + yazı + ikon)
- Alarm: AlarmManager.setAlarmClock (Doze'da da çalar), alarm ses kanalı, titreşim,
  Türkçe sesli okuma ("[İlaç] içme vakti!"), tam ekran alarm ekranı, kilit ekranında açılır
- Aynı saatteki ilaçlar tek alarmda, her biri için ayrı "İlacımı aldım"
- 5 dk erteleme (aynı doz için tek erteleme), alarmı sustur, 5 dk sonra otomatik susma
- Yeniden başlatma / saat değişimi / güncelleme sonrası alarm yeniden kurulur
- İzin uyarıları ve "Düzelt" butonları, 1 dakika sonra deneme alarmı
- İnternet izni yok; tüm veriler telefonda

## Derleme
GitHub'a yüklenince `.github/workflows/derle.yml` otomatik çalışır ve APK'yı
Releases bölümüne `IlacVaktim.apk` olarak koyar. Her sürüm aynı anahtarla imzalanır,
yeni APK eskisinin üstüne verileri silmeden kurulur.
