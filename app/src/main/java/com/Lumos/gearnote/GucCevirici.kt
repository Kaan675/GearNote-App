package com.Lumos.gearnote

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlin.math.abs
import kotlin.math.roundToInt

// Ruhsatta motor gücü kW yazar; katalog ve satıcılar beygir (PS) kullanır. Bu çevirici iki yönlü çevirir.
//  - Menü > Güç Çevirici ekranı (GucCeviriciEkrani)
//  - Araç Ekle > "Ruhsatta kW mı yazıyor?" penceresi: o güce yakın motorları gösterir, dokununca seçilir
// Katsayılar tanım gereğidir (tahmin değil): 1 PS = 735,49875 W, 1 hp (mekanik) = 745,69987 W.
object GucCevirici {

    const val PS_KATSAYI = 1.35962 // 1 kW kaç PS (metrik beygir)
    const val HP_KATSAYI = 1.34102 // 1 kW kaç hp (mekanik, ABD/İngiltere)
    private const val YAKIN_FARK = 3 // Katalogdaki güç bu kadar beygir farkla "yakın" sayılır (yuvarlama farkları)

    // "135", "110,3", "110.3" okunur; boş, sıfır ya da anlamsız büyük değer null döner
    fun kwOku(yazi: String): Double? =
        yazi.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 2000 }

    fun ps(kw: Double): Int = (kw * PS_KATSAYI).roundToInt()
    fun hp(kw: Double): Int = (kw * HP_KATSAYI).roundToInt()

    // Beygirden kW'ye: ruhsattaki gibi bir ondalık ("135,3"); tam sayıysa ondalıksız ("135")
    fun kwYazisi(ps: Double): String {
        val kw = Math.round(ps / PS_KATSAYI * 10) / 10.0
        return if (kw % 1.0 == 0.0) kw.toLong().toString() else kw.toString().replace('.', ',')
    }

    // guc_cevirici.xml'i bağlar: hangi kutuya yazılırsa diğeri hesaplanır.
    // Her değişimde güç kW olarak (geçersiz / boşsa null) bildirilir.
    fun bagla(gorunum: View, degisince: (kw: Double?) -> Unit = {}): TextInputEditText {
        val tilKw = gorunum.findViewById<TextInputLayout>(R.id.tilKw)
        val tilPs = gorunum.findViewById<TextInputLayout>(R.id.tilPs)
        val etKw = gorunum.findViewById<TextInputEditText>(R.id.etKw)
        val etPs = gorunum.findViewById<TextInputEditText>(R.id.etPs)
        val tvHp = gorunum.findViewById<TextView>(R.id.tvHp)

        // Kod bir kutuya yazarken o kutunun dinleyicisi çalışmasın: yoksa iki kutu birbirini sonsuza dek yazardı
        var programatik = false
        fun digerine(kutu: TextInputEditText, yazi: String) {
            programatik = true
            kutu.setText(yazi)
            programatik = false
        }
        fun sonuc(kw: Double?) {
            tvHp.visibility = if (kw == null) View.GONE else View.VISIBLE
            if (kw != null) tvHp.text = "${hp(kw)} hp (mekanik)"
            degisince(kw)
        }

        etKw.doAfterTextChanged { yazi ->
            if (programatik) return@doAfterTextChanged
            val metin = yazi?.toString().orEmpty()
            val kw = kwOku(metin)
            // Boş kutuda hata gösterilmez; yazılmış ama okunamayan değerde gösterilir
            tilKw.error = if (kw == null && metin.isNotBlank()) "Geçerli bir kW değeri yazın" else null
            tilPs.error = null
            digerine(etPs, kw?.let { ps(it).toString() }.orEmpty())
            sonuc(kw)
        }
        etPs.doAfterTextChanged { yazi ->
            if (programatik) return@doAfterTextChanged
            val metin = yazi?.toString().orEmpty()
            val ps = kwOku(metin) // Aynı okuma kuralı (virgül/nokta, 0 < değer <= 2000)
            tilPs.error = if (ps == null && metin.isNotBlank()) "Geçerli bir beygir değeri yazın" else null
            tilKw.error = null
            digerine(etKw, ps?.let { kwYazisi(it) }.orEmpty())
            sonuc(ps?.let { it / PS_KATSAYI })
        }
        return etKw
    }

    // Araç Ekle'deki pencere. motorlar boşsa (marka/model/yıl seçilmedi ya da motor elle yazılıyor)
    // sadece çevirir; doluysa o güce yakın motorları listeler, dokunulan motor secildi() ile bildirilir.
    fun pencereGoster(context: Context, motorlar: List<Motor>, secildi: (Motor) -> Unit) {
        val gorunum = LayoutInflater.from(context).inflate(R.layout.guc_cevirici, null)
        val yogunluk = context.resources.displayMetrics.density
        val kenar = (24 * yogunluk).toInt()
        gorunum.setPadding(kenar, (8 * yogunluk).toInt(), kenar, (8 * yogunluk).toInt())
        val kutu = gorunum.findViewById<LinearLayout>(R.id.llYakinMotorlar)

        val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Güç Çevirici")
            .setView(gorunum)
            .setNegativeButton("Kapat", null)
            .create()

        val etKw = bagla(gorunum) { kw ->
            kutu.removeAllViews()
            if (kw == null || motorlar.isEmpty()) {
                kutu.visibility = View.GONE
                return@bagla
            }
            // Katalogdaki güç PS'dir; bazı kaynaklar mekanik hp yazmış olabilir, ikisine de bakılır
            val ps = ps(kw); val hp = hp(kw)
            val yakinlar = motorlar
                .filter { m -> m.gucHp != null && (abs(m.gucHp - ps) <= YAKIN_FARK || abs(m.gucHp - hp) <= YAKIN_FARK) }
                .sortedBy { abs(it.gucHp!! - ps) }
            kutu.visibility = View.VISIBLE
            kutu.addView(yazi(context, if (yakinlar.isEmpty()) "Listede bu güce yakın motor yok."
                else "Bu güçteki motorlar (dokunup seçin):", 13f, R.color.gn_yazi_soluk, 8))
            yakinlar.forEach { motor ->
                val satir = yazi(context, AracEkleEkrani.motorEtiketi(motor), 16f, R.color.gn_menu_secili_yazi, 0)
                val dolgu = (12 * yogunluk).toInt()
                satir.setPadding(0, dolgu, 0, dolgu)
                satir.setBackgroundResource(TypedValue().also {
                    context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
                }.resourceId)
                satir.setOnClickListener { secildi(motor); pencere.dismiss() }
                kutu.addView(satir)
            }
        }

        // Pencere açılınca klavye hemen çıksın: kullanıcı doğrudan kW yazar
        pencere.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        pencere.show()
        etKw.requestFocus()
    }

    private fun yazi(context: Context, metin: String, boyut: Float, renk: Int, ustBoslukDp: Int) =
        TextView(context).apply {
            text = metin
            textSize = boyut
            setTextColor(ContextCompat.getColor(context, renk))
            setPadding(0, (ustBoslukDp * context.resources.displayMetrics.density).toInt(), 0, 0)
        }
}
