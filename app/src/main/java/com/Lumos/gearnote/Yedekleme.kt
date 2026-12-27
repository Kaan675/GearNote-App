package com.Lumos.gearnote

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Kullanıcının verilerini tek bir şifreli dosyaya (.gearnote) yedekler ve yedekten geri yükler (telefon değişince veri kaybolmasın).
// Dosya, kullanıcının parolasıyla şifrelenmiş bir zip'tir (YedekSifreleme). 1.8 ve öncesinin şifresiz .zip yedekleri de açılır.
// Yedeğin içi:
//   bilgi.json      -> {"uygulama": "GearNote", "veritabaniSurumu": 8, "tarih": "2026-12-06"}
//   gearnote.db     -> araçlar, yaklaşan bakımlar, bakım geçmişi, parçalar, kitapçık kayıtları (ve katalog)
//   kitapciklar/... -> kullanıcının eklediği kitapçık dosyaları (PDF / fotoğraf)
// İnternet kullanılmaz: dosyanın nereye kaydedileceğini (İndirilenler, Drive, USB...) telefonun kendi ekranı seçtirir.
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

    // ---------------- Yedek al ----------------

    suspend fun yedekAl(context: Context, hedef: Uri, parola: CharArray) = withContext(Dispatchers.IO) {
        // Son değişiklikler WAL günlüğünden ana dosyaya işlensin (yoksa son eklenen kayıtlar yedeğe girmeyebilir)
        Veritabani.getir(context).query("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }

        val dbDosyasi = context.getDatabasePath(Veritabani.DOSYA_ADI)
        val kitapciklar = KitapciklarEkrani.klasor(context).listFiles().orEmpty().filter { it.isFile }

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
            dbDosyasi.inputStream().use { it.copyTo(zip) }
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
        val baslik = if (db.exists()) db.inputStream().use { s -> ByteArray(15).also { s.read(it) } } else ByteArray(0)
        if (String(baslik, Charsets.US_ASCII) != "SQLite format 3") throw YedekHatasi("Yedekteki veritabanı bozuk")

        val kitapcikSayisi = File(gecici, KITAPCIK_KLASORU).listFiles().orEmpty().count { it.isFile }
        return YedekBilgisi(bilgi.optString("tarih"), kitapcikSayisi)
    }

    // ---------------- Geri yükle: 2) uygula ----------------

    // hazirla() ile açılmış yedeği telefondaki verilerin yerine koyar. Ardından uygulama yeniden başlatılmalı.
    suspend fun geriYukle(context: Context) = withContext(Dispatchers.IO) {
        val gecici = File(context.cacheDir, GECICI_KLASOR)
        val yeniDb = File(gecici, Veritabani.DOSYA_ADI)
        if (!yeniDb.exists()) throw YedekHatasi("Yedek hazır değil, dosyayı yeniden seçin")

        // 1. Açık veritabanı kapatılır, eski dosyalar (ve WAL günlüğü) silinir, yedekteki konur
        Veritabani.kapat()
        val dbDosyasi = context.getDatabasePath(Veritabani.DOSYA_ADI)
        for (ek in listOf("", "-wal", "-shm", "-journal")) File(dbDosyasi.path + ek).delete()
        dbDosyasi.parentFile?.mkdirs()
        yeniDb.copyTo(dbDosyasi, overwrite = true)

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

    // Yedek dosyası için önerilen ad: GearNote_Yedek_2026-12-06.gearnote
    fun dosyaAdi(): String = "GearNote_Yedek_${LocalDate.now()}.gearnote"
}
