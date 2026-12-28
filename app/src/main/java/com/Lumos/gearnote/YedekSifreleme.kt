package com.Lumos.gearnote

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Yedek dosyasını kullanıcının belirlediği parolayla (ekranda: PIN) şifreler ve çözer. Ek kütüphane yok, hepsi Android'in kendi şifreleme sınıfları.
//  - PBKDF2 (HMAC-SHA256): paroladan 256 bitlik anahtar üretir. Bilerek yavaştır (600.000 tur): parola deneyen de yavaşlar.
//  - AES-256-GCM: hem gizler hem korur; dosyanın tek biti değişse ya da parola yanlış olsa çözme hata verir.
//
// Dosyanın yapısı:
//   başlık : "GEARNOTE" (8) | biçim sürümü (1) | tur sayısı (4) | tuz (16) | nonce ön eki (7)     -> gizli değildir
//   bloklar: her biri en fazla 1 MB veri + 16 bayt GCM doğrulama etiketi
// Dosya bloklara bölünür: fotoğraflı büyük yedek belleğe sığmayabilir, ayrıca her blok kullanılmadan önce doğrulanır.
// Bloğun nonce'u: ön ek (7) + blok numarası (4) + "son blok mu" (1). Böylece blokların yeri değiştirilirse
// ya da dosyanın sonu kesilirse de çözme hata verir.
object YedekSifreleme {

    // Parola yanlış ya da dosya değişmiş / yarım. GCM ikisini ayırt edemez.
    class CozmeHatasi : IOException("PIN yanlış ya da dosya bozuk")

    // Dosya, bu sürümün tanımadığı daha yeni bir biçimde
    class YeniBicimHatasi : IOException("Bilinmeyen yedek biçimi")

    const val EN_AZ_PIN = 6 // Ekranda yalnızca rakam yazılır; daha uzunu da olur

    private val IMZA = "GEARNOTE".toByteArray(Charsets.US_ASCII)
    private const val BICIM: Byte = 1
    private const val TUR_SAYISI = 600_000
    private const val EN_COK_TUR = 5_000_000 // Bozuk bir başlık telefonu dakikalarca hesaplatmasın
    private const val TUZ = 16
    private const val ON_EK = 7
    private const val BASLIK = 8 + 1 + 4 + TUZ + ON_EK
    private const val BLOK = 1024 * 1024
    private const val ETIKET = 16

    // Dosyanın ilk baytlarına bakar: şifreli GearNote yedeği mi? (Eski yedekler düz .zip'tir, onlar "PK" ile başlar)
    fun sifreliMi(giris: InputStream): Boolean = tamOku(giris, ByteArray(IMZA.size)).contentEquals(IMZA)

    // Buraya yazılan her şey şifrelenip hedefe gider. Yazma bitince tamamla() çağrılmalı.
    fun sifrele(hedef: OutputStream, parola: CharArray): SifreliCikis {
        val rastgele = SecureRandom()
        val tuz = ByteArray(TUZ).also { rastgele.nextBytes(it) }
        val onEk = ByteArray(ON_EK).also { rastgele.nextBytes(it) }
        val baslik = ByteBuffer.allocate(BASLIK).put(IMZA).put(BICIM).putInt(TUR_SAYISI).put(tuz).put(onEk).array()
        val anahtar = anahtarUret(parola, tuz, TUR_SAYISI)
        hedef.write(baslik)
        return SifreliCikis(hedef, anahtar, baslik, onEk)
    }

    // Şifreli dosyayı çözerek okur. Yanlış parolada ya da bozuk dosyada CozmeHatasi fırlatır.
    fun coz(kaynak: InputStream, parola: CharArray): InputStream {
        val baslik = tamOku(kaynak, ByteArray(BASLIK))
        if (baslik.size < BASLIK) throw CozmeHatasi()
        val b = ByteBuffer.wrap(baslik)
        val imza = ByteArray(IMZA.size).also { b.get(it) }
        val bicim = b.get()
        val tur = b.getInt()
        val tuz = ByteArray(TUZ).also { b.get(it) }
        val onEk = ByteArray(ON_EK).also { b.get(it) }
        if (!imza.contentEquals(IMZA) || tur !in 1..EN_COK_TUR) throw CozmeHatasi()
        if (bicim != BICIM) throw YeniBicimHatasi()
        return SifreliGiris(kaynak, anahtarUret(parola, tuz, tur), baslik, onEk)
    }

    private fun anahtarUret(parola: CharArray, tuz: ByteArray, tur: Int): SecretKey {
        val tanim = PBEKeySpec(parola, tuz, tur, 256)
        try {
            val ham = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(tanim).encoded
            return SecretKeySpec(ham, "AES")
        } finally {
            tanim.clearPassword()
        }
    }

    private fun sifreci(mod: Int, anahtar: SecretKey, baslik: ByteArray, onEk: ByteArray, sira: Int, son: Boolean): Cipher {
        val nonce = ByteBuffer.allocate(12).put(onEk).putInt(sira).put(if (son) 1.toByte() else 0.toByte()).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mod, anahtar, GCMParameterSpec(ETIKET * 8, nonce))
            updateAAD(baslik) // Başlık şifrelenmez ama o da değiştirilemez
        }
    }

    // Diziyi doldurana ya da dosya bitene kadar okur; dosya erken biterse okunan kısmı döndürür
    private fun tamOku(giris: InputStream, dizi: ByteArray): ByteArray {
        var okunan = 0
        while (okunan < dizi.size) {
            val n = giris.read(dizi, okunan, dizi.size - okunan)
            if (n < 0) break
            okunan += n
        }
        return if (okunan == dizi.size) dizi else dizi.copyOf(okunan)
    }

    class SifreliCikis internal constructor(
        private val hedef: OutputStream,
        private val anahtar: SecretKey,
        private val baslik: ByteArray,
        private val onEk: ByteArray
    ) : OutputStream() {
        private val blok = ByteArray(BLOK)
        private var dolu = 0
        private var sira = 0
        private var bitti = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!bitti) { "Yedek zaten tamamlandı" }
            var yer = off
            var kalan = len
            while (kalan > 0) {
                // Dolu blok ancak ardından veri gelince yazılır: son blok "son" diye işaretlenebilsin
                if (dolu == BLOK) blokYaz(son = false)
                val n = minOf(kalan, BLOK - dolu)
                System.arraycopy(b, yer, blok, dolu, n)
                dolu += n; yer += n; kalan -= n
            }
        }

        private fun blokYaz(son: Boolean) {
            hedef.write(sifreci(Cipher.ENCRYPT_MODE, anahtar, baslik, onEk, sira, son).doFinal(blok, 0, dolu))
            sira++
            dolu = 0
        }

        // Son bloğu yazar. close() bunu bilerek yapmaz: yedek alırken hata çıkarsa dosya "son blok"suz kalır
        // ve yarım yedek, sağlam yedek sanılmaz.
        fun tamamla() {
            if (bitti) return
            blokYaz(son = true)
            bitti = true
            hedef.flush()
        }

        override fun flush() = hedef.flush()
        override fun close() = hedef.close()
    }

    private class SifreliGiris(
        private val kaynak: InputStream,
        private val anahtar: SecretKey,
        private val baslik: ByteArray,
        private val onEk: ByteArray
    ) : InputStream() {
        private var acik = ByteArray(0) // Çözülmüş ve doğrulanmış blok
        private var yer = 0
        private var sira = 0
        private var bitti = false
        // Bloğun son olup olmadığını anlamak için hep bir bayt ileriye bakılır (-1: dosya bitti)
        private var sonraki = kaynak.read()

        private fun blokOku() {
            if (sonraki < 0) throw CozmeHatasi() // "Son blok" görülmeden dosya bitti: yarım kalmış
            val sifreli = ByteArray(BLOK + ETIKET)
            sifreli[0] = sonraki.toByte()
            val devam = tamOku(kaynak, ByteArray(BLOK + ETIKET - 1))
            System.arraycopy(devam, 0, sifreli, 1, devam.size)
            sonraki = kaynak.read()
            val son = sonraki < 0
            acik = try {
                sifreci(Cipher.DECRYPT_MODE, anahtar, baslik, onEk, sira, son).doFinal(sifreli, 0, devam.size + 1)
            } catch (e: GeneralSecurityException) {
                throw CozmeHatasi()
            }
            yer = 0
            sira++
            bitti = son
        }

        override fun read(): Int {
            val bir = ByteArray(1)
            return if (read(bir, 0, 1) < 0) -1 else bir[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (yer == acik.size) {
                if (bitti) return -1
                blokOku()
            }
            val n = minOf(len, acik.size - yer)
            System.arraycopy(acik, yer, b, off, n)
            yer += n
            return n
        }

        override fun close() = kaynak.close()
    }
}
