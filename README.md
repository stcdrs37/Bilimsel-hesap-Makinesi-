# CG Hesap (CG-500 PRO)

**CG Hesap**, renkli grafik hesap makinesi iş akışını (384×216 mantıksal 16:9 renkli LCD + 54 tuşlu fiziksel donanım tuş takımı + dairesel metalik D-Pad + 24 Ana Menü uygulaması) Android'e (Kotlin + Jetpack Compose) taşıyan, **%100 çevrimdışı** bilimsel ve grafik hesap makinesi uygulamasıdır.

## Öne Çıkan Özellikler
- **Hassas Hesaplama Motoru:** 55 basamak iç `BigDecimal` hassasiyet (`0.1 + 0.2 = 0.3`), `±10^999` aralık, kesin kesir (`BigRational`) ve köklü/π sembolik sadeleştirme (`√12 = 2√3`, `sin(60°) = √3/2`, `S↔D`), 10.000!'e kadar bignum faktöriyel.
- **24 Ana Menü Uygulaması:** Run-Matrix, Statistics, eActivity, Spreadsheet, Graph (2D + Trace + G-Solve), Dyna Graph, Table, Recursion, Conic Graphs, Equation (Doğrusal/Polinom/Genel/RK4 ODE/Simplex), Program (CG-BASIC), Financial (TVM/Amortisman/NPV/IRR/KDV/Kur), E-CON4, Link (`.cgbackup` JSON & PNG), Memory, System (Sınav Modu + 10 Bip Test + 5s Uzun Hesap), Geometry (2B/3B + `Shape(...)` satır içi önizleme), Picture Plot, 3D Graph, MicroPython (Turtle dahil), Prob Sim, Conversion (17 kategori + CODATA 2022 + Mol Kütlesi + Tarih), Kamera OCR & Şekil Tanıma, Örüntü/Dizi Bulucu.
- **Tamamen Çevrimdışı:** Uygulama manifestinde `INTERNET` izni yoktur (`tools:node="remove"`). OCR için gömülü ML Kit Latin modeli, şekil tanıma için saf Kotlin Otsu + Convex Hull + Ramer-Douglas-Peucker algoritması kullanılır.
- **5 Saatlik Uzun Hesap Servisi:** `LongComputeService` (`dataSync` Foreground Service) ile Room tabanlı periyodik checkpoint, CPU sınırlandırma ve pil <%10 uyarısı.
- **Erişilebilirlik & Ses:** 10 sentezlenmiş PCM bip tonu (`SoundPool`), sessiz/DND uyumu, dokunsal titreşim, Okabe-Ito renk körü dostu grafik paleti, yüksek kontrast LCD ve büyük tuş modu.

## Derleme ve Test Komutları
```bash
# Debug APK derleme
gradle :app:assembleDebug

# Tüm JVM ve Robolectric testlerini çalıştırma
gradle :app:testDebugUnitTest
```

## Lisans Notu (mXparser)
`org.mariuszgromada.math:MathParser.org-mXparser` kütüphanesi **yalnızca geliştirme/doğrulama testlerinde (`testImplementation`)** çapraz doğrulama amacıyla kullanılmaktadır ve yayınlanan APK paketine dahil edilmez. Ticari projelerde mXparser'ı üretim bağımlılığı olarak eklemek isterseniz mXparser ticari lisans koşullarını inceleyiniz.
