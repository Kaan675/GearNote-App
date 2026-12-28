package com.Lumos.gearnote

import android.content.Context
import android.content.DialogInterface
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

// Yedek dosyasının PIN'ini soran pencere (sayısal tuş takımı açılır). PIN hiçbir yere kaydedilmez.
object YedekParolaPenceresi {

    // Yedek alırken: yeni PIN, iki kez yazılır
    fun yeniParola(context: Context, tamam: (CharArray) -> Unit) = goster(
        context,
        baslik = "Yedek PIN'i belirleyin",
        aciklama = "Yedek dosyanız bu PIN ile şifrelenir (en az ${YedekSifreleme.EN_AZ_PIN} rakam, uzun PIN daha güvenlidir).\n\n" +
            "PIN'i unutursanız yedek açılamaz: GearNote PIN'i saklamaz ve sıfırlayamaz.",
        dugme = "Devam",
        yeni = true,
        hata = null,
        tamam = tamam
    )

    // Geri yüklerken: yedek alınırken belirlenen PIN. dosyaAdi: yanlış dosya seçildiyse fark edilsin. hata: önceki denemenin sonucu
    fun parolaSor(context: Context, dosyaAdi: String?, hata: String?, tamam: (CharArray) -> Unit) = goster(
        context,
        baslik = "Yedeğin PIN'i",
        aciklama = (if (dosyaAdi == null) "" else "Dosya: $dosyaAdi\n\n") +
            "Bu yedek şifreli. Yedeği alırken belirlediğiniz PIN'i yazın.",
        dugme = "Aç",
        yeni = false,
        hata = hata,
        tamam = tamam
    )

    private fun goster(
        context: Context, baslik: String, aciklama: String, dugme: String,
        yeni: Boolean, hata: String?, tamam: (CharArray) -> Unit
    ) {
        val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_yedek_parola, null)
        val til = gorunum.findViewById<TextInputLayout>(R.id.tilParola)
        val tilTekrar = gorunum.findViewById<TextInputLayout>(R.id.tilParolaTekrar)
        val et = gorunum.findViewById<TextInputEditText>(R.id.etParola)
        val etTekrar = gorunum.findViewById<TextInputEditText>(R.id.etParolaTekrar)
        gorunum.findViewById<TextView>(R.id.tvParolaAciklama).text = aciklama
        tilTekrar.visibility = if (yeni) View.VISIBLE else View.GONE
        til.error = hata
        et.doAfterTextChanged { til.error = null }
        etTekrar.doAfterTextChanged { tilTekrar.error = null }

        val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle(baslik)
            .setView(gorunum)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton(dugme, null)
            .show()

        // Düğme sonradan bağlanır: PIN uygun değilse pencere kapanmaz, hata kutunun altında görünür
        pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val parola = et.text?.toString().orEmpty()
            when {
                yeni && parola.length < YedekSifreleme.EN_AZ_PIN ->
                    til.error = "En az ${YedekSifreleme.EN_AZ_PIN} rakam yazın"
                parola.isEmpty() -> til.error = "PIN'i yazın"
                yeni && parola != etTekrar.text?.toString().orEmpty() -> tilTekrar.error = "PIN'ler aynı değil"
                else -> {
                    pencere.dismiss()
                    tamam(parola.toCharArray())
                }
            }
        }
    }
}
