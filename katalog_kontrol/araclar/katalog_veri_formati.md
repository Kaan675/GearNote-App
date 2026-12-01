# GearNote katalog verisi – araştırma talimatı

Bir Android araç bakım uygulaması için araçların teknik verilerini internetten araştırıp aşağıdaki JSON formatında hazırlıyorsun.
Uygulama Türkiye'de kullanılacak: Türkiye'de satılmış ve yaygın olan kasaları/motorları seç.

## Kapsam (her araç için)
- Kasalar: Türkiye'de en yaygın 1, gerekirse 2 kasa (güncel nesil + yollarda çok görülen bir önceki nesil, 2012 sonrası).
- Motorlar: Her kasada Türkiye'de satılmış ana motorlar (genelde 2–5). AMG/M/RS/GTI gibi performans sürümleri ayrı motor satırıdır.
- Şanzımanlar: Her kasa için hangi motorlarla hangi otomatik/manuel şanzımanın hangi yıllarda satıldığı.
- Paketler: 1–3 donanım paketi; her biri farklı lastik ölçüsü ve basıncı (paketler sadece lastik/jant farkı için önemli).
- Çekişler: Kasada sunulan çekiş seçenekleri.
- Bakım planları: Üretici bakım aralıkları. Şunlar (uygunsa): Motor yağı ve yağ filtresi, Hava filtresi, Polen (kabin) filtresi,
  Yakıt filtresi (dizel), Buji değişimi (benzinli), Fren hidroliği, Antifriz, Triger kayışı (kayışlı motorlarda).
  Motora özel planlarda "motor" alanına motor id'si, bütün motorlar için geçerliyse null yaz.
  Şanzıman yağı değişimi planı bakimPlanlari'na DEĞİL, sanzimanlar'daki "km"/"ay" alanlarına yazılır.

## Doğruluk kuralları (çok önemli)
- Değerleri internetten bul. Tercih sırası: üretici kullanım kılavuzu / resmi site > tanınmış yağ/lastik üreticisi
  sitesi (Castrol, Mobil, Shell, Michelin, Pirelli vb.) > teknik veri siteleri > forumlar.
- Kesin bulamadığın ya da kaynakların çeliştiği değeri TAHMİN ETME: null yaz ve raporda belirt.
- Lastik basıncı: boş araç, normal kullanım değeri (yüklü değeri değil).
- Yağ miktarı: filtre değişimiyle birlikte.

## Kimlik (id) kuralları — aynen uygula
- model id'leri sana verildi (aşağıda). DEĞİŞTİRME.
- kasa id = model id × 10 + sıra (1, 2). Örn. model 59001 -> kasa 590011, 590012
- motor / sanziman / paket / cekis / bakimPlani id = kasa id × 100 + sıra (1..99). Her tablo kendi içinde sıralanır.
  Örn. kasa 590011 -> motorlar 59001101, 59001102; paketler 59001101, 59001102 (farklı tablo, aynı sayı olabilir)

## JSON formatı (anahtar adları birebir böyle)
Yazı değerleri Türkçe. Ondalık sayılarda nokta kullan (7.5). Bilinmeyen = null.

```json
{
  "kasalar": [
    {"id": 590011, "model": 59001, "ad": "8. nesil (AN120)", "baslangic": 2015, "bitis": null, "gorsel": null, "fren": "DOT 3"}
  ],
  "motorlar": [
    {"id": 59001101, "kasa": 590011, "ad": "2.4 D-4D", "cc": 2393, "hp": 150, "yakit": "Dizel",
     "yagLt": 7.5, "yagTipi": "0W-30 (ACEA C2)", "antifrizLt": null, "bataryaKwh": null}
  ],
  "sanzimanlar": [
    {"id": 59001101, "kasa": 590011, "motor": null, "tip": "M", "ad": "6 ileri manuel", "baslangic": null, "bitis": null,
     "yagTipi": "75W-90 GL-4", "yagLt": null, "km": null, "ay": null},
    {"id": 59001102, "kasa": 590011, "motor": 59001101, "tip": "O", "ad": "6 ileri otomatik", "baslangic": 2016, "bitis": null,
     "yagTipi": "Toyota ATF WS", "yagLt": null, "km": null, "ay": null}
  ],
  "paketler": [
    {"id": 59001101, "kasa": 590011, "ad": "Adventure", "lastik": "265/60 R18", "basinc": "ön 2,0 bar · arka 2,0 bar"}
  ],
  "cekisler": [
    {"id": 59001101, "kasa": 590011, "ad": "4x2 Arkadan İtiş"},
    {"id": 59001102, "kasa": 590011, "ad": "4x4"}
  ],
  "bakimPlanlari": [
    {"id": 59001101, "kasa": 590011, "motor": null, "islem": "Motor yağı ve yağ filtresi", "km": 10000, "ay": 12}
  ]
}
```

Alan notları:
- kasalar.ad: nesil + kasa kodu, örn. "G20 (7. nesil)", "Mk8", "W206".
- baslangic/bitis: Model yılı. bitis null = hâlâ üretiliyor (2026). Kasalar aynı modelde yıl olarak çakışabilir (geçiş yılı).
- motorlar.ad: BMW ve Mercedes'te rozet adı ("320i", "C 200", "C 43 AMG"); diğer markalarda "1.5 TSI", "1.6 dCi", "1.0 TCe" gibi.
- motorlar.yakit: "Benzin", "Dizel", "Hibrit", "Plug-in Hibrit", "Elektrik".
- motorlar.yagTipi: viskozite + norm, örn. "0W-20 (VW 508 00)", "5W-30 (ACEA C3)".
- sanzimanlar.tip: "O" otomatik (tork konvertörlü, DSG/EDC/çift kavrama, CVT dahil), "M" manuel.
  sanzimanlar.motor null = kasadaki bütün motorlar. Aynı motor için hem O hem M varsa iki satır yaz.
  sanzimanlar.ad: "7 ileri DSG (DQ200)", "6 ileri manuel", "CVT", "8 ileri otomatik (ZF 8HP)".
  km/ay: şanzıman yağı değişim aralığı; üretici "ömürlük" diyorsa null.
- paketler.lastik: "205/55 R16" ya da ön/arka farklıysa "ön 225/40 R19 · arka 255/35 R19".
- paketler.basinc: "ön 2,3 bar · arka 2,1 bar" (bar, virgüllü ondalık).
- kasalar.fren: "DOT 4" gibi.
- Elektrikli araç: yagLt/yagTipi/antifrizLt null, bataryaKwh dolu; şanzıman "1 ileri sabit oranlı" tip "O"; bakım planlarına yağ değişimi yazma.

## Teslim
Sana verilen dosya yollarına iki dosya yaz:
1. JSON dosyası: yukarıdaki biçimde, tek bir nesne, bütün araçların bütün satırları.
2. Kontrol tablosu (.md): her araç için bir bölüm; her satır: Alan | Değer | Kaynak (URL) | Güven (Yüksek / Orta ⚠ / Bulunamadı ⚠).
   Çelişkili kaynakları ve null bıraktığın değerleri burada açıkla.
Son mesajında sadece kısa bir özet ver: araç başına kasa/motor/paket sayısı ve ⚠ sayısı. JSON'u mesaja yapıştırma.
