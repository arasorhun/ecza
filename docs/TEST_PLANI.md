# İki gerçek telefonda test

Her senaryoda: Bluetooth açık, mobil veri KAPALI. Android 12 ve öncesinde Konum da açık olsun.

| No | Senaryo | Beklenen | Sonuç | Telefonlar / Android sürümü |
|----|---------|----------|-------|------------------------------|
| 1 | İkisi aynı Wi-Fi'de (modemin internet kablosu çıkık) | Veri ikinci telefonda görünür | | |
| 2 | Wi-Fi açık ama hiçbir ağa bağlı değil | Veri görünür | | |
| 3 | Wi-Fi kapalı, yalnız Bluetooth | Veri görünür ya da anlaşılır hata | | |
| 4 | Uçak modu, sonra Bluetooth ve Wi-Fi elle açık | Veri görünür | | |
| 5 | QR 2 dakikadan uzun bekletilir | "Süresi doldu" | | |
| 6 | Kullanılmış QR'ın fotoğrafı tekrar okutulur | Bağlanamaz | | |
| 7 | Bir telefonda "İptal" | İkisi de takılı kalmaz | | |
| 8 | Aktarım/onay sırasında uygulama kapatılır | Diğerinde "Bağlantı koptu" veya onay hatası | | |
| 9 | 1. ve 2. telefonun rolleri değiştirilir | Aynı sonuç | | |
| 10 | Ekran karanlık temada | QR okunur | | |

Her senaryo için bağlantı süresini de not edin. Hata olursa ekrandaki mesajı aynen yazın.

## Aşama 1 testleri
1. Dolap oluştur, uygulamayı kapatıp aç: dolap duruyor.
2. Yalnız adla ilaç ekle; sonra doz ve biçim ekleyip düzenle.
3. "agri" yazınca "Ağrı Kesici" bulunuyor.
4. İlacı sil (onay sorulmalı); uygulama yeniden açılınca geri gelmiyor.
5. Uçak modunda 2–4 aynen çalışıyor.
6. Bluetooth kapalıyken "Aile üyesi ekle": açma isteği ya da uyarı çıkıyor.

## Kamera testleri (0.3)
1. 0.2 üzerine kurulunca eski ilaçlar duruyor.
2. İnternet kapalıyken kutuyu tutunca ad, doz ve resim geliyor.
3. Kutu çevrilip tarih gösterilince SKT doluyor.
4. Kaydedilen ilacın yanında kutu resmi görünüyor.
5. Kamera izni reddedilince elle ekleme çalışıyor.
6. Beş farklı kutu deneyip yanlış okunan adları not edin.
