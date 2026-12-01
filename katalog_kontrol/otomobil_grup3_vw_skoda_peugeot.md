# Grup 3 – Kontrol tablosu (Golf, Passat, Polo, Octavia, 3008)

Ortak kaynak kısaltmaları:
- **VW-TR**: Volkswagen Türkiye bakım kapsamları PDF – https://binekarac.vw.com.tr/idhub/content/dam/onehub_pkw/importers/tr/satis-sonrasi-hizmetler/pdf/bakim_kapsamlari_vw_guncel_yeni.pdf (yağ+filtre 15.000 km/1 yıl; hava ve polen filtresi değişimi 30.000 km/2 yıl; buji 60.000 km; DSG yağı "belirli araç tiplerinde" 60.000 km; triger kayışı 120.000 km bloğunda, motor ayrımı yok)
- **Haynes-G7**: https://uk.haynes.com/pages/maintenance-plans-car-volkswagen-golf-mk7-2013-2021
- **Haynes-G8**: https://uk.haynes.com/pages/maintenance-plans-car-volkswagen-golf-mk8-2020-2025
- **Haynes-B8**: https://uk.haynes.com/pages/maintenance-plans-car-volkswagen-passat-mk8-2015-2025
- **Haynes-Polo6**: https://uk.haynes.com/pages/maintenance-plans-car-volkswagen-polo-mk6-2017-2025
- **Haynes-O4**: https://uk.haynes.com/pages/maintenance-plans-car-skoda-octavia-iv-2020-2025
- **Haynes-3008**: https://uk.haynes.com/pages/maintenance-plans-car-peugeot-3008-2016-2025
- **Repareo-G8 / G7 / Passat / Polo / Octavia**: https://www.repareo.de/oelwechsel-vw-golf-8/ , https://www.repareo.de/oelwechsel-vw-golf-7/ , https://www.repareo.de/oelwechsel-vw-passat/ , https://www.repareo.de/oelwechsel-vw-polo/ , https://www.repareo.de/oelwechsel-skoda-octavia/
- **Michelin-TH**: https://www.michelin.co.th/auto/manufacturers/volkswagen/... (Golf VIII, Golf VII, Polo VI, Passat Variant, Skoda Octavia, Peugeot 3008 II/III sayfaları)

Genel notlar:
- **Antifriz**: VW/Skoda/Peugeot kaynaklarının hiçbirinde değişim aralığı yok (yalnızca seviye/yoğunluk kontrolü). Bu yüzden antifriz planı yazılmadı, antifrizLt hepsi null ⚠.
- **Şanzıman yağ tipi/miktarı**: Kaynaklanabilir bir değer bulunamadı → tüm sanzimanlar.yagTipi/yagLt null ⚠. DQ200 (kuru kavramalı) için üreticinin periyodik değişim öngörmediği kabul edilip km/ay null bırakıldı; VW-TR "DSG yağı 60.000 km, belirli tiplerde" dediği için yalnızca ıslak kavramalı DQ250'ye 60.000 km yazıldı.
- **VW yağ viskozitesi**: Repareo yalnızca VW normunu veriyor. VW 504 00 / 507 00 için 5W-30, VW 508 00 için 0W-20 (Repareo Golf 8 metninde 0W-20 olarak açıkça yazıyor) eşlemesi kullanıldı. 504/507'deki "5W-30" eşlemesi Orta ⚠.
- **VW hava/polen filtresi**: VW-TR 30.000 km/2 yıl diyor; Haynes (İngiltere) hava filtresi 90.000 km/72 ay, polen 60.000 km/24 ay diyor. Türkiye pazarı için VW-TR değeri kullanıldı (Çelişki notu). Skoda için Türkiye belgesi bulunamadığından Haynes değerleri kullanıldı.
- **Fren hidroliği**: Haynes: 24 ay (2020 öncesi VW'lerde ilk değişim 36. ayda, sonra 24 ayda bir). Tek değer alanı olduğu için 24 ay yazıldı. DOT 4 sınıfı kaynaklı doğrulanmadı → Orta ⚠.
- **Dizel yakıt filtresi**: Hiçbir kaynakta aralık yok → satırlar km/ay null ⚠.

---

## Volkswagen Polo (60001) – Kasa 600011 Mk6 (AW)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2018 – (sürüyor) | Repareo-Polo (06/2017'den üretim); Türkiye satış başlangıcı 2018 varsayımı | Orta ⚠ |
| Fren | DOT 4 | — | Orta ⚠ |
| 1.0 MPI: cc/hp | 999 / 80 (59 kW) | Repareo-Polo | Yüksek |
| 1.0 MPI yağ | 3,75 L, 0W-20 (VW 508 00) | Repareo-Polo (508 00 esnek / 502 00 sabit aralık) | Orta ⚠ (viskozite eşlemesi) |
| 1.0 TSI: cc/hp | 999 / 95 (70 kW) | Repareo-Polo | Yüksek |
| 1.0 TSI yağ | 4,0 L, 0W-20 (VW 508 00) | Repareo-Polo | Orta ⚠ |
| 1.6 TDI: cc/hp | 1598 / 95 (70 kW) | Repareo-Polo | Yüksek |
| 1.6 TDI yağ | 4,7 L, 5W-30 (VW 507 00) | Repareo-Polo | Orta ⚠ |
| 1.6 TDI Türkiye satışı | 2018–2019 civarı | doğrulanmadı | Orta ⚠ |
| Şanzımanlar | 5 ileri manuel; 7 ileri DSG (DQ200) – 1.0 TSI ve 1.6 TDI | genel bilgi, kaynaklanmadı | Orta ⚠ |
| Paket lastikleri | 185/65 R15, 195/55 R16, 215/45 R17 | Michelin-TH Polo VI (ölçüler) | Yüksek (ölçü) / Orta ⚠ (donanım eşleşmesi) |
| Lastik basıncı | tüm ölçüler ön 2,5 · arka 2,5 bar | Michelin-TH Polo VI | Orta ⚠ (yük durumu belirtilmemiş) |
| Yağ+filtre | 15.000 km / 12 ay | VW-TR, Haynes-Polo6 | Yüksek |
| Hava / polen | 30.000 km / 24 ay | VW-TR (Haynes: 90.000/72 ve 60.000/24) | Orta ⚠ |
| Buji | 60.000 km / 48 ay | VW-TR (km), Haynes-Polo6 (ay) | Yüksek |
| Fren hidroliği | 24 ay | Haynes-Polo6 | Yüksek |
| Triger (1.6 TDI) | 210.000 km | Haynes-B8 (EA288 1.6 TDI DCXA/DCZA) – Polo motor koduna doğrudan bakılamadı; VW-TR 120.000 km bloğunda gösteriyor | Orta ⚠ (çelişki) |
| Yakıt filtresi (1.6 TDI) | null | bulunamadı | Bulunamadı ⚠ |
| Triger (benzinli EA211) | plan yazılmadı | Haynes-Polo6: "No recommended period" | Yüksek |

## Volkswagen Golf (60002) – Kasa 600021 Mk8 (CD)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2020 – (sürüyor; 2024 makyaj 8.5) | Repareo-G8 | Yüksek |
| 1.0 eTSI | 999 cc / 110 hp; 4,0 L 0W-20 (VW 508 00) | Repareo-G8 (1.0 TSI satırı 4,00 L; eTSI satırı yok) ; carwiki (1.0 TSI ve eTSI 4 L) | Orta ⚠ |
| 1.5 eTSI 150 | 1498 cc / 150 hp; 4,3 L 0W-20 (VW 508 00) | Repareo-G8 (1.5 eTSI 110 kW, 4,30 L, 508 00, 0W-20) | Yüksek |
| 1.5 eTSI 116 (8.5) | 1498 cc / 116 hp; yağ miktarı null | Donanımhaber forumu (Türkiye 8.5 Style 116/150 BG) – https://forum.donanimhaber.com/yeni-vw-golf-8-5-2024--159130740 | Orta ⚠ / yağLt Bulunamadı ⚠ |
| GTI | eklenmedi (yağ verisi kaynaklarda yok) | Repareo-G8 "keine Angabe" | — |
| Şanzıman | 7 ileri DSG (DQ200), tüm motorlar | genel bilgi | Orta ⚠ |
| Life 205/55 R16 | ön 2,5 · arka 2,5 bar | Michelin-TH Golf VIII (91H) ; PureTyre 36 psi ≈ 2,5 bar | Orta ⚠ |
| Style 225/45 R17 | ön 2,5 · arka 2,5 bar | Michelin-TH Golf VIII (91W) | Orta ⚠ |
| R-Line 225/40 R18 | basınç null | Michelin-TH: 92Y 2,5 bar, 92V 2,6 bar → çelişki | Bulunamadı ⚠ |
| Donanım–lastik eşleşmesi | Life R16 / Style R17 / R-Line R18 | reifen.com, ADAC (R-Line 225/45R17 de görülüyor) | Orta ⚠ |
| Yağ+filtre | 15.000 km / 12 ay | VW-TR, Haynes-G8 | Yüksek |
| Hava / polen | 30.000 km / 24 ay | VW-TR (Haynes-G8: 90.000/72, 60.000/24) | Orta ⚠ |
| Buji | 60.000 km / 48 ay | VW-TR, Haynes-G8 | Yüksek |
| Fren hidroliği | 24 ay | Haynes-G8 | Yüksek |
| Triger | yazılmadı | Haynes-G8 "No recommended period" (EA211 evo) | Yüksek |

## Volkswagen Golf (60002) – Kasa 600022 Mk7 (5G)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2013 – 2020 | Repareo-G7 (08/2012–08/2020) | Yüksek |
| 1.2 TSI | 1197 cc / 105 hp; 4,0 L 5W-30 (VW 504 00) | Repareo-G7; araclo TR rehberi (105/110 PS) | Yüksek (yağ) / Orta ⚠ (hp: 105 veya 110) |
| 1.4 TSI | 1395 cc / 125 hp; 4,0 L | Repareo-G7 | Orta ⚠ (122/125 PS dönemine göre) |
| 1.4 TSI ACT | 1395 cc / 150 hp; 4,0 L | Repareo-G7 (110 kW) ; araclo (TR'de 150 ACT) | Orta ⚠ (makyaj öncesi 140 PS) |
| 1.6 TDI | 1598 cc / 110 hp; 4,7 L 5W-30 (VW 507 00) | Repareo-G7 4,70 L ; Carter-Cash 4,7 L ; carwiki 4,3 L → çelişki, çoğunluk alındı | Orta ⚠ |
| Şanzıman | Manuel (5/6 ileri); 7 ileri DSG (DQ200) | genel bilgi | Orta ⚠ |
| Trendline 195/65 R15 | ön 2,0 · arka 2,0 bar | Michelin-TH Golf VII (91T; 91H satırı boş) | Orta ⚠ |
| Comfortline 205/55 R16 | ön 2,0 · arka 2,0 bar | Michelin-TH Golf VII (91V) | Orta ⚠ (düşük görünüyor, etiketle kontrol) |
| Highline 225/45 R17 | basınç null | Michelin-TH: 91V 2,0 / 91H 2,3 → çelişki | Bulunamadı ⚠ |
| Yağ+filtre | 15.000 km / 12 ay | VW-TR, Haynes-G7 | Yüksek |
| Hava / polen | 30.000 km / 24 ay | VW-TR (Haynes-G7: 90.000/72, 60.000/24) | Orta ⚠ |
| Buji (benzinli) | 60.000 km / 48 ay | Haynes-G7 | Yüksek |
| Fren hidroliği | 24 ay (ilk değişim 36. ay) | Haynes-G7 | Orta ⚠ |
| Triger (1.6 TDI) | 210.000 km | Haynes-B8 (EA288 1.6 TDI); Haynes-G7 1.6 TDI bölümü okunamadı; VW-TR 120.000 km | Orta ⚠ |
| Yakıt filtresi (1.6 TDI) | null | bulunamadı | Bulunamadı ⚠ |

## Volkswagen Passat (60004) – Kasa 600041 B8 (3G)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2015 – 2023 | Repareo-Passat (3G2 08/2014–); Türkiye'de B9 2024 | Orta ⚠ |
| 1.4 TSI | 1395 cc / 125 hp; 4,0 L 5W-30 (VW 504 00) | Repareo-Passat ; epey (TR 1.4 TSI BMT 125 PS) https://www.epey.com/araba/2016-volkswagen-passat-1-4-tsi-bmt-125-ps-comfortline.html | Yüksek |
| 1.6 TDI | 1598 cc / 120 hp; 4,7 L 5W-30 (VW 507 00) | epey (120 PS DSG) ; yağ: Cararac 4,7 L (arama özeti; site doğrudan okunamadı) | Orta ⚠ |
| 2.0 TDI | 1968 cc / 150 hp; 4,7 L | Repareo-Passat (110 kW 4,70 L, 507 00) | Yüksek (yağ) / Orta ⚠ (TR'de 150 PS) |
| 1.5 TSI ACT | 1498 cc / 150 hp; 4,3 L 0W-20 (VW 508 00) | Repareo-Passat (504 00 / 508 00) ; araclo karşılaştırma | Orta ⚠ |
| Şanzımanlar | 6 ileri manuel; DSG DQ200 (1.4 TSI, 1.6 TDI, 1.5 TSI 2019+); 6 ileri DSG DQ250 (2.0 TDI) km 60.000 | VW-TR (DSG yağı 60.000 km belirli tiplerde); kutu kodları genel bilgi | Orta ⚠ |
| Trendline 215/60 R16 | basınç null | epey 2017 Trendline DSG | Ölçü Yüksek / basınç Bulunamadı ⚠ |
| Comfortline 215/55 R17 | basınç null | epey 2016 Comfortline ; Michelin-TH değer yok; CarsGuide 2,4 bar (AU, ölçü belirsiz) | Ölçü Yüksek / basınç Bulunamadı ⚠ |
| Highline paketi | eklenmedi (ölçü doğrulanamadı) | — | ⚠ |
| Yağ+filtre | 15.000 km / 12 ay | VW-TR, Haynes-B8 | Yüksek |
| Hava / polen | 30.000 km / 24 ay | VW-TR (Haynes-B8: 90.000/72, 60.000/24) | Orta ⚠ |
| Buji (1.4/1.5 TSI) | 60.000 km / 48 ay | VW-TR (km), Haynes-G7 (aynı motor ailesi, ay) | Orta ⚠ |
| Fren hidroliği | 24 ay (2020 öncesi ilk değişim 36. ay) | Haynes-B8 | Orta ⚠ |
| Triger 1.6 TDI | 210.000 km | Haynes-B8 (DCXA) | Orta ⚠ (VW-TR 120.000) |
| Triger 2.0 TDI | km null | Haynes-B8: CUAA 120.000 km, diğer kodlar 210.000 km → motor koduna bağlı | Bulunamadı ⚠ |
| Yakıt filtresi (dizeller) | null | bulunamadı | Bulunamadı ⚠ |

## Skoda Octavia (50003) – Kasa 500031 4. nesil (NX)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2020 – (sürüyor) | Haynes-O4 ; tr.motor1.com | Yüksek |
| Motorlar | 1.0 TSI e-TEC 110 hp, 1.5 TSI e-TEC 150 hp (7 DSG) | log.com.tr / tr.motor1.com haberleri (TR'de e-TEC + 7 DSG) | Orta ⚠ |
| Yağ miktarı | 1.0: 4,0 L / 1.5: 4,3 L, 0W-20 (VW 508 00) | Octavia IV'e özel kaynak yok; aynı motorlu Golf 8 (Repareo-G8) değeri; buycarparts 508 00 | Orta ⚠ |
| Paketler | Elite 205/55 R16, Premium 225/45 R17 | donanım adları TR haberleri; ölçü eşleşmesi doğrulanmadı | Orta ⚠ |
| Lastik basıncı | null | Octavia IV'e özel kaynak bulunamadı (Michelin-TH tablosu nesilleri karıştırıyor) | Bulunamadı ⚠ |
| Yağ+filtre | 15.000 km / 12 ay | Haynes-O4 ; Repareo-Octavia (standart 15.000 km/1 yıl) | Yüksek |
| Hava filtresi | 90.000 km / 72 ay | Haynes-O4 | Yüksek |
| Polen filtresi | 60.000 km / 24 ay | Haynes-O4 | Yüksek |
| Buji | 60.000 km / 48 ay | Haynes-O4 | Yüksek |
| Fren hidroliği | 24 ay | Haynes-O4 | Yüksek |
| Triger | yazılmadı | Haynes-O4 "No recommended period" | Yüksek |

## Skoda Octavia (50003) – Kasa 500032 3. nesil (5E)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2013 – 2020 | ADAC GW-Info (2013–2020) | Yüksek |
| 1.2 TSI | 1197 / 105 hp; 4,0 L 5W-30 (VW 504 00) | Repareo-Octavia (63 kW satırı 4,00 L) | Yüksek (yağ) / Orta ⚠ (hp) |
| 1.4 TSI | 1395 / 150 hp; 4,0 L | Cararac (1.4 TSI 110 kW, 4 L servis dolumu – arama özeti) | Orta ⚠ |
| 1.0 TSI | 999 / 115 hp; 4,0 L | Cararac (85 kW, 4 L servis dolumu) | Orta ⚠ |
| 1.6 MPI | 1598 / 110 hp; 4,0 L 5W-30 (VW 502 00) | Repareo-Octavia (81 kW) | Yüksek |
| 1.6 TDI | 1598 / 110 hp; 4,6 L 5W-30 (VW 507 00) | Repareo-Octavia (4,60 L) | Yüksek |
| Şanzımanlar | Manuel; 7 DSG DQ200 (1.0/1.2/1.4 TSI, 1.6 TDI); 1.6 MPI 6 ileri tork konvertörlü otomatik | genel bilgi, kaynaklanmadı | Orta ⚠ |
| Ambition 205/55 R16 | ön 2,2 · arka 2,2 bar | CarsGuide 2017/2018 Octavia placard (32 psi) https://www.carsguide.com.au/skoda/octavia/tyre-pressure/2017 | Orta ⚠ (Michelin-TH 2,1/2,4 – farklı) |
| Style 225/45 R17 | ön 2,2 · arka 2,2 bar | CarsGuide (aynı) | Orta ⚠ |
| Bakım aralıkları | Octavia IV / Golf 7 ile aynı (15.000/12; hava 90.000/72; polen 60.000/24; buji 60.000/48; fren 24 ay) | Haynes-G7 (aynı EA211 motorlar), completecar.ie (yağ 15.000 km/yıl) | Orta ⚠ |
| Buji 1.6 MPI | null | kaynak yok | Bulunamadı ⚠ |
| Triger 1.6 TDI | 210.000 km | Haynes-B8 (EA288 1.6 TDI) | Orta ⚠ |
| Yakıt filtresi 1.6 TDI | null | bulunamadı | Bulunamadı ⚠ |

## Peugeot 3008 (43011) – Kasa 430111 2. nesil (P84)

| Alan | Değer | Kaynak | Güven |
|---|---|---|---|
| Kasa yılları | 2017 – 2023 | auto-data (Phase II 2020–09/2023); TR'de 3. nesil 2024 | Orta ⚠ |
| 1.6 BlueHDi | 1560 cc / 120 hp; 3,75 L 0W-30 (PSA B71 2312) | epey (TR, 1560 cc EAT6) ; Automoli + Cararac 3,75 L ; Auto-ABC 4,5 L → çoğunluk | Orta ⚠ |
| 1.2 PureTech | 1199 cc / 130 hp; 3,5 L 0W-30 (PSA B71 2312) | auto-data 3,5 L ; forum-peugeot 3,5 L filtreli ; Carter-Cash 4,25 L (çelişki) ; fiches-auto 0W-30 B71 2312 (0W-20 B71 2010 de onaylı) | Orta ⚠ |
| 1.5 BlueHDi | 1499 cc / 130 hp; 4,0 L 0W-30 | Cararac (4 L servis dolumu, filtre 0,5 L – dahil olup olmadığı belirsiz) | Orta ⚠ |
| Türkiye motor listesi | 1.6 BlueHDi EAT6 kesin; 1.2 PureTech ve 1.5 BlueHDi TR satışı kaynakla doğrulanamadı | epey, NTV | Orta ⚠ |
| Şanzımanlar | EAT6 (1.6 BlueHDi, 1.2 PT erken), EAT8 (1.2 PT, 1.5 BlueHDi); yıllar null | km77 (1.5 BlueHDi EAT8 02/2018 Avrupa) | Orta ⚠ |
| Active 215/65 R17 | basınç null | Michelin-TH 3008 II: 99V 2,2/2,2, 98V 2,6/2,7 → çelişki | Bulunamadı ⚠ |
| Allure 225/55 R18 | ön 2,2 · arka 2,2 bar | ad.fr (1.2 PureTech 130: 2,2/2,2) ; Michelin MY 2,2 | Orta ⚠ (dizelde farklı olabilir) |
| GT Line 205/55 R19 | basınç null | ad.fr/Tirelib 1.2 PT 2,2 bar ; Allopneus 1.5 BlueHDi 2,4 bar → motora bağlı | Bulunamadı ⚠ |
| Yağ+filtre | km null / 12 ay | Haynes-3008 (UK 1.5 BlueHDi 30.000 km/12 ay, PureTech 25.000/12) ; Auto-ABC 10.000 km/1 yıl → Türkiye km aralığı doğrulanamadı | km Bulunamadı ⚠ |
| Hava filtresi | PureTech 40.000/48 ; 1.5 BlueHDi 60.000/48 ; 1.6 BlueHDi yok | Haynes-3008 (PureTech 10/2019 sonrası; öncesi 50.000/48) | Orta ⚠ |
| Polen filtresi | PureTech 40.000/24 ; 1.5 BlueHDi 60.000/24 | Haynes-3008 | Orta ⚠ |
| Buji (PureTech) | 40.000 km / 48 ay | Haynes-3008 (10/2019 sonrası; öncesi 50.000/48) | Orta ⚠ |
| Fren hidroliği | 24 ay | Haynes-3008 | Yüksek |
| Triger PureTech | 100.000 km / 72 ay (ilk değişim; sonra 200.000/144) | Haynes-3008 | Orta ⚠ |
| Triger 1.5 BlueHDi | 180.000 km / 120 ay | Haynes-3008 | Yüksek |
| Triger / hava 1.6 BlueHDi | yazılmadı | Haynes sayfasında bu motor yok | Bulunamadı ⚠ |
| Yakıt filtresi (dizeller) | null | bulunamadı | Bulunamadı ⚠ |
| Şanzıman yağı | null (EAT6/EAT8) | bulunamadı | Bulunamadı ⚠ |
| 3. nesil (2024–) | eklenmedi | Michelin-TH'de yalnızca 235/50 R20 basıncı var; motor/yağ verisi araştırılmadı | ⚠ |

---

### ⚠ sayımı (satır bazında)
- Polo: 9
- Golf Mk8: 6 · Golf Mk7: 9
- Passat B8: 11
- Octavia IV: 4 · Octavia III: 9
- 3008 II: 17
