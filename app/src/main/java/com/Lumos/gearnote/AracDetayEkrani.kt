package com.Lumos.gearnote

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton

// Araç detayı: Garajım'da bir araç kartına dokununca açılır.
class AracDetayEkrani : Fragment(R.layout.ekran_arac_detay) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"

        fun yeni(aracId: Long) = AracDetayEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }
    }

    private val aracId: Long get() = requireArguments().getLong(ARG_ARAC_ID)

    // onResume'da dolduruyoruz: güncelleme formundan dönünce yeni bilgiler görünsün diye.
    override fun onResume() {
        super.onResume()
        doldur()
    }

    private fun doldur() {
        val view = requireView()
        val arac = AracDeposu.bul(aracId) ?: run {
            parentFragmentManager.popBackStack() // Araç bulunamazsa geri dön
            return
        }

        // 1. Başlık ve araç bilgileri
        view.findViewById<ImageView>(R.id.imgAracDetay).setImageResource(
            if (arac.tip == AracTipi.MOTOSIKLET) R.drawable.motosiklet else R.drawable.otomobil
        )
        view.findViewById<TextView>(R.id.tvAracBaslik).text = "${arac.marka} ${arac.model}"

        val bilgiler = view.findViewById<LinearLayout>(R.id.llAracBilgileri)
        bilgiler.removeAllViews()
        satirEkle(bilgiler, "Üretim Yılı", arac.yil.toString())
        satirEkle(bilgiler, "Km", arac.km.binlikNokta())
        satirEkle(bilgiler, "Motor Hacmi", arac.motorHacmi)
        satirEkle(bilgiler, "Çekiş", arac.cekis)

        // 2. Teknik bilgiler: kitapçık kataloğu Room aşamasında gelecek, şimdilik "bulunamadı" yazısı görünür.

        // Takılı parçalar: en fazla 3 tanesi özet olarak, gerisi "Tüm Parçalar" ekranında
        val takiliParcalar = ParcaDeposu.aracinParcalari(arac.id).filter { it.takili }
        val parcaListesi = view.findViewById<RecyclerView>(R.id.rvAracParcalari)
        parcaListesi.layoutManager = LinearLayoutManager(requireContext())
        parcaListesi.adapter = ParcaKartlari(takiliParcalar.take(3), kategoriBasliklari = false) { parca ->
            (requireActivity() as AnaAktivite).ekranAc(ParcaEkleEkrani.guncelle(parca.id))
        }
        parcaListesi.visibility = if (takiliParcalar.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvParcaOzetYok).visibility =
            if (takiliParcalar.isEmpty()) View.VISIBLE else View.GONE
        view.findViewById<MaterialButton>(R.id.btnTumParcalar).apply {
            text = if (takiliParcalar.size > 3) "Tüm Parçalar (${takiliParcalar.size})" else "Tüm Parçalar"
            setOnClickListener {
                (requireActivity() as AnaAktivite).ekranAc(ParcalarEkrani.yeni(arac.id))
            }
        }

        // 3. Bu araca ait yaklaşan bakımlar
        val bakimlar = BakimDeposu.yaklasanlar(arac.id)
        val liste = view.findViewById<RecyclerView>(R.id.rvAracBakimlari)
        liste.layoutManager = LinearLayoutManager(requireContext())
        liste.adapter = BakimKartlari(bakimlar) { bakim ->
            // Tamamlanınca ekranı yeniden doldur: bakım geçmişe geçer, km değişmiş olabilir
            BakimTamamlaPenceresi.goster(this, bakim) { doldur() }
        }
        liste.visibility = if (bakimlar.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvAracBakimYok).visibility =
            if (bakimlar.isEmpty()) View.VISIBLE else View.GONE

        // 4. Bakım geçmişi (en yeni en üstte)
        val gecmis = BakimDeposu.gecmis(arac.id)
        val gecmisListesi = view.findViewById<RecyclerView>(R.id.rvBakimGecmisi)
        gecmisListesi.layoutManager = LinearLayoutManager(requireContext())
        gecmisListesi.adapter = GecmisBakimKartlari(gecmis)
        gecmisListesi.visibility = if (gecmis.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvGecmisYok).visibility =
            if (gecmis.isEmpty()) View.VISIBLE else View.GONE

        // 5. Bilgileri Güncelle: aynı formu bu aracın bilgileriyle dolu açar
        view.findViewById<MaterialButton>(R.id.btnGuncelle).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(AracEkleEkrani.guncelle(arac.id))
        }
    }

    private fun satirEkle(kutu: LinearLayout, etiket: String, deger: String) {
        val satir = LayoutInflater.from(requireContext()).inflate(R.layout.satir_bilgi, kutu, false)
        satir.findViewById<TextView>(R.id.tvEtiket).text = etiket
        satir.findViewById<TextView>(R.id.tvDeger).text = deger
        kutu.addView(satir)
    }
}
