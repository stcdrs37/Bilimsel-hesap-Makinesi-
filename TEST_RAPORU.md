# CG Hesap — Orijinal OS 3.80 Uyum, Doğrulama ve Optimizasyon Raporu

**Derleme Durumu:** `compile_applet` (Gradle Debug APK) **BAŞARILI**  
**Test Paketi (`gradle :app:testDebugUnitTest`):** **29 / 29 BAŞARILI** (0 Hata, 0 Başarısız, 0 Atlanan)

## 1. Orijinal OS 3.80 Birebir Sistem & Ekran (OSD) Doğrulaması

1. **Birebir 23 Resmi OS 3.80 Ana Menü Uygulaması (`1–9`, `A–N`):**
   - `1` Run-Matrix · `2` Statistics · `3` eActivity · `4` Spreadsheet · `5` Graph · `6` Dyna Graph · `7` Table · `8` Recursion · `9` Conic Graphs · `A` Equation · `B` Program · `C` Financial · `D` E-CON4 · `E` Link · `F` Memory · `G` System · `H` Python · `I` Geometry · `J` Picture Plot · `K` 3D Graph · `L` Prob Sim · `M` Conversion · `N` **Distribution** (Normal, Student-t, χ², Binomial, Poisson).
   - Orijinal cihazda bulunmayan tüm fazlalıklar kaldırıldı: **Camera OCR** (`CAMERA` izni + CameraX bağımlılıkları dahil), **PatternFinder** uygulaması, Run-Matrix satır içi `Shape(...)` kartı, System içindeki `5s İŞ` ve `10 Bip` geliştirici düğmeleri.
2. **Orijinal OS 3.80 LCD OSD Yerleşimi:**
   - **Üst Durum Çubuğu (`LcdStatusBar`):** Sol tarafta parçalı pil göstergesi + `Math/Line` + `Deg/Rad/Gra` + `Norm1` + `d/c` + `Real/a+bi` (+ `S`/`A`/`A-L`/`EXAM` göstergeleri); sağda etkin mod başlığı.
   - **Ana Menü (`MainMenuLcdGrid`):** 4×3 görünür simge ızgarası, sağ üst kısayol etiketi (`1..N`), `#1D56C8` aktif seçim vurgusu, sağ kaydırma çubuğu, alt durum şeridi ve **orijinal cihazdaki gibi sahte F1–F6 alt çubuğu olmadan** temiz görünüm.
   - **Graph (`Graph Func :Y=`):** `Y1..Y6` fonksiyon satırları, sağda `[—]` renkli çizgi göstergesi, `SELECT | DELETE | TYPE | V-WIN | INIT | DRAW` alt tuşları; grafik çiziminde tam **6 modlu G-Solv alt menüsü** (`ROOT | MAX | MIN | Y-ICPT | ISCT | ∫dx`).
   - **Run-Matrix:** 2 sayfalı yumuşak tuş çubuğu (`F6: ▷ / ◁` ile `JUMP | DEL | MAT | MATH | BASE | ▷` ↔ `d/dx | ∫dx | Σ( | log | Abs | ◁`).
   - **System Manager:** Orijinal `CNTRST | POWER | LANG | VER (OS 03.80) | RESET | EXAM` sekmeleri.
   - **Distribution (Slot N):** Normal, Student-t, Ki-Kare (χ²), Binom ve Poisson PDF/CDF/Inv hesapları.

## 2. Test Paketleri Özeti

| Test Sınıfı | Test Sayısı | Durum | Kapsam |
|---|---|---|---|
| `FullKeysAndFeaturesAuditTest` | 7 | GEÇTİ (7/7) | Tüm 50 fiziksel/yumuşak/D-Pad tuşu + orta OK Compose UI tıklama testi, Normal / SHIFT / ALPHA / ALPHA-LOCK (`A..Z` eksiksiz), 20+ tuş dizisi ifadesi, tüm 23 resmi OS 3.80 uygulaması (6 modlu G-Solv, 5 modlu Distribution, 2 sayfalı Run-Matrix, System OS 03.80), **23 uygulamanın ve tüm katmanların tamamında sıfır Android IME doğrulaması**, 2B/3B grafik asimptot & performans testi |
| `KeyMapAndRobolectricCujTest` | 6 | GEÇTİ (6/6) | `KEYMAP.md` ↔ `KeyMap.kt` %100 birebir doğrulama, çevrimdışı manifest (`INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA` izinleri YOK) + sıfır harici marka kontrolü, 23 resmi OS 3.80 kısayol (`1–9`, `A–N`), Room CRUD + `.cgbackup`, D-Pad navigasyonu, Sınav Modu |
| `MathEngineAndMxParserCrossValidationTest` | 6 | GEÇTİ (6/6) | 55 basamak `BigDecimal`, kesir/köklü sadeleştirme, `1000!`, **2050 rastgele ifade mXparser çapraz doğrulaması** |
| `ScientificModulesTest` | 7 | GEÇTİ (7/7) | Karmaşık sayılar, 50×50 matris/LU/QR/Cholesky/Özdeğer/RREF, vektörler, türev/limit/integral/FFT, doğrusal/polinom/solver/RK4 ODE/Simplex, istatistik/dağılım/testler, finans TVM/amortisman/NPV/IRR/KDV, 17 birim kategorisi + mol kütlesi, taban/mantık, tarih, tablo, olasılık, BASIC, MicroPython+Turtle, 2B/3B grafik |
| `PatternGeometryVisionTest` | 3 | GEÇTİ (3/3) | Çekirdek motor birim testleri (geometri & dizi matematiği) |

## 3. Ekran, Klavye ve Grafik Optimizasyonları

1. **Sıfır Android Sistem Klavyesi (IME):** Tüm 23 uygulama ve katmanlarda `BasicTextField` tamamen kaldırıldı (`hasSetTextAction() == 0`), `AndroidManifest.xml` üzerinde `stateAlwaysHidden|adjustNothing` etkinleştirildi.
2. **Karbon Fiber Gövde GPU Shader Önbellekleme (`MainActivity.kt`):** `.drawWithCache` + `ShaderBrush(ImageShader(..., TileMode.Repeated))` ile tek GPU çizim çağrısı.
3. **2B & 3B Grafik Örnekleme Memoization + Asimptot Koruması (`LcdCanvasViews.kt`, `GraphEngine.kt`):** Örnekleme `Canvas` dışına (`remember`) alındı, düşey asimptot sıçrama koruması ve yeniden kullanılabilir `HashMap` eklendi.
