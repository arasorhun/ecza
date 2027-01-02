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

## Eşitleme testleri (0.5)
İki telefona da 0.5 kurulur, 0.4'ten kalan aile bir kez yeniden bağlanır (yönetici "Aile üyesi ekle", üye "QR ile aileye katıl"). Uygulama iki telefonda açık olmalı.
1. Aynı Wi-Fi, Bluetooth kapalı: katılma çalışıyor.
2. Wi-Fi kapalı, Bluetooth açık: katılma çalışıyor.
3. Her iki telefonda birer ilaç ekle: en geç yarım dakikada ikisinde de görünüyor (1 ve 2 için ayrı ayrı).
4. Bir telefonda düzenle, diğerinde sil: ikisine de yansıyor.
5. Bir telefonda uygulama kapalıyken ekle, sonra aç: eksik kayıt geliyor.
6. Kutu resmi diğer telefonda görünüyor.
7. "Kutuyu kamerayla okut" 0.5'te de çalışıyor.

## İlaç listesi testleri (0.6)
1. İnternet kapalıyken kutunun karekodunu okut: ad, etken madde, firma ve SKT geliyor.
2. Ad alanına "parol" yaz: öneriler çıkıyor; dokununca alanlar doluyor.
3. SKT'ye 0627 yaz: "06/2027" olarak kaydediliyor.
4. Ayarlar > "Veritabanını güncelle": "Listeniz güncel" ya da güncellendi mesajı (ilk kez gerçek telefonda deneniyor).
5. "Dosyadan yükle" ile indirilen TİTCK Excel'i yükleniyor; yanlış dosyada eski liste korunuyor.
6. Bluetooth'u hızlı ayarlardan açınca Ayarlar'da "açık" görünüyor.

## Kutu, kamera ve yedek testleri (0.7)
İki telefona da 0.7 kurulur (0.6 ile 0.7 birbiriyle eşitlenmez). Silmeden, üzerine kurun.
1. Eski ilaçlar, SKT'leri ve aile bağlantısı duruyor.
2. Küçük karekod: 2x'e basıp biraz uzaktan tutunca (gerekirse görüntüye dokunup) okunuyor.
3. Kayıtlı ilacı açıp farklı tarihli yüzü okutun: "... yerine ..." sorusu çıkıyor, seçilen tarih kaydediliyor.
4. Tarih yüzünü okuturken ilaç adı değişmiyor; "SKT", "LOT" ad olarak önerilmiyor.
5. Dolapta olan ilacı yeniden ekleyin: "Ona kutu olarak ekle" çıkıyor, kartta "2 kutu" yazıyor.
6. Bir kutuyu silin: ilaç kalıyor, diğer kutu duruyor.
7. Eski bir kayıtta "Listeden tamamla": doğru ilaç seçeneklerde, boş alanlar doluyor, farklar soruluyor.
8. Barkodu etiketli kutu: "Bunlardan hangisi?" listesinde doğrusu var.
9. Kutu resminde eller eskisinden az görünüyor.
10. İki telefonda aynı ilaca birer kutu ekleyin: ikisinde de iki kutu da görünüyor.
11. "Yedek al", sonra "Yedekten yükle": hata yok, kayıtlar çiftlenmiyor.
12. Yanlış bir dosya seçince "okunamadı" yazıyor, dolap değişmiyor.

## 0.7.1
1. Eski kayıtta "Listeden tamamla": Tafanex yerine o ilacın kendisi ya da "bulunamadı" çıkıyor.
2. Eczane etiketi kameradayken "sabah akşam" ilaç adı olmuyor.
3. İlaca dokununca detay açılıyor; "İlaç bilgilerini düzenle" resmin altında.
4. Detayda "+ Kutu ekle": tarih seçerek ve kamerayla ekleniyor.
5. Kutuya dokunup tarih değiştirme ve kutu silme çalışıyor; diğer telefona yansıyor.

## 0.8
1. Etiketi gösterince küçük resim değişmiyor; "Resmi yeniden çek" çalışıyor.
2. Detayda "Prospektüsü göster": KT uygulama içinde açılıyor, A+ / A− çalışıyor; ikinci açılış internetsiz.
3. Aramada "ağrı": dolaptaki ağrı kesiciler çıkıyor; "Elimde olmayanları da göster" parasetamol vb. gösteriyor.
4. Ana sayfa, liste ve detay ekranları düzgün görünüyor (karanlık temada da).
5. APK adı EczaDolabim-0.8-debug.apk.

## 0.8.1
1. Kutuyu düz gösterin, sonra eğik çevirin: küçük resim bozulmuyor mu?
2. Yeni eklenen ilaçta detaydaki resme dokunun, iki parmakla büyütün, "Kapat".
3. Listeden tamamlanmış ilaçta prospektüs: biçim tekrar soruluyor mu? "Yeniden seç" çalışıyor mu?
4. Prospektüs hatasında yazan cümle; "Yeniden dene".
5. "TİTCK sayfasında ara" uygulama içinde açılıyor mu, PDF'e dokununca görünüyor mu? Geri tuşu uygulamaya dönüyor mu?
6. Büyük düğmeler ve yazılar: taşan, kesilen yer var mı?
7. Not kutuların altında mı?

## 0.8.2
1. Kamerada "Resmi ben çekeyim": resim net mi, "Bu resmi kullan" sonrası kayıtta o mu görünüyor?
2. Yazı tipi: Türkçe harfler düzgün mü, taşan yer var mı?
3. Detayda "Prospektüsü göster" kaydırmadan görünüyor mu?
4. Flaster: türü "Malzeme" yapınca prospektüs düğmesi ve ilaç sayısı; yeni okutunca tür kendiliğinden geliyor mu?

## 0.8.3
1. Kamera ekranında görüntü hep duruyor mu (karekod dahil)?
2. "Resmi ben çekeyim": çerçeve, "Çek", kırpma sonucu.
3. Büyütülen resimde aşağı/yukarı kaydırınca kapanıyor mu?
4. Yazı tipi (Inter).

## 0.8.4
1. Yazı tipi Roboto.
2. Yeni çekilen resimde kenarlar mavi mi (liste, detay)?
3. Büyütülen resim kısa kaydırmayla kapanıyor mu?

## 0.8.5
1. Kayıtlı ilaçta "Resmi ben çekeyim" ile çekip kaydedin: yeni (mavi kenarlı) resim kalıyor mu?

## 0.8.6
1. "Resmi ben çekeyim" (kutu masada): arka plan siliniyor mu? İlk denemede "silinemedi" derse internet açıkken yeniden.
2. Kutu eldeyken: el de kalıyor mu?
3. Liste ve detayda mavi zemin kalktı mı?

## 0.9.0 (kayıtlar henüz eşitlenmez ve yedeğe girmez)
1. Güncelleme sonrası ilaçlar yerinde mi?
2. "İçtim", "Başkası içti", "İptal et".
3. Malzemede "İçtim" görünmüyor mu?

## 0.9.0.1
- "Başkası içti" → "Diğer (elle yaz)" → "ilker" yazıp kaydet: geçmişte ve listede "İlker" görünmeli.
- Küçük harfle kaydedilmiş eski isimler büyük harfle görünmeli, listede iki kez çıkmamalı.

## 0.9.0.2
- İki telefona da 0.9.0.2 kur (eski sürümle yeni sürüm eşitlenmez).
- İki uygulama da açık ve ekran uyanıkken: QR ile katılanın adı "Başkası içti" listesinde görünmeli.
- Bir telefonda "İçtim": diğerinin geçmişinde görünmeli. "İptal et" de diğerine geçmeli.

## 0.9.0.3 (ev ve kişiler)
- Güncellemeden önce yedek al. İlaçlar yerinde ve "Benim evim"de görünmeli.
- İlaç ekle → "Hangi evde?" → "Diğer" → "babam": üstte Tümü / Benim evim / Babam seçimi çıkmalı.
- Aynı ilacı iki ayrı eve ekle: iki ayrı kart olmalı.
- Ayarlar → İlaç kullananlar → kişi ekle: "Başkası içti"de görünmeli; kaldırınca çıkmalı.
- İki telefona da kur: ev ve kişi diğerine geçmeli.

## 0.9.0.4 (ev ekleme)
- Ana sayfada dolap adına (▾) dokun: ev listesi ve "Yeni dolap ekle" çıkmalı.
- Ayarlar → Evler: ev ekle; boş evi kaldır. İlaç olan evde "Kaldır" olmamalı.
- İki telefona da kur: boş ev diğerine geçmeli, "Başkası içti"de ev adı görünmemeli.

## 0.9.0.5
- Ana sayfa ve listede lacivert dolap kartı; dokununca dolap listesi açılmalı.
- Bildirim iznine "İzin ver". Sessiz "Ecza Dolabım" bildirimi görünmeli.
- A telefonu açık, B arkada: A'da "İçtim"; birkaç dakika sonra B'de görünmeli.
- İkisi de kilitli / arkada: ne kadar sürede geçtiği not edilsin.
- Ayarlar'dan "Arka planda eşitle" kapatılınca bildirim kalkmalı.

## 0.9.0.6
- İlk açılışta izin penceresi: Devam → İzin ver → İzin ver.
- Ayarlar → Eşitleme: eksik izin düğmeleri doğru ekrana götürmeli; tamamlanınca "✓ Gerekli izinler tamam".
- B'de uygulamayı son kullanılanlardan silip A'da "İçtim": B'de bildirim duruyor mu, kayıt geçiyor mu (15 dakikaya kadar).
- B'yi yeniden başlat, uygulamayı açma: bildirim kendiliğinden gelmeli.

## 0.9.1 (kür ve hatırlatma) — iki telefona da kurulmalı
- İlaç detayında "Hatırlatma kur": saat ve tarih seçiciler kayıyor mu; "Evet, kur" demeden hiçbir şey kurulmamalı.
- Saati 2-3 dakika sonraya kur: bildirim "İçtim" / "Atla" ile gelmeli. "İçtim" geçmişe yazmalı.
- Diğer telefonun sahibi seçilirse hatırlatma onun telefonunda çalmalı (önce eşitlenmeli).
- "Kürü sonlandır": hatırlatma gelmemeli.
- Uygulama kapalıyken de çalmalı.

## 0.9.2 (eczane etiketi)
- Etiketli kutuyu okut: "✓ Eczane etiketi okundu" yazmalı.
- Kaydedince hatırlatma ekranı dolu açılmalı; "Evet, kur" demeden kurulmamalı.
- Kayıtlı ilaçta "Eczane etiketinden doldur" aynı ekranı açmalı.
- Etiketteki tarih son kullanma tarihi olarak yazılmamalı.

## 0.9.2.1 (hatırlatma ekranı)
- Etiketteki hasta kayıtlı kişiyse kendiliğinden seçili gelmeli.
- Saate ve tarihe dokununca kaydırmalı seçici küçük pencerede açılmalı; yazılar kesilmemeli.
- "Evet, kur" altta hep görünmeli.

## 0.9.2.2 (çevrilen saat ve tarih)
- Saat ve tarihler ortalı; parmakla çevrilince değişmeli, sayfa kaymamalı.
- Dakika ekranda beşer döner; dokununca açılan pencerede tek tek.

## 0.9.3 (reçete yenileme) — bütün telefonlar güncellenmeli
- Hatırlatma ekranının sonunda "Vazgeç, kurma" görünmeli.
- "Reçete yenileme hatırlat": tarih seç, "Evet, kur". İlaç ekranında kart görünmeli.
- Deneme: tarihi bugün seç, saat 10:00'dan önceyse o gün çalar; yarın seçilirse yarın 10:00'da.
- Bildirimde "Yenilendi" kartı kaldırmalı.

## 0.9.4 (kontakt lens) — bütün telefonlar güncellenmeli
- Yeni kayıtta türü "Lens" seç, kutu ve son kullanma ekle.
- "Lens takibi başlat": takıldığı günü geçmişe çevir; kartta geçen ve kalan gün doğru mu.
- "Yeni lens taktım": tarih bugüne dönmeli, geçmişe yazmalı.
- Deneme bildirimi: 2 haftalık seç, takıldığı günü 13 gün öncesi yap; yarın 10:00'da çalmalı.

## 0.9.4.1 (lens kutusunu okutma)
- Lens kutusunu okut: tür "Lens", son kullanma "EXP 2028-05-31" yazısından gelmeli.
- Kayıtlı lenste tür "Lens" değilse "Bilgileri düzenle"den seçilince takip düğmesi görünmeli.

## 0.9.5 (stok) — bütün telefonlar güncellenmeli
- Lens kaydında "Adet bilgisi gir": kalan 6, her takışta 2 (iki göz) seç. "Yeni lens taktım" deyince 4 olmalı.
- Geçmişten "İptal et" deyince sayı geri gelmeli.
- Kalan 2 olunca ana sayfada "Azalan kutular" altında görünmeli.
- Her kullanım miktarı boşsa "İçtim" sayıyı düşürmemeli.
- Lens ya da hap kutusunu okutunca "Bir kutuda N adet" gelmeli.
- Sayılar diğer telefona geçmeli.
- Lens kutusunun numaralı yüzünü okutunca PWR, BC, DIA gelmeli; kutuyla karşılaştır.

## 0.9.6 (kontrol listesi)
1. Lens kaydında "Bilgileri düzenle" > kamerayla numaralı yüzü okut > "Hayır, aynı kutu" > Kaydet: numara yazılmış mı.
2. Lens seçiliyken düzenleme ekranında "Etken madde" görünmemeli.
3. Yeni ilaç okutup kaydederken adet okunabildiyse "Kutudan hiç kullanıldı mı?" sorulmalı.
4. "Adet bilgisi gir": bir kutudaki adet hazır gelmeli; fazlası kaydedilmemeli.
5. İki kutulu ilaçta kutuların yanında yaklaşık adet yazmalı.
6. İlaç ekranı: İçtim ve Başkası içti yan yana; Hatırlatma menüsü; İlaç bilgileri ve Kullanım geçmişi kapalı gelmeli.

## 0.9.7
1. Kayıtlı ilaca kutu ekle: "Yeni kutudan hiç kullanıldı mı?" sorulmalı.
2. İlaç ekranında sağ üstte saat simgesi; dokununca üç seçenek.
3. Prospektüs altta tek, bordo.

## 0.9.8
1. Uygulama kapalıyken hatırlatma: "İçtim" ve "Ertele (8 dk)"; ertele sonrası 8 dakikada yeniden gelmeli.
2. Ana sayfada "Bugünkü ilaçlar": saat, kişi, ilaç; geçen saat "gecikti".
3. Açılışta alerji sorusu; Ayarlar > İlaç kullananlar'dan değiştirme.
4. Alerjiyle eşleşen ilaçta uyarı ve "İçtim"de onay sorusu.

## 0.9.9
1. Kutu eklerken adet bilinmese de "kullanıldı mı" sorulur.
2. Saat kurulu telefonda izin penceresi; alarm kilitliyken ve açıkken tam ekran, sesli.
3. Ana sayfada bugünkü ilaçlar en üstte, en çok iki satır.
4. Alerji "Başka" alanında öneri listesi.

## 0.9.10
1. Ayarlar > "Yeniden kurulum yedeği al".
2. Temiz kurulumda "Yedekten yükle": ad, aile, ilaçlar ve hatırlatmalar geri gelmeli.

## 1.0-beta.2
1. Ayarların en altında yapan ve sürüm yazısı.
2. "Uygulamayı başka telefona gönder" (Quick Share) ile diğer telefonda güncelleme; veriler kalmalı.

## 1.0-beta.3
1. Bütün telefonlara beta.3 kurulur (gönder düğmesiyle).
2. Sonraki sürüm bir telefona kurulunca diğerlerinde "Ailede yeni sürüm var" çıkar; Wi-Fi ve Bluetooth'la indirip kurulur.

## 1.0-beta.5
Alerji sorusu (Yok / Var / Şimdi geç), dolap adı değiştirme, kayıtta kalan adet, kimin ilacı, bileşik doz, açılır ayarlar.
