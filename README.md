# Ecza Dolabım – Eşleştirme prototipi (0.1)

İki Android telefon arasında internetsiz QR eşleştirme ve örnek JSON aktarımı
(şartname, bölüm 17). Android 8.0+ ve Google Play Hizmetleri gerekir.

**Durum: kaynak kod henüz Android için derlenmedi ve telefonda denenmedi.**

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
Her GitHub derlemesi farklı bir test anahtarıyla imzalanır; yeni sürümden önce eskisini kaldırın.

## Kullanım
1. İki telefonda da bir ad kaydedin.
2. Birinci: "Aile üyesi ekle". İkinci: "QR ile aileye katıl".
3. İki ekrandaki sayı aynıysa ikisinde de "Onayla".

Test adımları: `docs/TEST_PLANI.md`. Mimari: `docs/MIMARI.md`.
