package com.Lumos.gearnote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Telefondaki veritabanı dosyasının (gearnote.db) şifrelenmesi. Dosyayı SQLCipher şifreler (AES-256); Room'un
// sorguları değişmez, sadece dosyayı açan kısım değişir.
//
// Anahtar nerede? Kullanıcıya parola sorulmaz:
//   1. Veritabanının anahtarı rastgele 32 bayttır, ilk açılışta üretilir.
//   2. Bu anahtar, Android Keystore'daki ikinci bir anahtarla şifrelenip dosyaya yazılır (veritabani_anahtari).
//      Keystore anahtarı telefonun güvenli bölümünde durur, uygulama bile onun değerini okuyamaz.
// Yani gearnote.db ile anahtar dosyası kopyalansa bile başka telefonda açılamaz. Bu yüzden ikisi de Google yedeğine
// girmez (data_extraction_rules.xml); yeni telefona PIN'li yedekle (Yedekleme) geçilir.
object VeritabaniSifresi {

    private const val TAKMA_AD = "gearnote_veritabani" // Keystore'daki anahtarın adı
    private const val ANAHTAR_DOSYASI = "veritabani_anahtari"
    private const val IV = 12

    private val kutuphane by lazy { System.loadLibrary("sqlcipher") }

    // ---------------- Açılış ----------------

    // Veritabanı ilk kez kullanılmadan önce çağrılır ve anahtarı döndürür.
    // 1.8 ve öncesinden kalan (ya da Google yedeğinden gelen) şifresiz dosya varsa önce onu şifreler.
    @Synchronized
    fun hazirla(context: Context): ByteArray {
        kutuphane
        val db = context.getDatabasePath(Veritabani.DOSYA_ADI)
        if (!db.exists() || db.length() == 0L) return anahtar(context, yoksaUret = true)
        // Şifreli dosya var ama anahtarı yoksa yeni anahtar üretilmez: dosya hiçbir zaman açılamaz olurdu
        if (!acikMi(db)) return anahtar(context, yoksaUret = false)

        val anahtar = anahtar(context, yoksaUret = true)
        val gecici = File(db.path + ".sifreli")
        sifrele(db, gecici, anahtar) // Kopya doğrulanmadan buradan dönmez; hata çıkarsa eski dosya olduğu gibi durur
        yerineKoy(gecici, db)
        Log.i("GearNote", "Veritabanı şifrelendi")
        return anahtar
    }

    // Hazır şifreli dosyayı veritabanının yerine koyar. Veritabanı kapalı olmalı.
    fun yerineKoy(sifreli: File, db: File) {
        gunlukleriSil(db)
        if (!sifreli.renameTo(db)) throw IOException("Veritabanı dosyası değiştirilemedi")
    }

    private fun gunlukleriSil(db: File) {
        for (ek in listOf("-wal", "-shm", "-journal")) File(db.path + ek).delete()
    }

    // Şifresiz her SQLite dosyası bu yazıyla başlar; şifreli dosyanın ilk baytları rastgeledir
    fun acikMi(db: File): Boolean {
        if (!db.exists()) return false
        val bas = ByteArray(15)
        val okunan = db.inputStream().use { it.read(bas) }
        return okunan == bas.size && String(bas, Charsets.US_ASCII) == "SQLite format 3"
    }

    // ---------------- Şifreli <-> şifresiz kopya ----------------

    fun sifrele(acik: File, hedef: File, anahtar: ByteArray) = kopyala(acik, ByteArray(0), hedef, anahtar)

    // Yedek için: anahtar bu telefona özel olduğundan yedeğe şifresiz kopya konur, yedeğin tamamını parola şifreler
    fun coz(sifreli: File, hedef: File, anahtar: ByteArray) = kopyala(sifreli, anahtar, hedef, ByteArray(0))

    // SQLCipher'ın sqlcipher_export işlevi bütün tabloları ve kayıtları yeni dosyaya kopyalar. Boş anahtar: şifresiz.
    private fun kopyala(kaynak: File, kaynakAnahtari: ByteArray, hedef: File, hedefAnahtari: ByteArray) {
        kutuphane
        hedef.delete()
        gunlukleriSil(hedef)
        try {
            // ATTACH, veritabanı salt "oku/yaz" açıldığı için olmayan dosyayı oluşturmaz: boş dosya önceden konur
            hedef.createNewFile()
            val beklenen = ac(kaynak, kaynakAnahtari).use { db ->
                // Yol ve anahtar "?" yerine bağlanır: tırnaklarla uğraşılmaz. execSQL/rawQuery hatayı fırlatır,
                // rawExecSQL ise yutar; bu yüzden burada kullanılmaz.
                db.execSQL("ATTACH DATABASE ? AS hedef KEY ?",
                    arrayOf<Any>(hedef.path, String(hedefAnahtari, Charsets.US_ASCII)))
                db.rawQuery("SELECT sqlcipher_export('hedef')", null).use { it.moveToFirst() }
                // Şema sürümü kopyalanmaz, elle yazılır: Room hangi migration'ların gerektiğini buna bakarak anlar
                db.execSQL("PRAGMA hedef.user_version = ${db.version}")
                db.execSQL("DETACH DATABASE hedef")
                ozet(db)
            }
            // Kopya baştan açılıp aslıyla karşılaştırılır
            ac(hedef, hedefAnahtari).use { db ->
                val saglam = db.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst(); it.getString(0) }
                if (saglam != "ok" || ozet(db) != beklenen) throw IOException("Veritabanı kopyası doğrulanamadı")
            }
        } catch (e: Exception) {
            hedef.delete()
            throw e
        } finally {
            gunlukleriSil(hedef)
        }
    }

    private fun ac(dosya: File, anahtar: ByteArray): SQLiteDatabase =
        SQLiteDatabase.openDatabase(
            dosya.path, anahtar, null, SQLiteDatabase.OPEN_READWRITE,
            // Kütüphanenin varsayılanı bozuk dosyayı siler; burada dosyaya dokunulmaz, sadece hata alınır
            { _, hata -> Log.e("GearNote", "Veritabanı okunamadı", hata) }, null
        )

    // Şema sürümü ve her tablodaki kayıt sayısı
    private fun ozet(db: SQLiteDatabase): Map<String, Long> {
        val tablolar = mutableListOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name", null).use {
            while (it.moveToNext()) tablolar += it.getString(0)
        }
        return tablolar.associateWith { tablo ->
            db.rawQuery("SELECT COUNT(*) FROM \"$tablo\"", null).use { it.moveToFirst(); it.getLong(0) }
        } + ("user_version" to db.version.toLong())
    }

    // ---------------- Anahtar ----------------

    // Sonuç SQLCipher'ın "ham anahtar" yazımıdır: x'64 onaltılık hane'. Parola olmadığı için PBKDF2 ile vakit kaybetmez.
    @Synchronized
    fun anahtar(context: Context, yoksaUret: Boolean): ByteArray {
        // noBackupFilesDir: Android bu klasörü hiçbir yedeğe koymaz
        val dosya = File(context.noBackupFilesDir, ANAHTAR_DOSYASI)
        val ham = if (dosya.exists()) {
            val icerik = dosya.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keystoreAnahtari(), GCMParameterSpec(128, icerik, 0, IV))
            cipher.doFinal(icerik, IV, icerik.size - IV)
        } else {
            if (!yoksaUret) throw IOException("Veritabanı anahtarı bulunamadı")
            val yeni = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keystoreAnahtari()) // IV'yi Keystore kendisi rastgele seçer
            // Önce geçici dosyaya yazılır: yarım kalmış bir anahtar dosyası oluşmasın
            val gecici = File(dosya.path + ".yeni")
            gecici.outputStream().use {
                it.write(cipher.iv + cipher.doFinal(yeni))
                it.fd.sync()
            }
            if (!gecici.renameTo(dosya)) throw IOException("Veritabanı anahtarı kaydedilemedi")
            yeni
        }
        return ("x'" + ham.joinToString("") { "%02x".format(it) } + "'").toByteArray(Charsets.US_ASCII)
    }

    // Anahtar artık okunamıyorsa (Keystore sıfırlanmışsa) yedekten geri yüklerken yenisi üretilir
    fun anahtarYaDaYeni(context: Context): ByteArray = try {
        anahtar(context, yoksaUret = true)
    } catch (e: Exception) {
        Log.e("GearNote", "Eski veritabanı anahtarı okunamadı, yenisi üretiliyor", e)
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(TAKMA_AD)
        File(context.noBackupFilesDir, ANAHTAR_DOSYASI).delete()
        anahtar(context, yoksaUret = true)
    }

    private fun keystoreAnahtari(): SecretKey {
        val depo = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (depo.getKey(TAKMA_AD, null) as? SecretKey)?.let { return it }
        val uretici = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        uretici.init(
            KeyGenParameterSpec.Builder(TAKMA_AD, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return uretici.generateKey()
    }
}

// Room'a "dosyayı Android'in SQLite'ı yerine SQLCipher ile aç" diyen parça (Veritabani.getir'de verilir).
// Room bunu ekran (ana) iş parçacığında kurar; anahtar okuma ve ilk şifreleme ise ancak ilk sorguda,
// yani arka planda yapılır. Böylece ekran donmaz.
class SifreliAcici(private val context: Context) : SupportSQLiteOpenHelper.Factory {

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        object : SupportSQLiteOpenHelper {
            private var gercek: SupportSQLiteOpenHelper? = null
            private var wal = false

            @Synchronized
            private fun ac(): SupportSQLiteOpenHelper = gercek
                ?: SupportOpenHelperFactory(VeritabaniSifresi.hazirla(context), null, wal).create(configuration)
                    .also { it.setWriteAheadLoggingEnabled(wal); gercek = it }

            override val databaseName: String? get() = configuration.name
            override val writableDatabase: SupportSQLiteDatabase get() = ac().writableDatabase
            override val readableDatabase: SupportSQLiteDatabase get() = ac().readableDatabase

            @Synchronized
            override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
                wal = enabled
                gercek?.setWriteAheadLoggingEnabled(enabled)
            }

            @Synchronized
            override fun close() { gercek?.close() }
        }
}
