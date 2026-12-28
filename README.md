# GearNote

GearNote, otomobil ve motosikletlerin bakımını takip etmek için geliştirilmiş, **internet bağlantısı olmadan çalışan** bir Android uygulamasıdır. Kullanıcı aracını katalogdan seçer; uygulama yaklaşan bakımları km ve tarihe göre hatırlatır, yapılan bakımları ve takılan parçaları kaydeder.

> BST405 Mobil Uygulama Geliştirme dersi final projesi. Güncel sürüm: **1.9** (versionCode 5).

**Problem:** Araç sahipleri, aracın bakımlarını ve sonradan takılan parçaların değişim zamanlarını düzenli takip edemiyor. Mevcut uygulamaların çoğu ücretli ya da internete bağımlı.

**Hedef kullanıcı:** Araç sahipleri; özellikle off-road ve modifiye tutkunları ile aracının bakımını kendisi yapanlar.

## Özellikler

- **Garajım:** Araç ekleme (marka → model → yıl → motor → şanzıman / paket / çekiş). Katalogda olmayan araçlar elle girilebilir.
- **Araç detayı:** Kasa, motor, şanzıman, çekiş, bijon düzeni, jant merkez deliği ve fabrika jant bilgileri.
- **Yaklaşan bakımlar:** Km ve tarihten hangisi önce gelirse o geçerlidir.
  - Üretici bakım planı bulunan araçlarda plan otomatik kurulur.
  - Diğer kalemler için **"Genel öneri"** etiketli kontrol hatırlatmaları verilir (fren balatası, hava filtresi, akü, antifriz ...).
  - "Kontrol edildi" / "Değiştirildi" ayrımı yapılır; üst sınır aşılınca servis uyarısı gösterilir.
- **Hatırlatma bildirimleri:** Son tarihe 7 gün ya da son km'ye 1.000 km kala bildirim gelir. Km bir haftadan uzun süredir girilmediyse güncellenmesi istenir.
- **Bakım geçmişi:** Tarih, km, tutar, servis yeri ve not. Elle eklenen bakım, yaklaşan bakım kartını da günceller.
- **Parçalar:** Orijinal / OEM / yan sanayi / performans parçaları, değişim ömrüyle (km / ay) birlikte. Parça numarası etiketin fotoğrafından, internetsiz okunabilir.
- **Belgeler:** Servis kitapçığı, bakım fişi, parça faturası ve fotoğrafı; kamerayla, galeriden ya da dosyadan (PDF / resim) eklenir ve uygulamanın kendi klasöründe saklanır. Servis kitapçıkları telifli olduğu için uygulamayla birlikte gelmez.
- **Masraflar:** Bakım ve parça harcamalarının toplamı, yıllık tutarı ve en pahalı kalemler.
- **Güç çevirici:** Ruhsattaki kW ile beygir (PS) arasında iki yönlü çevirir. Araç eklerken bu güce yakın motorları listeler.
- **Yedekleme:** Bütün veriler, kullanıcının belirlediği PIN ile (en az 6 rakam) şifrelenmiş tek bir `.gearnote` dosyası olarak telefonun İndirilenler klasörüne kaydedilir; dosya yeni telefona taşınıp geri yüklenir.
- **Ayarlar:** Koyu / açık / sistem teması, bildirimler, yedekleme ve kullanım anlatımı.
- **Veri Kaynakları:** Katalogda kullanılan açık verilerin atıfları ve lisansları.

Bilinmeyen değerler (yağ miktarı, lastik basıncı vb.) tahmin edilmez, boş bırakılır.

## Kişisel kısıt

**1. Çevrimdışı çalışma (offline).** Kullanıcı bakımı kapalı garajda ya da yaylada yapıyor; uygulama internete ihtiyaç duymamalı.
- Uygulamanın `INTERNET` izni yoktur. Kütüphanelerin eklediği `INTERNET` ve `ACCESS_NETWORK_STATE` izinleri `AndroidManifest.xml` içinde `tools:node="remove"` ile çıkarılır.
- Araç kataloğu uygulamanın içinde gelir (`assets/katalog.json`), ilk açılışta Room veritabanına yüklenir.
- Bütün kayıtlar telefonda tutulur. Metin tanıma (ML Kit) da modeli uygulamanın içinde olduğu için internetsiz çalışır.
- Yedek dosyası yalnızca telefonun İndirilenler klasörüne kaydedilir (MediaStore); Drive ya da başka bir bulut hizmetine kaydetme seçeneği yoktur.

**2. Kamerayla belge ekleme.** Kitapçık, fiş ve fatura kamerayla çekilip uygulamanın klasörüne kaydedilir.
- Kamera izni yalnızca "Kamerayla Çek" seçilince istenir.
- İzin reddedilirse uygulama çökmez, galeriden seçmeyi önerir.

## Teknik bilgiler

| | |
|---|---|
| Dil | Kotlin |
| Arayüz | XML layout, Fragment, Material Components |
| Veritabanı | Room (KSP), sürüm 11, 13 tablo, yazılı migration'lar (2→11) |
| Veritabanı şifreleme | SQLCipher (AES-256); rastgele üretilen anahtar Android Keystore ile korunur |
| Yedek şifreleme | AES-256-GCM; anahtar PIN'den PBKDF2-HMAC-SHA256 (600.000 tur) ile üretilir |
| Arka plan | WorkManager (günlük kontrol), AlarmManager (tarihli parça alarmı) |
| Metin tanıma | ML Kit Text Recognition (model uygulamanın içinde) |
| Küçültme | R8 ve kaynak küçültme açık |
| Min / hedef SDK | 29 (Android 10) / 37 |
| Paket adı | `com.Lumos.gearnote` |

### Mimari

```mermaid
flowchart TD
    UI["Arayüz: AnaAktivite + Fragment ekranlar"]
    IS["İş mantığı: BakimHesaplayici, KatalogYukleyici, Yedekleme, GucCevirici"]
    KAM["Kamera ve metin tanıma: BelgeEkleyici, ParcaNoOkuyucu"]
    HAT["Hatırlatma: ParcaAlarmi (AlarmManager), BakimHatirlatici (WorkManager)"]
    BIL["Android bildirimi"]
    DAO["DAO arayüzleri (Room)"]
    DB[("SQLCipher ile şifreli SQLite: gearnote.db")]
    KEY["Android Keystore: veritabanı anahtarı"]
    YED["Şifreli yedek (.gearnote): telefonun İndirilenler klasörü"]
    AST["assets/katalog.json"]
    DOS["Uygulamanın klasörü: files/kitapciklar"]
    UI <--> IS
    UI <--> KAM
    UI <--> DAO
    IS <--> DAO
    HAT <--> DAO
    HAT --> BIL
    DAO <--> DB
    KEY --> DB
    IS <--> YED
    AST --> IS
    KAM --> DOS
```

Sunucu ya da bulut katmanı yoktur. Ekranlar veriyi doğrudan DAO arayüzlerinden, coroutine içinde okur.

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
│   ├── GenelBakimlar.kt        Genel öneri kontrol listesi
│   ├── BakimHatirlatici.kt     Günlük kontrol ve bildirimler (WorkManager)
│   ├── ParcaAlarmi.kt          Parça ömrü alarmları (AlarmManager)
│   ├── BelgeEkleyici.kt        Kamera / galeri / dosyadan belge ekleme
│   ├── ParcaNoOkuyucu.kt       Fotoğraftan parça numarası okuma (ML Kit)
│   ├── GucCevirici.kt          kW ⇄ beygir çevirici
│   ├── VeritabaniSifresi.kt    Veritabanı şifrelemesi (SQLCipher + Android Keystore)
│   ├── YedekSifreleme.kt       Yedek dosyasının şifrelenmesi (AES-256-GCM)
│   └── Yedekleme.kt            Şifreli yedek alma ve geri yükleme (eski .zip yedekleri de açılır)
└── res/                        Layout, renkler (values / values-night), simgeler
app/schemas/                    Veritabanının sürüm sürüm tablo yapısı (JSON)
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

## Kurulum

Gerekenler: Android Studio (Android SDK 37) ve Android 10 (API 29) ya da üstü bir telefon veya emülatör.

1. Depoyu indirin:
   ```
   git clone https://github.com/Kaan675/GearNote-App.git
   ```
2. Klasörü Android Studio ile açın ve Gradle eşitlemesinin bitmesini bekleyin.
3. Telefonu bağlayıp **Run** düğmesine basın ya da debug APK üretin:
   ```
   ./gradlew :app:assembleDebug
   ```
4. İmzalı sürüm (AAB / APK) için **Build → Generate Signed App Bundle or APK** menüsünü kullanın.
   - İmza anahtarı (keystore) **depoda değildir** ve depoya eklenmemelidir.
   - Her yeni Play yüklemesinde `versionCode` artırılmalıdır.

R8 açık sürümü imza anahtarı olmadan denemek için: `./gradlew :app:assembleDeneme`

## Veri kaynakları ve lisanslar

| Kaynak | Lisans | Kullanım |
|---|---|---|
| [Car Specification Dataset 1945-2020](https://www.kaggle.com/datasets/jahaidulislam/car-specification-dataset-1945-2020) (Jahaidul Islam, Kaggle) | CC0 1.0 | Kasa yılları, motor, şanzıman, çekiş |
| [VehiclesDB](https://vehiclesdb.com) | CC BY 4.0 | Avrupa'da satılan modellerin belirlenmesi |
| [ANKUSI Wheel Fitment Dataset](https://ankusiwheels.com/wheel-fitment-dataset/) | CC BY 4.0 | Bijon düzeni, merkez delik, fabrika jant ölçüleri |

Veriler eşleştirildi, birleştirildi ve özetlendi (değiştirildi). VehiclesDB'nin üst kaynak bildirimlerinin tamamı uygulamadaki **Veri Kaynakları** ekranındadır.

Bakım aralıkları üretici kullanım kılavuzları ve resmi kaynaklardan derlenmiştir. Genel öneriler yalnızca bilgilendirme amaçlıdır; kesin bilgi için aracın kullanım kılavuzu esas alınmalıdır.

## Gizlilik

Uygulama kişisel veri toplamaz veya paylaşmaz. Kayıtlar cihazda saklanır; geliştiriciye ya da bir sunucuya gönderilmez. Veritabanı telefonda şifreli tutulur; eklenen belge ve fotoğraflar uygulamanın diğer uygulamalara kapalı klasöründedir. Yedek dosyası kullanıcının PIN'iyle şifrelenir; kısa PIN'ler denenerek bulunabileceği için uzun PIN önerilir. Google'ın otomatik yedeğine kayıtlar ve belgeler girmez, yalnızca uygulama ayarları girebilir. Ayrıntılar: [Gizlilik politikası](https://sites.google.com/view/gearnote-gizlilik/ana-sayfa).

## Yapay zeka kullanımı

Geliştirme sürecinde kod yazımı, veri işleme betikleri ve metinler için yapay zeka asistanından (Claude) yardım alınmıştır. Ayrıntılar proje raporundaki AI günlüğündedir.
