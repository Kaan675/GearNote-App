package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

// 5. ekran: Yaklaşan Bakımlar (tüm araçların)
class YaklasanBakimlarEkrani : Fragment(R.layout.ekran_yaklasan_bakimlar) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.rvBakimlar).layoutManager = LinearLayoutManager(requireContext())
    }

    override fun onResume() {
        super.onResume()
        listeyiDoldur()
    }

    private fun listeyiDoldur() {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(requireContext())
            val bakimlar = db.bakimlar().yaklasanlar()
            val araclar = db.araclar().hepsiBilgileriyle().associateBy { it.id }
            val view = view ?: return@launch

            val liste = view.findViewById<RecyclerView>(R.id.rvBakimlar)
            liste.adapter = BakimKartlari(bakimlar, araclar) { bakim ->
                // Tamamlanınca bakım listeden çıkar, aracın geçmişine geçer
                val arac = araclar[bakim.aracId]
                BakimTamamlaPenceresi.goster(this@YaklasanBakimlarEkrani, bakim,
                    arac?.gorunenAd.orEmpty(), arac?.km ?: 0) { listeyiDoldur() }
            }

            val bos = bakimlar.isEmpty()
            liste.visibility = if (bos) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvBakimYok).visibility = if (bos) View.VISIBLE else View.GONE
        }
    }
}
