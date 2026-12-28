package com.Lumos.gearnote

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Kullanıcının verilerini tek bir şifreli dosyaya (.gearnote) yedekler ve yedekten geri yükler (telefon değişince veri kaybolmasın).
// Dosya, kullanıcının parolasıyla şifrelenmiş bir zip'tir (YedekSifreleme). 1.8 ve öncesinin şifresiz .zip yedekleri de açılır.
// Yedeğin içi:
//   bilgi.json      -> {"uygulama": "GearNote", "veritabaniSurumu": 8, "tarih": "2026-12-06"}
//   gearnote.db     -> araçlar, yaklaşan bakımlar, bakım geçmişi, parçalar, kitapçık kayıtları (ve katalog)
//   kitapciklar/... -> kullanıcının eklediği kitapçık dosyaları (PDF / fotoğraf)
// İnternet kullanılmaz: dosya yalnızca telefonun İndirilenler klasörüne kaydedilir, yer seçtirilmez.
object Yedekleme {

    private const val UYGULAMA = "GearNote"
    private const val BILGI = "bilgi.json"
    private const val KITAPCIK_KLASORU = "kitapciklar/"
    private const val GECICI_KLASOR = "geri_yukleme"
    private const val YENI_SURUM = "Bu yedek daha yeni bir GearNote sürümüyle alınmış. Önce uygulamayı güncelleyin."

    // Kullanıcıya gösterilecek açıklamalı hata ("Bu bir GearNote yedeği değil" vb.)
    class YedekHatasi(mesaj: String) : Exception(mesaj)

    // Geri yüklemeye hazır (açılmış ve kontrol edilmiş) yedeğin bilgileri
    class YedekBilgisi(val tarih: String, val kitapcikSayisi: Int)

    // İndirilenler'deki bir GearNote yedeği (geri yükleme listesinde gösterilir)
    class KayitliYedek(val uri: Uri, val ad: String, val zaman: LocalDateTime)

    // ---------------- Yedek al ----------------

    // Şifreli yedeği telefonun İndirilenler klasörüne kaydeder
    suspend fun yedekAl(context: Context, parola: CharArray) = withContext(Dispatchers.IO) {
        // Telefondaki veritabanının anahtarı bu telefona özel, başka telefonda açılamaz. Bu yüzden yedeğe çözülmüş
        // kopyası konur; yedek dosyasının tamamını zaten kullanıcının parolası şifreler. Kopya iş bitince silinir.
        val anahtar = VeritabaniSifresi.hazirla(context)
        val dbKopyasi = File(context.cacheDir, "yedek_gecici.db")
        val kitapciklar = KitapciklarEkrani.klasor(context).listFiles().orEmpty().filter { it.isFile }

        try {
            VeritabaniSifresi.coz(context.getDatabasePath(Veritabani.DOSYA_ADI), dbKopyasi, anahtar)
            indirilenlereKaydet(context) { hedef -> yaz(context, hedef, parola, dbKopyasi, kitapciklar) }
        } finally {
            dbKopyasi.delete()
        }
    }

    // İndirilenler'de yeni bir dosya açar (MediaStore; Android 10'dan beri izin gerekmez). Aynı adda dosya varsa
    // Android yeni dosyanın adına (1) ekler, eskisinin üzerine yazılmaz. Dosya yazılırken IS_PENDING ile gizli kalır;
    // hata çıkarsa silinir, klasörde yarım yedek kalmaz.
    private fun indirilenlereKaydet(context: Context, yaz: (Uri) -> Unit) {
        val cozucu = context.contentResolver
        val bilgi = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, dosyaAdi())
            // Şifreli dosya zip olarak açılamaz; bu tür sayesinde telefon adın sonuna .zip eklemez
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val hedef = cozucu.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, bilgi)
            ?: throw YedekHatasi("Dosya oluşturulamadı")
        try {
            yaz(hedef)
            val hazir = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (cozucu.update(hedef, hazir, null, null) != 1) throw YedekHatasi("Dosya kaydedilemedi")
        } catch (e: Exception) {
            runCatching { cozucu.delete(hedef, null, null) }
            throw e
        }
    }

    private fun yaz(context: Context, hedef: Uri, parola: CharArray, dbKopyasi: File, kitapciklar: List<File>) {
        val cikis = context.contentResolver.openOutputStream(hedef, "wt") ?: throw YedekHatasi("Dosya oluşturulamadı")
        cikis.use {
            val sifreli = YedekSifreleme.sifrele(cikis, parola)
            val zip = ZipOutputStream(sifreli.buffered())
            val bilgi = JSONObject()
                .put("uygulama", UYGULAMA)
                .put("veritabaniSurumu", Veritabani.SURUM)
                .put("tarih", LocalDate.now().toString())
            zip.putNextEntry(ZipEntry(BILGI))
            zip.write(bilgi.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(Veritabani.DOSYA_ADI))
            dbKopyasi.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()

            for (dosya in kitapciklar) {
                zip.putNextEntry(ZipEntry(KITAPCIK_KLASORU + dosya.name))
                dosya.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            // Buraya hatasız gelindiyse yedek tamdır; hata çıkarsa dosya yarım kalır ve geri yüklerken reddedilir
            zip.finish()
            zip.flush()
            sifreli.tamamla()
        }
    }

    // ---------------- Geri yükle: 1) aç ve kontrol et ----------------

    // Seçilen dosya parola istiyor mu? (Eski .zip yedekleri istemez)
    suspend fun sifreliMi(context: Context, kaynak: Uri): Boolean = withContext(Dispatchers.IO) {
        val giris = context.contentResolver.openInputStream(kaynak) ?: throw YedekHatasi("Dosya okunamadı")
        giris.use { YedekSifreleme.sifreliMi(it) }
    }

    // Yedeği geçici bir klasöre açar ve kontrol eder. Telefondaki verilere henüz dokunmaz.
    // parola: şifreli yedekte gerekir, eski .zip yedeğinde null. Parola yanlışsa YedekSifreleme.CozmeHatasi,
    // başka bir sorun varsa YedekHatasi fırlatır (kullanıcıya gösterilecek mesajla).
    suspend fun hazirla(context: Context, kaynak: Uri, parola: CharArray?): YedekBilgisi = withContext(Dispatchers.IO) {
        try {
            ac(context, kaynak, parola)
        } catch (e: Exception) {
            temizle(context)
            throw e
        }
    }

    // Çözülmüş yedek telefonda açık halde kalmasın: hata, vazgeçme ya da geri yükleme sonrası silinir
    fun temizle(context: Context) {
        File(context.cacheDir, GECICI_KLASOR).deleteRecursively()
    }

    private fun ac(context: Context, kaynak: Uri, parola: CharArray?): YedekBilgisi {
        val gecici = File(context.cacheDir, GECICI_KLASOR)
        gecici.deleteRecursively()
        gecici.mkdirs()

        val giris = context.contentResolver.openInputStream(kaynak) ?: throw YedekHatasi("Dosya okunamadı")
        try {
            giris.use {
                val cozulen = if (parola == null) giris.buffered() else YedekSifreleme.coz(giris.buffered(), parola)
                val zip = ZipInputStream(cozulen)
                while (true) {
                    val kayit = zip.nextEntry ?: break
                    val hedef = File(gecici, kayit.name)
                    // Güvenlik: "../" ile klasör dışına yazmaya çalışan dosyalar reddedilir (zip slip)
                    if (!hedef.canonicalPath.startsWith(gecici.canonicalPath + File.separator)) {
                        throw YedekHatasi("Yedek dosyası geçersiz")
                    }
                    if (kayit.isDirectory) { hedef.mkdirs(); continue }
                    hedef.parentFile?.mkdirs()
                    hedef.outputStream().use { zip.copyTo(it) }
                }
                // Zip'in sonundan sonra kalan şifreli kısım da okunur: dosyanın tamamı doğrulanmış olur
                if (parola != null) { val cop = ByteArray(8192); while (cozulen.read(cop) >= 0) Unit }
            }
        } catch (e: YedekHatasi) {
            throw e
        } catch (e: YedekSifreleme.CozmeHatasi) {
            throw e
        } catch (e: YedekSifreleme.YeniBicimHatasi) {
            throw YedekHatasi(YENI_SURUM)
        } catch (e: Exception) {
            throw YedekHatasi("Dosya bir GearNote yedeği değil ya da bozuk")
        }

        // bilgi.json: GearNote yedeği mi, hangi sürümden?
        val bilgiDosyasi = File(gecici, BILGI)
        if (!bilgiDosyasi.exists()) throw YedekHatasi("Dosya bir GearNote yedeği değil")
        val bilgi = try { JSONObject(bilgiDosyasi.readText()) } catch (e: Exception) { throw YedekHatasi("Yedek bilgisi okunamadı") }
        if (bilgi.optString("uygulama") != UYGULAMA) throw YedekHatasi("Dosya bir GearNote yedeği değil")
        if (bilgi.optInt("veritabaniSurumu", Int.MAX_VALUE) > Veritabani.SURUM) {
            throw YedekHatasi(YENI_SURUM)
        }

        // Veritabanı dosyası var mı ve gerçekten SQLite mı? (dosyanın ilk 16 baytı "SQLite format 3")
        val db = File(gecici, Veritabani.DOSYA_ADI)
        if (!VeritabaniSifresi.acikMi(db)) throw YedekHatasi("Yedekteki veritabanı bozuk")

        val kitapcikSayisi = File(gecici, KITAPCIK_KLASORU).listFiles().orEmpty().count { it.isFile }
        return YedekBilgisi(bilgi.optString("tarih"), kitapcikSayisi)
    }

    // ---------------- Geri yükle: 2) uygula ----------------

    // hazirla() ile açılmış yedeği telefondaki verilerin yerine koyar. Ardından uygulama yeniden başlatılmalı.
    suspend fun geriYukle(context: Context) = withContext(Dispatchers.IO) {
        val gecici = File(context.cacheDir, GECICI_KLASOR)
        val yeniDb = File(gecici, Veritabani.DOSYA_ADI)
        if (!yeniDb.exists()) throw YedekHatasi("Yedek hazır değil, dosyayı yeniden seçin")

        // 1. Yedekteki veritabanı bu telefonun anahtarıyla şifrelenir; burada hata çıkarsa eski veriler yerinde kalır.
        //    Sonra açık veritabanı kapatılır, eskisinin (ve WAL günlüğünün) yerine konur.
        val dbDosyasi = context.getDatabasePath(Veritabani.DOSYA_ADI)
        dbDosyasi.parentFile?.mkdirs()
        val sifreli = File(dbDosyasi.path + ".sifreli")
        VeritabaniSifresi.sifrele(yeniDb, sifreli, VeritabaniSifresi.anahtarYaDaYeni(context))
        Veritabani.kapat()
        VeritabaniSifresi.yerineKoy(sifreli, dbDosyasi)

        // 2. Kitapçık dosyaları: eskiler silinir, yedektekiler konur
        val kitapcikKlasoru = KitapciklarEkrani.klasor(context)
        kitapcikKlasoru.deleteRecursively()
        kitapcikKlasoru.mkdirs()
        File(gecici, KITAPCIK_KLASORU).listFiles().orEmpty().filter { it.isFile }.forEach {
            it.copyTo(File(kitapcikKlasoru, it.name), overwrite = true)
        }

        // 3. Yedekteki katalog bu telefondakinden eski olabilir: açılışta katalog yeniden yüklensin,
        //    genel kontrol listesi de bir kez tamamlansın
        context.getSharedPreferences("katalog", Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences("bakim", Context.MODE_PRIVATE).edit().clear().apply()

        temizle(context)
    }

    // Yedek dosyasının adı: GearNote_Yedek_2026-12-06_16-54.gearnote (saat, aynı gün alınan yedekler karışmasın diye)
    private fun dosyaAdi(): String =
        "GearNote_Yedek_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.ROOT))}.gearnote"

    // Bu telefonda alınmış yedekler, en yenisi önce. İzin gerekmez: Android uygulamaya yalnızca kendi oluşturduğu
    // dosyaları gösterir. Uygulama silinip yeniden kurulursa eski yedekler listede çıkmaz, dosya seçme ekranı kullanılır.
    suspend fun kayitliYedekler(context: Context): List<KayitliYedek> = withContext(Dispatchers.IO) {
        val klasor = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val sutunlar = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED)
        val yedekler = mutableListOf<KayitliYedek>()
        context.contentResolver.query(
            klasor, sutunlar, "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("%.gearnote"),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC"
        )?.use {
            while (it.moveToNext()) {
                val zaman = LocalDateTime.ofInstant(Instant.ofEpochSecond(it.getLong(2)), ZoneId.systemDefault())
                yedekler += KayitliYedek(ContentUris.withAppendedId(klasor, it.getLong(0)), it.getString(1), zaman)
            }
        }
        yedekler
    }

    // Kullanıcının seçtiği dosyanın adı (PIN penceresinde gösterilir). Öğrenilemezse null.
    suspend fun secilenAd(context: Context, kaynak: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(kaynak, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }
}
