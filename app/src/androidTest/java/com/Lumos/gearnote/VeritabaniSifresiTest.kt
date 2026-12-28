package com.Lumos.gearnote

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Veritabanı şifrelemesinin telefonda çalışan testleri. Sadece kendi geçici dosyalarını kullanır, gearnote.db'ye dokunmaz.
@RunWith(AndroidJUnit4::class)
class VeritabaniSifresiTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val klasor = File(context.cacheDir, "sifre_testi")
    private val acik = File(klasor, "acik.db")
    private val sifreli = File(klasor, "sifreli.db")
    private val geri = File(klasor, "geri.db")
    private val anahtar = "x'${"0123456789abcdef".repeat(4)}'".toByteArray()

    @Before
    fun hazirla() {
        klasor.deleteRecursively()
        klasor.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(acik, null).use { db ->
            db.enableWriteAheadLogging() // Uygulamadaki gibi
            db.execSQL("CREATE TABLE araclarim (id INTEGER PRIMARY KEY AUTOINCREMENT, ad TEXT, km INTEGER)")
            repeat(500) { db.execSQL("INSERT INTO araclarim (ad, km) VALUES (?, ?)", arrayOf<Any>("Şahin $it", it * 1000)) }
            db.version = 11
        }
    }

    @After
    fun temizle() { klasor.deleteRecursively() }

    private fun oku(dosya: File): List<String> =
        SQLiteDatabase.openDatabase(dosya.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(11, db.version)
            db.rawQuery("SELECT id || ad || km FROM araclarim ORDER BY id", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
        }

    @Test
    fun kayitlarSifrelenipAynenGeriGelir() {
        val once = oku(acik)
        VeritabaniSifresi.sifrele(acik, sifreli, anahtar)
        VeritabaniSifresi.coz(sifreli, geri, anahtar)
        assertEquals(500, once.size)
        assertEquals(once, oku(geri))
    }

    @Test
    fun sifreliDosyadaDuzMetinYok() {
        assertTrue(VeritabaniSifresi.acikMi(acik))
        VeritabaniSifresi.sifrele(acik, sifreli, anahtar)
        assertFalse(VeritabaniSifresi.acikMi(sifreli))
        val icerik = String(sifreli.readBytes(), Charsets.ISO_8859_1)
        assertFalse(icerik.contains("araclarim"))
        assertFalse(icerik.contains("ahin 1"))
    }

    @Test
    fun yanlisAnahtarlaAcilmazVeDosyaSilinmez() {
        VeritabaniSifresi.sifrele(acik, sifreli, anahtar)
        val once = sifreli.readBytes()
        val yanlis = "x'${"f".repeat(64)}'".toByteArray()
        assertThrows(Exception::class.java) { VeritabaniSifresi.coz(sifreli, geri, yanlis) }
        assertArrayEquals(once, sifreli.readBytes())
        assertFalse(geri.exists())
    }
}
