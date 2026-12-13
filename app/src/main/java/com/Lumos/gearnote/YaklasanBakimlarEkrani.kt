package com.Lumos.gearnote

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

// 5. ekran: Yaklaşan Bakımlar (tüm araçların). İki bölüm:
//  - Aracın Bakımları: üretici planı, genel öneriler, şanzıman yağı
//  - Eklenen Parçaların Bakımları: Parça Ekle'de ömrü girilen parçaların değişimleri (parca_id dolu olanlar)
class YaklasanBakimlarEkrani : Fragment(R.layout.ekran_yaklasan_bakimlar) {

    // Tamamlandı penceresindeki "Fiş Ekle" için kamera / galeri
    private val belgeEkleyici = BelgeEkleyici(this)

    // Bakım hatırlatmaları için bildirim izni: bu ekran ilk açıldığında bir kez sorulur.
    // Reddedilirse hatırlatmalar kapanır; Ayarlar > Bildirimler'den yeniden açılabilir.
    private val bildirimIzni = BildirimIzni(this) { verildi ->
        context?.let { BakimHatirlatici.ayarla(it, verildi) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        for (id in listOf(R.id.rvBakimlar, R.id.rvParcaBakimlari)) {
            view.findViewById<RecyclerView>(id).layoutManager = LinearLayoutManager(requireContext())
        }
        val context = requireContext()
        if (savedInstanceState == null && BakimHatirlatici.acikMi(context) &&
            !BakimHatirlatici.izinVar(context) && !BakimHatirlatici.izinSorulduMu(context)) {
            BakimHatirlatici.izinSoruldu(context)
            bildirimIzni.iste()
        }
    }

    override fun onResume() {
        super.onResume()
        listeyiDoldur()
    }

    private fun listeyiDoldur() {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(requireContext())
            val (bakimlar, araclar, parcalar) = guvenliOku("Yaklaşan bakımlar yüklenemedi") {
                Triple(
                    db.bakimlar().yaklasanlar(),
                    db.araclar().hepsiBilgileriyle().associateBy { it.id },
                    db.parcalar().hepsi().associateBy { it.id }
                )
            } ?: return@launch
            val view = view ?: return@launch

            // Parçadan gelenler bir listeye, geri kalanlar (aracın kendi bakımları) diğerine
            val (parcaBakimlari, aracBakimlari) = bakimlar.partition { it.parcaId != null }

            bolumuDoldur(view, R.id.tvBolumArac, R.id.rvBakimlar, aracBakimlari, araclar, parcalar)
            bolumuDoldur(view, R.id.tvBolumParca, R.id.rvParcaBakimlari, parcaBakimlari, araclar, parcalar)
            view.findViewById<TextView>(R.id.tvBakimYok).visibility =
                if (bakimlar.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    // Bölümde bakım yoksa başlığı ve listeyi gizler
    private fun bolumuDoldur(
        view: View, baslikId: Int, listeId: Int, bakimlar: List<Bakim>,
        araclar: Map<Long, AracBilgisi>, parcalar: Map<Long, Parca>
    ) {
        val gorunurluk = if (bakimlar.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(baslikId).visibility = gorunurluk
        view.findViewById<RecyclerView>(listeId).apply {
            visibility = gorunurluk
            adapter = BakimKartlari(bakimlar, araclar, parcalar) { bakim ->
                // Tamamlanınca bakım listeden çıkar, aracın geçmişine geçer
                val arac = araclar[bakim.aracId]
                BakimTamamlaPenceresi.goster(this@YaklasanBakimlarEkrani, belgeEkleyici, bakim,
                    arac?.gorunenAd.orEmpty(), arac?.km ?: 0) { listeyiDoldur() }
            }
        }
    }
}
