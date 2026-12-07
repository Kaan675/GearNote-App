package com.Lumos.gearnote

import android.util.Log
import android.widget.Toast
import androidx.fragment.app.Fragment
import kotlinx.coroutines.CancellationException

// Ekranlar veritabanından okurken bir hata olursa uygulama çökmesin, kullanıcı anlaşılır bir mesaj görsün.
// Kullanım (coroutine içinde):
//   val araclar = guvenliOku("Araçlar yüklenemedi") { db.araclar().hepsiBilgileriyle() } ?: return@launch
// Hata olursa log'a yazılır, mesaj gösterilir ve null döner. Ekran kapanırken iptal (CancellationException)
// hata sayılmaz, olduğu gibi geçer.
inline fun <T> Fragment.guvenliOku(mesaj: String, islem: () -> T): T? =
    try {
        islem()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("GearNote", mesaj, e)
        context?.let { Toast.makeText(it, "$mesaj. Lütfen tekrar deneyin.", Toast.LENGTH_LONG).show() }
        null
    }
