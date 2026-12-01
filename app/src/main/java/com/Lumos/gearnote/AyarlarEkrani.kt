package com.Lumos.gearnote

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RadioGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment

// Menü > Ayarlar. Şimdilik sadece görünüm: Koyu (varsayılan), Açık, Sistem ayarına uy.
class AyarlarEkrani : Fragment(R.layout.ekran_ayarlar) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val grup = view.findViewById<RadioGroup>(R.id.rgGorunum)
        grup.check(
            when (Gorunum.secili(requireContext())) {
                Gorunum.ACIK -> R.id.rbAcik
                Gorunum.SISTEM -> R.id.rbSistem
                else -> R.id.rbKoyu
            }
        )
        // Seçim değişince kaydedilir ve hemen uygulanır (ekran yeni renklerle yeniden çizilir)
        grup.setOnCheckedChangeListener { _, id ->
            val secim = when (id) {
                R.id.rbAcik -> Gorunum.ACIK
                R.id.rbSistem -> Gorunum.SISTEM
                else -> Gorunum.KOYU
            }
            Gorunum.kaydet(requireContext(), secim)
            Gorunum.uygula(requireContext())
        }
    }
}

// Uygulamanın görünümü (tema). Seçim telefonda saklanır; AnaAktivite açılırken uygular.
// Renkler: açık tema values/colors.xml, koyu tema values-night/colors.xml.
object Gorunum {
    const val KOYU = "koyu"
    const val ACIK = "acik"
    const val SISTEM = "sistem"

    private fun ayarlar(context: Context) = context.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    fun secili(context: Context): String = ayarlar(context).getString("gorunum", KOYU) ?: KOYU

    fun kaydet(context: Context, secim: String) = ayarlar(context).edit().putString("gorunum", secim).apply()

    fun uygula(context: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (secili(context)) {
                ACIK -> AppCompatDelegate.MODE_NIGHT_NO
                SISTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                else -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }
}
