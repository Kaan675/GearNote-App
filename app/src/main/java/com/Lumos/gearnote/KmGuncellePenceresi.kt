package com.Lumos.gearnote

import android.content.Context
import android.content.DialogInterface
import android.util.Log
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// "Km'nizi güncelleyin" penceresi. Uygulama aracın gerçek km'sini bilemez; bakımların km'ye göre
// doğru hatırlatılması için kullanıcıdan haftada bir güncel km istenir.
//  - Açılışta: km'si 7 günden uzun süredir girilmemiş araçlar için (AnaAktivite)
//  - "Km'nizi güncelleyin" bildirimine dokununca
//  - Araç detayında Km satırına dokununca (sadece o araç)
// Yeni km eskisinden küçük olamaz. Kaydedilince yaklaşan bakımlar hemen kontrol edilir.
object KmGuncellePenceresi {

    // ertelenebilir: "Sonra" denince 7 gün boyunca açılışta tekrar sorulmaz (araç detayından açılınca gerekmez)
    fun goster(
        context: Context, kapsam: CoroutineScope, araclar: List<AracBilgisi>,
        ertelenebilir: Boolean, bitince: () -> Unit = {}
    ) {
        if (araclar.isEmpty()) return
        val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_km_guncelle, null)
        val kutu = gorunum.findViewById<LinearLayout>(R.id.llKmKutulari)

        // Her araç için bir satır; kutu mevcut km ile dolu gelir (değişmediyse kullanıcı sadece onaylar)
        val satirlar = araclar.map { arac ->
            val satir = LayoutInflater.from(context).inflate(R.layout.satir_km, kutu, false)
            satir.findViewById<TextView>(R.id.tvKmArac).text = arac.gorunenAd
            satir.findViewById<TextView>(R.id.tvKmSonKayit).text =
                "Son kayıt: ${arac.km.binlikNokta()} km (${BakimHatirlatici.kacGunOnce(arac.kmTarihi)})"
            val et = satir.findViewById<TextInputEditText>(R.id.etKmYeni)
            et.addTextChangedListener(BinlikNoktaIzleyici(et))
            et.setText(arac.km.binlikNokta())
            kutu.addView(satir)
            Triple(arac, satir.findViewById<TextInputLayout>(R.id.tilKmYeni), et)
        }

        val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Km'nizi güncelleyin")
            .setMessage("Bakımları km'ye göre doğru hatırlatabilmemiz için aracınızın güncel km'sini girin.")
            .setView(gorunum)
            .setNegativeButton(if (ertelenebilir) "Sonra" else "Vazgeç") { _, _ ->
                if (ertelenebilir) BakimHatirlatici.kmSormayiErtele(context)
            }
            .setPositiveButton("Güncelle", null) // Tıklama aşağıda: hata varsa pencere kapanmasın
            .show()

        pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            // Her kutu kontrol edilir; hepsi geçerliyse kaydedilir
            val yeniKmler = satirlar.map { (arac, til, et) ->
                val km = et.text.toString().noktasizSayi()
                til.error = when {
                    km == null -> "Km'yi yazın"
                    km < arac.km -> "Km, son kayıttan (${arac.km.binlikNokta()}) küçük olamaz"
                    else -> null
                }
                arac to km
            }
            if (satirlar.any { it.second.error != null }) return@setOnClickListener

            val db = Veritabani.getir(context)
            pencere.getButton(DialogInterface.BUTTON_POSITIVE).isEnabled = false
            kapsam.launch {
                try {
                    db.withTransaction {
                        for ((arac, km) in yeniKmler) db.araclar().kmGuncelle(arac.id, km!!)
                    }
                    Toast.makeText(context, "Km güncellendi", Toast.LENGTH_SHORT).show()
                    pencere.dismiss()
                    bitince()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GearNote", "Km güncellenemedi", e)
                    Toast.makeText(context, "Km güncellenemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
                    pencere.getButton(DialogInterface.BUTTON_POSITIVE).isEnabled = true
                    return@launch
                }
                // Yeni km ile bakıma 1.000 km kalmışsa bildirim hemen gelsin (ertesi günü beklemeden)
                try {
                    BakimHatirlatici.kontrolEt(context.applicationContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GearNote", "Bakım hatırlatma kontrolü yapılamadı", e)
                }
            }
        }
    }
}
