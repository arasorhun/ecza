# Teknik mimari

## Katmanlar
Compose ekranları -> ViewModel (StateFlow) -> Repository -> Room / DataStore / Nearby

## Klasör yapısı (+ şimdi var, - sonraki aşamalar)
    com/eczadolabi/
    + MainActivity.kt
    + data/        ProfileRepository        - db/ (Room), MedicineRepository, StockRepository
    + pairing/     Invite, NearbyLink
    + ui/          PairingViewModel, Screens - cabinet/, detail/, history/, settings/
    - sync/        değişiklik günlüğü, birleştirme, fotoğraf aktarımı
    - camera/      CameraX, OCR
    - backup/      ZIP dışa/içe aktarma

## Eşleştirme protokolü
1. Ev sahibi 2 dakikalık, tek kullanımlık davet üretir: oturum kimliği + 256 bit sır (QR).
2. Oturum kimliğiyle Nearby yayını yapar; katılan yalnızca onu arar.
3. İki tarafta aynı doğrulama sayısı gösterilir, ikisi de onaylar.
4. Katılan HMAC(sır, rol, cihaz, bağlantı anahtarı) gönderir; ev sahibi süre, tek kullanım ve kanıtı denetler.
5. Ev sahibi kendi kanıtıyla birlikte JSON gönderir; katılan doğrular ve alındı bildirir.

## Eşitleme için veri modeli kararları (aşama 1'den itibaren uygulanmalı)
- Tüm kimlikler UUID. Her kayıtta: oluşturma, değişiklik zamanı, cihaz kimliği, sürüm.
- Stok saklanan bir sayı değil, hareketlerin toplamıdır (giriş, kullanım, düzeltme, iptal).
  "Sayım sonucu 10" gibi düzeltmeler ayrıca kural ister.
- Silme = silindi işareti. Aksi halde eski telefon kaydı geri getirir.
- Sıralama telefon saatine güvenmez: her cihazın artan sıra numarası tutulur.

## Açık konular
- Üye çıkarma: sunucu olmadığından çıkarılan telefondaki eski veri geri alınamaz; yalnızca
  yeni eşitleme engellenir. Diğer telefonlar çıkarmayı eşitlenince öğrenir.
- Yedek başka telefona yüklenince yeni cihaz kimliği üretilmelidir; yoksa iki telefon aynı kimliği taşır.
- "Kutu adedi" ile "her kutu ayrı kayıt" (şartname 5.2) netleşmeli. Öneri: her fiziksel kutu bir kayıt.
- Google Play Hizmetleri olmayan telefonlarda Nearby çalışmaz.
- Google Play yayını öncesinde güncel targetSdk şartı kontrol edilmeli.
