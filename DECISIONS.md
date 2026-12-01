# Mühendislik ve Mimari Kararlar (DECISIONS)

- **Namespace & ApplicationId:** Şablon uyumluluğu için `namespace = "com.example"` korundu; benzersiz `applicationId = "com.aistudio.cghesap.vxkrmq"` atandı.
- **Sıfır Casio Markası:** Tüm çerçeve etiketleri (`CG HESAP` / `CG-500 PRO`), menü ikonları, hata mesajları ve kaynak dosyaları %100 özgün vektör ve Türkçe/İngilizce metinlerle sıfırdan oluşturuldu.
- **Donanım Tuş Rengi (DEL & AC/ON):** Referans donanım fotoğraflarıyla birebir uyum için `DEL` ve `AC/ON` tuşları kobalt mavi, `EXE` tuşu beyaz gövde üzerinde mavi etiketli, SHIFT alt etiketleri altın sarısı, ALPHA alt etiketleri pembe-kırmızı olarak tasarlandı.
- **Tam Çevrimdışı Garanti:** `AndroidManifest.xml` içinde `INTERNET` ve `ACCESS_NETWORK_STATE` izinleri `tools:node="remove"` ile kesin olarak kaldırıldı; kullanılmayan ağ/Firebase bağımlılıkları kapatıldı.
- **Şekil Tanımada Saf Kotlin (OpenCV AAR yerine):** 60–80 MB boyutundaki yerel OpenCV AAR paketi yerine, <20 KB saf Kotlin Otsu eşikleme + Monotone-Chain Dışbükey Zarf (Convex Hull) + Ramer-Douglas-Peucker (`approxPolyDP`) + dairesellik/açı sınıflandırıcı yazıldı; böylece APK boyutu düşük tutuldu ve JVM birim testleri doğrudan sentetik görüntülerle çalıştırılabilir hale geldi.
- **Android Photo Picker:** Google Play politika uyumu için geniş depolama izinleri (`READ_EXTERNAL_STORAGE`/`READ_MEDIA_IMAGES`) yerine izinsiz `ActivityResultContracts.PickVisualMedia` kullanıldı; `CAMERA` izni yalnızca canlı kamera açıldığında istenir ve reddedilirse galeri seçiciye düşer.
- **5 Saatlik Uzun Hesap Mimarisi:** `LongComputeService` (`foregroundServiceType="dataSync"`) + `ResumableComputeEngine` ile her adımda Room veritabanına JSON checkpoint kaydedilir; işlem kesilse bile kaldığı adımdan devam eder.
- **Ses Sentezi:** Harici büyük MP3/OGG dosyaları yerine çalışma zamanında saf 16-bit PCM WAV üreten ve `SoundPool` ile sıfır gecikmeli çalan 10 farklı bip profili (`BeepPlayer`) kullanıldı.
- **Doğrulama Motoru (mXparser):** `MathParser.org-mXparser` yalnızca `testImplementation` kapsamına eklendi; üretim APK'sına dahil edilmedi (ticari lisans uyarısı `README.md` içinde belirtildi).
- **Özel Adaptive Launcher İkonu:** Android 8+ uyumlu vektör adaptive ikon + mdpi–xxxhdpi PNG fallback seti oluşturuldu.
