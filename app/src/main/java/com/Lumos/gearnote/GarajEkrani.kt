package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

// 3. ekran: Garajım. Araçlar otomobil ve motosiklet olarak iki bölümde, 3 sütunlu kartlarla gösterilir.
class GarajEkrani : Fragment(R.layout.ekran_garaj) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.rvOtomobiller).layoutManager = GridLayoutManager(requireContext(), 3)
        view.findViewById<RecyclerView>(R.id.rvMotosikletler).layoutManager = GridLayoutManager(requireContext(), 3)
    }

    // onResume'da dolduruyoruz: detaydan / güncellemeden dönünce liste yenilensin diye
    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            val araclar = guvenliOku("Araçlar yüklenemedi") {
                Veritabani.getir(requireContext()).araclar().hepsiBilgileriyle()
            } ?: return@launch
            val view = view ?: return@launch
            // Tip artık modelden kesin olarak gelir (elle eklenenlerde kullanıcının seçtiği tip)
            val motosikletler = araclar.filter { it.tip == AracTipleri.MOTOSIKLET }
            val otomobiller = araclar - motosikletler.toSet()

            bolumuDoldur(view, R.id.tvOtomobillerim, R.id.rvOtomobiller, otomobiller)
            bolumuDoldur(view, R.id.tvMotosikletlerim, R.id.rvMotosikletler, motosikletler)
            view.findViewById<TextView>(R.id.tvBos).visibility =
                if (araclar.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    // Bölümde araç yoksa başlığı ve listeyi gizler, varsa 3 sütunlu listeyi doldurur.
    private fun bolumuDoldur(view: View, baslikId: Int, listeId: Int, araclar: List<AracBilgisi>) {
        val gorunurluk = if (araclar.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(baslikId).visibility = gorunurluk
        val liste = view.findViewById<RecyclerView>(listeId)
        liste.visibility = gorunurluk
        liste.adapter = AracKartlari(araclar) { arac ->
            (requireActivity() as AnaAktivite).ekranAc(AracDetayEkrani.yeni(arac.id))
        }
    }
}
