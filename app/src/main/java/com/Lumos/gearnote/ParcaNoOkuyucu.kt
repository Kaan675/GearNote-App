package com.Lumos.gearnote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Parça etiketinin fotoğrafından parça numarası okur (ML Kit metin tanıma, telefonun içinde, internetsiz).
//
// 1) Fotoğraf küçültülerek açılır: 12 MP'lik bir fotoğraf tam boyutta ~48 MB bellek tutar; metin tanıma için
//    uzun kenarı 2048 piksel yeterli (~16 MB). İş bitince bitmap hemen bırakılır (recycle).
// 2) ML Kit fotoğraftaki yazıları satır satır çıkarır.
// 3) Satırlardan parça numarasına benzeyenler seçilir: harf + rakam, boşluk / tire / nokta olabilir,
//    en az 3 rakam, toplam 5–20 karakter. Örn. "06H115562", "1K0 698 151 A", "0 986 452 041".
object ParcaNoOkuyucu {

    private const val UZUN_KENAR = 2048
    private const val EN_COK_ADAY = 6

    // Okunan aday numaralar, en olası olan başta. Hiç bulunamazsa boş liste.
    // Fotoğraf açılamazsa ya da metin tanıma çalışmazsa hata fırlatır (çağıran mesaj gösterir).
    suspend fun oku(context: Context, adres: Uri): List<String> {
        val resim = withContext(Dispatchers.IO) { kucukAc(context, adres) } ?: error("Fotoğraf açılamadı")
        val tanima = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val metin = suspendCancellableCoroutine { devam ->
                tanima.process(InputImage.fromBitmap(resim, 0))
                    .addOnSuccessListener { devam.resume(it) }
                    .addOnFailureListener { devam.resumeWithException(it) }
            }
            val satirlar = metin.textBlocks.flatMap { blok -> blok.lines.map { it.text } }
            return adaylar(satirlar)
        } finally {
            tanima.close()   // Modelin tuttuğu bellek bırakılır
            resim.recycle()
        }
    }

    // Yazı satırlarından parça numarasına benzeyenleri seçer ve sıralar (rakamı çok olan önce)
    fun adaylar(satirlar: List<String>): List<String> {
        val bulunan = mutableListOf<String>()
        for (satir in satirlar) {
            // "Part No: 06H115562" gibi satırlarda iki noktadan sonrası alınır
            val parca = satir.substringAfterLast(':').trim().uppercase()
            val numara = parca.replace(Regex("\\s+"), " ")
            val sade = numara.filter { it.isLetterOrDigit() }
            val rakam = sade.count { it.isDigit() }
            val uygun = NUMARA_DESENI.matches(numara) && sade.length in 5..20 && rakam >= 3
            if (uygun && bulunan.none { it.filter(Char::isLetterOrDigit) == sade }) bulunan += numara
        }
        return bulunan.sortedByDescending { n -> n.count { it.isDigit() } }.take(EN_COK_ADAY)
    }

    // Sadece büyük harf, rakam ve aralarında tek boşluk / tire / nokta / eğik çizgi
    private val NUMARA_DESENI = Regex("[A-Z0-9]+([ ./-][A-Z0-9]+)*")

    // Fotoğrafı, uzun kenarı UZUN_KENAR'ı geçmeyecek şekilde küçülterek açar ve telefonun döndürme bilgisine
    // (EXIF) göre düzeltir. Açılamazsa null.
    private fun kucukAc(context: Context, adres: Uri): Bitmap? {
        val cozucu = context.contentResolver
        // Önce sadece boyutlar okunur (piksel belleğe alınmaz). Bu modda decodeStream her zaman null döner,
        // boyutları "boyut" nesnesine yazar; bu yüzden dönen değere bakılmaz, sadece dosyanın açılması kontrol edilir.
        val boyut = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val akis = cozucu.openInputStream(adres) ?: return null
        akis.use { BitmapFactory.decodeStream(it, null, boyut) }
        if (boyut.outWidth <= 0 || boyut.outHeight <= 0) return null

        // inSampleSize: 2 ise her 2x2 pikselden biri alınır (bellek 4'te 1'e iner)
        var oran = 1
        while (maxOf(boyut.outWidth, boyut.outHeight) / (oran * 2) >= UZUN_KENAR) oran *= 2
        val secenek = BitmapFactory.Options().apply { inSampleSize = oran }
        val resim = cozucu.openInputStream(adres)?.use { BitmapFactory.decodeStream(it, null, secenek) } ?: return null

        val aci = cozucu.openInputStream(adres)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (aci == 0f) return resim
        val dondurulmus = Bitmap.createBitmap(resim, 0, 0, resim.width, resim.height, Matrix().apply { postRotate(aci) }, true)
        if (dondurulmus !== resim) resim.recycle()
        return dondurulmus
    }
}
