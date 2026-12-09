package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton

// Parçalar ekranı: araç detayındaki "Tümünü Gör" ile açılır.
class ParcalarEkrani : Fragment(R.layout.ekran_parcalar) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"

        fun yeni(aracId: Long) = ParcalarEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }
    }

    private val aracId: Long get() = requireArguments().getLong(ARG_ARAC_ID)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.rvParcalar).layoutManager = LinearLayoutManager(requireContext())
        view.findViewById<MaterialButton>(R.id.btnParcaEkle).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(ParcaEkleEkrani.yeni(aracId))
        }
    }

    // onResume'da dolduruyoruz: parça ekleyip/güncelleyip dönünce liste yenilensin diye.
    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(requireContext())
            val (arac, parcalar, belgeler) = guvenliOku("Parçalar yüklenemedi") {
                Triple(
                    db.araclar().bilgileriyle(aracId),
                    db.parcalar().aracinParcalari(aracId).ekranSirasi(),
                    // Kartlardaki 📎 için: parça id -> belgeleri
                    db.kitapciklar().aracinBelgeleri(aracId).filter { it.parcaId != null }.groupBy { it.parcaId!! }
                )
            } ?: return@launch
            val view = view ?: return@launch

            view.findViewById<TextView>(R.id.tvParcalarBaslik).text = "${arac?.gorunenAd.orEmpty()} – Parçalar"
            val liste = view.findViewById<RecyclerView>(R.id.rvParcalar)
            liste.adapter = ParcaKartlari(parcalar, kategoriBasliklari = true, belgeler,
                { BelgeEkleyici.belgeleriAc(requireContext(), it) }) { parca ->
                (requireActivity() as AnaAktivite).ekranAc(ParcaEkleEkrani.guncelle(parca.id))
            }
            liste.visibility = if (parcalar.isEmpty()) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvParcaYok).visibility =
                if (parcalar.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}
