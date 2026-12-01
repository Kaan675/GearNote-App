# GearNote – marka bazında üretici bakım planı araştırması

Türkiye'de kullanılan bir Android araç bakım uygulaması için, verilen markaların ÜRETİCİ periyodik bakım
aralıklarını internetten araştırıyorsun. Sonuçlar bir betikle o markanın o dönemdeki ve o yakıt tipindeki
bütün kasalarına uygulanacak. Bu yüzden kural "marka + yıl aralığı + yakıt tipi (+ gerekirse motor ailesi)" düzeyinde olmalı.

## Kapsam
- Dönem: 2005 ve sonrası model yılları. Daha eskisini araştırma.
- Yakıt tipleri: "Benzin", "Dizel", "Hibrit", "Plug-in Hibrit", "Elektrik". Markada yoksa atla.
- Kalemler (islem alanına BİREBİR bu yazılar):
  - "Motor yağı ve yağ filtresi"
  - "Hava filtresi"
  - "Polen (kabin) filtresi"
  - "Yakıt filtresi"            (genelde dizel)
  - "Buji değişimi"             (benzin/hibrit)
  - "Fren hidroliği"
  - "Antifriz"
  Triger kayışını ARAŞTIRMA (motora göre değişiyor, ayrı yapılacak).
- Üretici aynı dönemde motor ailesine göre farklı aralık veriyorsa (örn. bir motorda 10.000 km, diğerinde 15.000 km)
  "motorAilesi" alanına motor adının araç kataloğunda geçecek parçasını yaz (örn. "1.5 dCi", "TSI", "1.6 TDI").
  Aksi halde null.

## Doğruluk kuralları (çok önemli)
- Kaynak tercih sırası: Türkiye resmi distribütör sitesi / Türkçe kullanım ya da bakım kitapçığı >
  üreticinin başka ülke resmi sitesi / kılavuzu > tanınmış yağ-parça üreticisi (Castrol, Mobil, Shell, Bosch, Mann) >
  teknik siteler > forumlar (forumu sadece başka kaynağı desteklemek için kullan).
- Türkiye ile Avrupa planı farklıysa TÜRKİYE planını yaz, farkı notta belirt.
- Esnek/değişken servis (VW LongLife, BMW CBS, Mercedes ASSYST, Ford/Opel değişken servis) varsa: Türkiye'de
  kullanılan sabit aralığı (ya da kılavuzdaki "zorlu koşul/sabit servis" aralığını) yaz ve notta açıkla.
- Kesin bulamadığın ya da kaynakların çeliştiği değeri TAHMİN ETME: km ve ay null, güven "Bulunamadı", notta açıkla.
- "km veya ay, hangisi önce gelirse" aralıklarında ikisini de yaz. Sadece biri varsa diğeri null.
- Yıl sınırları model yılıdır. bitis null = hâlâ geçerli.

## Teslim
Sana verilen klasöre iki dosya yaz:
1. `kurallar_<grup>.json`:
```json
{"kurallar": [
  {"marka": "Renault", "yakit": "Dizel", "baslangic": 2013, "bitis": null, "motorAilesi": "1.5 dCi",
   "islem": "Motor yağı ve yağ filtresi", "km": 15000, "ay": 12,
   "kaynak": "https://...", "guven": "Yüksek", "not": "Türkiye bakım kitapçığı"}
]}
```
   marka adı BİREBİR verilen listedeki gibi. yakit tek değer (her yakıt için ayrı satır).
   guven: "Yüksek" (resmi kaynak), "Orta" (dolaylı / tek ikincil kaynak), "Bulunamadı".
2. `kontrol_<grup>.md`: her marka için bir bölüm; dönem/yakıt başına tablo: Kalem | km | ay | Kaynak (URL) | Güven | Not.
   Çelişkileri ve bulunamayanları açıkla.

Son mesajında sadece kısa özet ver: marka başına kural sayısı ve "Bulunamadı" sayısı. JSON'u mesaja yapıştırma.
Kota sınırlı: her marka için makul sayıda arama yap (marka başına ~6–10 sayfa okuma yeterli), ana dönemlere odaklan.
