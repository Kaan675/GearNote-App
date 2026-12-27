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

// Yedek dosyasının parolasını soran pencere. Parola hiçbir yere kaydedilmez.
object YedekParolaPenceresi {

    // Yedek alırken: yeni parola, iki kez yazılır
    fun yeniParola(context: Context, tamam: (CharArray) -> Unit) = goster(
        context,
        baslik = "Yedek parolası belirleyin",
        aciklama = "Yedek dosyanız bu parolayla şifrelenir (en az ${YedekSifreleme.EN_AZ_PAROLA} karakter).\n\n" +
            "Parolayı unutursanız yedek açılamaz: GearNote parolayı saklamaz ve sıfırlayamaz.",
        dugme = "Devam",
        yeni = true,
        hata = null,
        tamam = tamam
    )

    // Geri yüklerken: yedek alınırken belirlenen parola. hata: önceki denemenin sonucu
    fun parolaSor(context: Context, hata: String?, tamam: (CharArray) -> Unit) = goster(
        context,
        baslik = "Yedeğin parolası",
        aciklama = "Bu yedek şifreli. Yedeği alırken belirlediğiniz parolayı yazın.",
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

        // Düğme sonradan bağlanır: parola uygun değilse pencere kapanmaz, hata kutunun altında görünür
        pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val parola = et.text?.toString().orEmpty()
            when {
                yeni && parola.length < YedekSifreleme.EN_AZ_PAROLA ->
                    til.error = "En az ${YedekSifreleme.EN_AZ_PAROLA} karakter yazın"
                parola.isEmpty() -> til.error = "Parolayı yazın"
                yeni && parola != etTekrar.text?.toString().orEmpty() -> tilTekrar.error = "Parolalar aynı değil"
                else -> {
                    pencere.dismiss()
                    tamam(parola.toCharArray())
                }
            }
        }
    }
}
