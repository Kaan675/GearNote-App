package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton

// 1. ekran: Ana ekran ("ARAÇ EKLE" butonu)
class AnaSayfaEkrani : Fragment(R.layout.ekran_ana_sayfa) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<MaterialButton>(R.id.btnAddVehicle).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(AracEkleEkrani())
        }
    }
}
