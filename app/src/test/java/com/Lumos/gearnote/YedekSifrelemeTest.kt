package com.Lumos.gearnote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random

// Yedek şifrelemesinin bilgisayarda çalışan testleri (telefon gerekmez)
class YedekSifrelemeTest {

    private val parola = "Garaj-Şifresi1"

    private fun sifrele(veri: ByteArray, tamamla: Boolean = true): ByteArray {
        val hedef = ByteArrayOutputStream()
        YedekSifreleme.sifrele(hedef, parola.toCharArray()).use { it.write(veri); if (tamamla) it.tamamla() }
        return hedef.toByteArray()
    }

    private fun coz(dosya: ByteArray, p: String = parola) =
        YedekSifreleme.coz(ByteArrayInputStream(dosya), p.toCharArray()).use { it.readBytes() }

    private fun veri(boyut: Int) = ByteArray(boyut).also { Random(1).nextBytes(it) }

    private fun hataVermeli(dosya: ByteArray, p: String = parola) {
        assertThrows(YedekSifreleme.CozmeHatasi::class.java) { coz(dosya, p) }
    }

    @Test
    fun sifrelenenVeriAynenGeriGelir() {
        // Blok sınırları (1 MB) özellikle denenir
        for (boyut in listOf(0, 1, 1024 * 1024 - 1, 1024 * 1024, 1024 * 1024 + 1, 2 * 1024 * 1024, 3_000_000)) {
            assertArrayEquals("boyut $boyut", veri(boyut), coz(sifrele(veri(boyut))))
        }
    }

    @Test
    fun dosyadaDuzMetinGorunmez() {
        val dosya = String(sifrele("SQLite format 3 34ABC123".toByteArray()), Charsets.ISO_8859_1)
        assertFalse(dosya.contains("SQLite"))
        assertFalse(dosya.contains("34ABC123"))
    }

    @Test
    fun ayniVeriHerSeferindeFarkliSifrelenir() = assertFalse(sifrele(veri(100)).contentEquals(sifrele(veri(100))))

    @Test
    fun yanlisParolaReddedilir() = hataVermeli(sifrele(veri(5000)), "Garaj-Şifresi2")

    @Test
    fun degistirilmisDosyaReddedilir() {
        val dosya = sifrele(veri(5000))
        // Tuz, nonce ön eki, verinin ortası ve doğrulama etiketi
        for (yer in listOf(15, 32, dosya.size / 2, dosya.size - 1)) {
            hataVermeli(dosya.copyOf().also { it[yer] = (it[yer].toInt() xor 1).toByte() })
        }
    }

    @Test
    fun yarimDosyaReddedilir() {
        val dosya = sifrele(veri(3_000_000))
        val blok = 1024 * 1024 + 16
        for (uzunluk in listOf(0, 20, 36, 36 + 10, 36 + blok, 36 + 2 * blok, dosya.size - 1)) {
            hataVermeli(dosya.copyOf(uzunluk))
        }
    }

    @Test
    fun yarimKalanYedekSaglamSayilmaz() = hataVermeli(sifrele(veri(5000), tamamla = false))

    @Test
    fun blokSirasiDegistirilemez() {
        val dosya = sifrele(veri(3_000_000))
        val blok = 1024 * 1024 + 16
        val b = 36
        hataVermeli(
            dosya.copyOfRange(0, b) + dosya.copyOfRange(b + blok, b + 2 * blok) +
                dosya.copyOfRange(b, b + blok) + dosya.copyOfRange(b + 2 * blok, dosya.size)
        )
    }

    @Test
    fun eskiZipYedegiSifreliSayilmaz() {
        assertTrue(YedekSifreleme.sifreliMi(ByteArrayInputStream(sifrele(veri(10)))))
        assertFalse(YedekSifreleme.sifreliMi(ByteArrayInputStream(byteArrayOf(0x50, 0x4B, 3, 4, 0, 0, 0, 0))))
        assertFalse(YedekSifreleme.sifreliMi(ByteArrayInputStream(ByteArray(0))))
    }
}
