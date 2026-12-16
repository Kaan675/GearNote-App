package com.Lumos.gearnote

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import kotlinx.coroutines.launch
import java.time.LocalDate

// Masraflar: Araç Detayı'ndaki Masraflar kartına dokununca açılır.
// Bakım geçmişindeki tutarlar ve parçaların fiyatları (parça + işçilik) toplanır; tutarı girilmemiş kayıtlar katılmaz.
class MasraflarEkrani : Fragment(R.layout.ekran_masraflar) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"
        fun yeni(aracId: Long) = MasraflarEkrani().apply { arguments = bundleOf(ARG_ARAC_ID to aracId) }
    }

    private val aracId: Long get() = requireArguments().getLong(ARG_ARAC_ID)

    override fun onResume() {
        super.onResume()
        doldur()
    }

    private fun doldur() {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(requireContext())
            val (arac, gecmis, parcalar) = guvenliOku("Masraflar yüklenemedi") {
                Triple(db.araclar().bilgileriyle(aracId), db.bakimlar().aracinGecmisi(aracId), db.parcalar().aracinParcalari(aracId))
            } ?: return@launch
            val view = view ?: return@launch
            arac ?: run { viewLifecycleOwner.withStarted { parentFragmentManager.popBackStack() }; return@launch }

            view.findViewById<TextView>(R.id.tvMasrafBaslik).text = "${arac.gorunenAd} – Masraflar"
            val ozet = Masraflar.hesapla(gecmis, parcalar)
            val bos = ozet.kalemler.isEmpty()
            view.findViewById<TextView>(R.id.tvMasrafYok).visibility = if (bos) View.VISIBLE else View.GONE
            view.findViewById<LinearLayout>(R.id.llMasrafIcerik).visibility = if (bos) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvMasrafNot).apply {
                text = "Tutarı girilmemiş ${ozet.tutarsizSayisi} kayıt hesaba katılmadı."
                visibility = if (ozet.tutarsizSayisi > 0) View.VISIBLE else View.GONE
            }
            if (bos) return@launch

            // 1. Toplam / Bakım / Parça
            val ozetKutusu = view.findViewById<LinearLayout>(R.id.llMasrafOzet)
            ozetKutusu.removeAllViews()
            satirEkle(ozetKutusu, "Toplam", ozet.toplam.tl())
            satirEkle(ozetKutusu, "Bakım", ozet.bakimToplami.tl())
            satirEkle(ozetKutusu, "Parça", ozet.parcaToplami.tl())
            satirEkle(ozetKutusu, "Bu yıl (${LocalDate.now().year})", (ozet.yillar[LocalDate.now().year] ?: 0).tl())

            // 2. Yıllara göre çubuklar: en yüksek yıl tam dolu, diğerleri ona oranla
            val yilKutusu = view.findViewById<LinearLayout>(R.id.llMasrafYillar)
            yilKutusu.removeAllViews()
            val enYuksek = ozet.yillar.values.maxOrNull()?.coerceAtLeast(1) ?: 1
            for ((yil, tutar) in ozet.yillar) {
                val satir = LayoutInflater.from(requireContext()).inflate(R.layout.satir_masraf_yil, yilKutusu, false)
                satir.findViewById<TextView>(R.id.tvYil).text = yil?.toString() ?: "Tarihsiz"
                satir.findViewById<TextView>(R.id.tvYilTutar).text = tutar.tl()
                val oran = tutar.toFloat() / enYuksek
                (satir.findViewById<View>(R.id.vCubuk).layoutParams as LinearLayout.LayoutParams).weight = oran
                (satir.findViewById<View>(R.id.vBosluk).layoutParams as LinearLayout.LayoutParams).weight = 1f - oran
                yilKutusu.addView(satir)
            }

            // 3. En pahalı 5 kalem: "Turbo (parça, 2025)    4.250 ₺"
            val kalemKutusu = view.findViewById<LinearLayout>(R.id.llMasrafKalemler)
            kalemKutusu.removeAllViews()
            for (kalem in ozet.kalemler.sortedByDescending { it.tutar }.take(5)) {
                val ne = listOfNotNull(kalem.tur, kalem.tarih?.year?.toString()).joinToString(", ")
                satirEkle(kalemKutusu, "${kalem.ad} ($ne)", kalem.tutar.tl())
            }
        }
    }

    private fun satirEkle(kutu: LinearLayout, etiket: String, deger: String) {
        val satir = LayoutInflater.from(requireContext()).inflate(R.layout.satir_bilgi, kutu, false)
        satir.findViewById<TextView>(R.id.tvEtiket).text = etiket
        satir.findViewById<TextView>(R.id.tvDeger).text = deger
        kutu.addView(satir)
    }
}

// Masraf hesabı (Araç Detayı'ndaki özet kart da kullanır)
object Masraflar {

    data class Kalem(val ad: String, val tur: String, val tarih: LocalDate?, val tutar: Int)

    data class Ozet(
        val kalemler: List<Kalem>,
        val bakimToplami: Int,
        val parcaToplami: Int,
        val yillar: Map<Int?, Int>,  // Yıl -> toplam (yeniden eskiye, tarihsizler en sonda)
        val tutarsizSayisi: Int      // Tutarı / fiyatı girilmemiş kayıt sayısı
    ) {
        val toplam get() = bakimToplami + parcaToplami
    }

    fun hesapla(gecmis: List<GecmisBakim>, parcalar: List<Parca>): Ozet {
        val bakimKalemleri = gecmis.filter { (it.tutar ?: 0) > 0 }
            .map { Kalem(it.islem, "bakım", it.tarih, it.tutar!!) }
        val parcaKalemleri = parcalar.filter { (it.fiyat ?: 0) > 0 }
            .map { Kalem(it.ad, "parça", it.takilmaTarihi, it.fiyat!!) }
        val kalemler = bakimKalemleri + parcaKalemleri

        // Kotlin: groupBy + sumOf  ~  C# LINQ GroupBy(...).ToDictionary(g => g.Key, g => g.Sum(...))
        val yillar = kalemler.groupBy { it.tarih?.year }
            .mapValues { (_, liste) -> liste.sumOf { it.tutar } }
            .toSortedMap(compareByDescending<Int?> { it != null }.thenByDescending { it })

        // Araçla birlikte gelen parçaların fiyatı genelde bilinmez; eksik sayılmaz
        val tutarsiz = gecmis.count { it.tutar == null } + parcalar.count { it.fiyat == null && !it.araclaGeldi }
        return Ozet(kalemler, bakimKalemleri.sumOf { it.tutar }, parcaKalemleri.sumOf { it.tutar }, yillar, tutarsiz)
    }
}

// 12450 -> "12.450 ₺"
fun Int.tl(): String = "${binlikNokta()} ₺"
