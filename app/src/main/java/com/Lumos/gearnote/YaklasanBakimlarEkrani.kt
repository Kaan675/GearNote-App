package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// 5. ekran: Yaklaşan Bakımlar
class YaklasanBakimlarEkrani : Fragment(R.layout.ekran_yaklasan_bakimlar) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.rvBakimlar).layoutManager = LinearLayoutManager(requireContext())
        listeyiDoldur()
    }

    private fun listeyiDoldur() {
        val view = requireView()
        val bakimlar = BakimDeposu.yaklasanlar()

        val liste = view.findViewById<RecyclerView>(R.id.rvBakimlar)
        liste.adapter = BakimKartlari(bakimlar) { bakim ->
            // Tamamlanınca bakım listeden çıkar, aracın geçmişine geçer
            BakimTamamlaPenceresi.goster(this, bakim) { listeyiDoldur() }
        }

        val bos = bakimlar.isEmpty()
        liste.visibility = if (bos) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvBakimYok).visibility = if (bos) View.VISIBLE else View.GONE
    }
}
