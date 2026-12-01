# GearNote

GearNote, otomobil ve motosikletlerin bakımını takip etmek için geliştirilmiş, **internet bağlantısı olmadan çalışan** bir Android uygulamasıdır. Kullanıcı aracını katalogdan seçer; uygulama yaklaşan bakımları km ve tarihe göre hatırlatır, yapılan bakımları ve takılan parçaları kaydeder.

> Mobil programlama dersi final projesi. Google Play'de dahili test kanalında yayındadır.

## Özellikler

- **Garajım:** Araç ekleme (marka → model → yıl → motor → şanzıman / paket / çekiş). Katalogda olmayan araçlar elle girilebilir.
- **Araç detayı:** Kasa, motor, şanzıman, çekiş, bijon düzeni, jant merkez deliği ve fabrika jant bilgileri.
- **Yaklaşan bakımlar:** Km ve tarihten hangisi önce gelirse o geçerlidir.
  - Üretici bakım planı bulunan araçlarda plan otomatik kurulur.
  - Diğer kalemler için **"Genel öneri"** etiketli kontrol hatırlatmaları verilir (fren balatası, hava filtresi, akü, antifriz ...).
  - "Kontrol edildi" / "Değiştirildi" ayrımı yapılır; üst sınır aşılınca servis uyarısı gösterilir.
- **Bakım geçmişi:** Tarih, km, tutar, servis yeri ve not.
- **Parçalar:** Orijinal / OEM / yan sanayi / performans parçaları, değişim ömrüyle birlikte.
- **Kitapçıklar:** Servis kitapçıkları telifli olduğu için uygulamada yoktur; kullanıcı kendi PDF ya da fotoğrafını ekler. Dosya uygulamanın kendi klasörüne kopyalanır.
- **Ayarlar:** Koyu / açık / sistem teması.
- **Veri Kaynakları:** Katalogda kullanılan açık verilerin atıfları ve lisansları.

Uygulamanın **internet izni yoktur**; hiçbir veri cihaz dışına gönderilmez. Bilinmeyen değerler (yağ miktarı, lastik basıncı vb.) tahmin edilmez, boş bırakılır.

## Teknik bilgiler

| | |
|---|---|
| Dil | Kotlin |
| Arayüz | XML layout, Fragment, Material Components |
| Veritabanı | Room (KSP), sürüm 8, yazılı migration'lar (2→8) |
| Min / hedef SDK | 29 (Android 10) / 37 |
| Paket adı | `com.Lumos.gearnote` |

### Proje yapısı

```
app/src/main/
├── assets/katalog.json        Araç kataloğu (ilk açılışta ve "surum" artınca Room'a yüklenir)
├── java/com/Lumos/gearnote/
│   ├── AnaAktivite.kt          Tek aktivite, yan menü ve ekran geçişleri
│   ├── *Ekrani.kt              Ekranlar (Fragment)
│   ├── *Kartlari.kt            Liste adaptörleri
│   ├── Veritabani.kt           Room veritabanı ve migration'lar
│   ├── *Islemleri.kt           DAO'lar
│   ├── BakimHesaplayici.kt     Yaklaşan bakım hesabı
│   └── GenelBakimlar.kt        Genel öneri kontrol listesi
└── res/                        Layout, renkler (values / values-night), simgeler
katalog_kontrol/                Katalog verisini üreten betikler ve kontrol dosyaları
play_gorseller/                 Play Store simgesi, öne çıkan grafik ve form metinleri
```

### Katalog

`katalog.json` içeriği (sürüm 7): 98 marka, yaklaşık 1.300 model, 1.905 kasa, 12.860 motor, 19.117 şanzıman satırı ve 504 bakım planı.

Katalog `katalog_kontrol/araclar/` altındaki Python betikleriyle üretilir:
- `veri_isle.py`: Veri setlerini eşleştirip kataloğa ekler.
- `bakim_uygula.py`: Bakım planlarını kasalara uygular.
- `birlestir.py`: Kataloğu doğrular.

Biçim açıklaması: `katalog_kontrol/araclar/katalog_veri_formati.md`.

Var olan kimlikler (id) değiştirilmez. Yeni kayıt eklenince `surum` bir artırılır.

## Derleme

1. Projeyi Android Studio ile açın.
2. Debug sürümü için **Run** düğmesini kullanın ya da şu komutu çalıştırın:
   ```
   ./gradlew :app:assembleDebug
   ```
3. Release (AAB / APK) için **Build → Generate Signed App Bundle or APK** menüsünü kullanın.
   - İmza anahtarı (keystore) **depoda değildir** ve depoya eklenmemelidir.

## Veri kaynakları ve lisanslar

| Kaynak | Lisans | Kullanım |
|---|---|---|
| [Car Specification Dataset 1945-2020](https://www.kaggle.com/datasets/jahaidulislam/car-specification-dataset-1945-2020) (Jahaidul Islam, Kaggle) | CC0 1.0 | Kasa yılları, motor, şanzıman, çekiş |
| [VehiclesDB](https://vehiclesdb.com) | CC BY 4.0 | Avrupa'da satılan modellerin belirlenmesi |
| [ANKUSI Wheel Fitment Dataset](https://ankusiwheels.com/wheel-fitment-dataset/) | CC BY 4.0 | Bijon düzeni, merkez delik, fabrika jant ölçüleri |

Veriler eşleştirildi, birleştirildi ve özetlendi (değiştirildi). VehiclesDB'nin üst kaynak bildirimlerinin tamamı uygulamadaki **Veri Kaynakları** ekranındadır.

Bakım aralıkları üretici kullanım kılavuzları ve resmi kaynaklardan derlenmiştir. Genel öneriler yalnızca bilgilendirme amaçlıdır; kesin bilgi için aracın kullanım kılavuzu esas alınmalıdır.

## Gizlilik

Uygulama kişisel veri toplamaz veya paylaşmaz. Tüm kayıtlar yalnızca cihazda saklanır. Ayrıntılar için gizlilik politikası metnine bakın: `play_gorseller/play_formlari.md`, Bölüm 3.

## Yapay zeka kullanımı

Geliştirme sürecinde kod yazımı, veri işleme betikleri ve metinler için yapay zeka asistanından (Claude) yardım alınmıştır. Ayrıntılar proje raporundaki AI günlüğündedir.
