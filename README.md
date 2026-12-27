# Ecza Dolabım 0.8.4

Aile dolabı oluşturma, ilaç ekleme/listeleme/düzenleme/silme, arama, canlı kamerayla kutu okuma ve eşleştirme denemesi.
Android 8.0+ ve Google Play Hizmetleri gerekir. Eşleştirme için Bluetooth açık olmalı.

## APK nasıl alınır?

### A) GitHub ile (bilgisayarda kurulum gerekmez)
1. github.com'da yeni bir depo açın (özel olabilir).
2. Bu klasörün İÇİNDEKİLERİ, gizli `.github` klasörü dahil, depoya yükleyin.
3. "Actions" sekmesinde "APK" işinin bitmesini bekleyin.
4. İşin sayfasındaki "Artifacts" bölümünden APK'yı indirin (zip içinde gelir).

`.github` yüklenmediyse: "Add file > Create new file", ad olarak
`.github/workflows/apk.yml` yazıp dosyanın içeriğini yapıştırın.

### B) Android Studio ile
Klasörü açın, eşitleme bitince Build > Build APK(s).

## Kurulum
APK'yı iki telefona da kopyalayıp açın; "bilinmeyen kaynaklardan yükleme" iznini verin.
0.1 kuruluysa bir kez kaldırın. Sonraki sürümler sabit test anahtarı (`app/debug.keystore`) sayesinde
üzerine kurulur ve kayıtlar kalır. Bu anahtar yayın için kullanılmaz; depoyu "Private" yapın.

## Kullanım
1. İki telefonda da dolabınızı oluşturun, sağ üstteki kişi simgesine dokunun.
2. Birinci: "Aile üyesi ekle". İkinci: "QR ile aileye katıl".
3. İki ekrandaki sayı aynıysa ikisinde de "Onayla".

Test adımları: `docs/TEST_PLANI.md`. Mimari: `docs/MIMARI.md`.
