package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment

// Menü > Güç Çevirici: ruhsattaki kW'yi beygire çevirir. Hesaplama GucCevirici.kt'de (Araç Ekle penceresiyle ortak).
class GucCeviriciEkrani : Fragment(R.layout.ekran_guc_cevirici) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        GucCevirici.bagla(view)
    }
}
