package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

// 3. ekran: Garajım. Araçlar otomobil ve motosiklet olarak iki bölümde, 3 sütunlu kartlarla gösterilir.
class GarajEkrani : Fragment(R.layout.ekran_garaj) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val otomobiller = AracDeposu.tipeGore(AracTipi.OTOMOBIL)
        val motosikletler = AracDeposu.tipeGore(AracTipi.MOTOSIKLET)

        bolumuDoldur(view, R.id.tvOtomobillerim, R.id.rvOtomobiller, otomobiller)
        bolumuDoldur(view, R.id.tvMotosikletlerim, R.id.rvMotosikletler, motosikletler)

        view.findViewById<TextView>(R.id.tvBos).visibility =
            if (otomobiller.isEmpty() && motosikletler.isEmpty()) View.VISIBLE else View.GONE
    }

    // Bölümde araç yoksa başlığı ve listeyi gizler, varsa 3 sütunlu listeyi doldurur.
    private fun bolumuDoldur(view: View, baslikId: Int, listeId: Int, araclar: List<Arac>) {
        val baslik = view.findViewById<TextView>(baslikId)
        val liste = view.findViewById<RecyclerView>(listeId)
        val gorunurluk = if (araclar.isEmpty()) View.GONE else View.VISIBLE
        baslik.visibility = gorunurluk
        liste.visibility = gorunurluk

        liste.layoutManager = GridLayoutManager(requireContext(), 3)
        liste.adapter = AracKartlari(araclar) { arac ->
            (requireActivity() as AnaAktivite).ekranAc(AracDetayEkrani.yeni(arac.id))
        }
    }
}
