package com.Lumos.gearnote

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import java.time.format.DateTimeFormatter

// Yaklaşan bakım kartlarını listeler. 5. ekranda ve araç detayında kullanılır.
class BakimKartlari(
    private val bakimlar: List<Bakim>,
    private val araclar: Map<Long, AracBilgisi>, // arac_id -> araç (ad ve km için)
    private val tamamlandiTiklaninca: (Bakim) -> Unit
) : RecyclerView.Adapter<BakimKartlari.BakimKarti>() {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    class BakimKarti(view: View) : RecyclerView.ViewHolder(view) {
        val tvArac: TextView = view.findViewById(R.id.tvBakimArac)
        val tvIslem: TextView = view.findViewById(R.id.tvBakimIslem)
        val tvTarih: TextView = view.findViewById(R.id.tvBakimTarih)
        val btnTamamlandi: MaterialButton = view.findViewById(R.id.btnTamamlandi)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BakimKarti {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.kart_bakim, parent, false)
        return BakimKarti(view)
    }

    override fun onBindViewHolder(holder: BakimKarti, position: Int) {
        val bakim = bakimlar[position]
        val arac = araclar[bakim.aracId]
        holder.tvArac.text = arac?.modelAdi.orEmpty()
        holder.tvIslem.text = bakim.islem

        // "Son Tarih: 12.03.2027" ve/veya "Son Km: 60.000 (12.300 km kaldı)" — hangisi önce gelirse
        holder.tvTarih.text = listOfNotNull(
            bakim.sonTarih?.let { "Son Tarih: ${it.format(tarihBicimi)}" },
            bakim.sonKm?.let { sonKm ->
                val kalan = arac?.let { sonKm - it.km }
                val ek = when {
                    kalan == null -> ""
                    kalan >= 0 -> " (${kalan.binlikNokta()} km kaldı)"
                    else -> " (${(-kalan).binlikNokta()} km geçti)"
                }
                "Son Km: ${sonKm.binlikNokta()}$ek"
            }
        ).joinToString("\n")
        holder.btnTamamlandi.setOnClickListener { tamamlandiTiklaninca(bakim) }
    }

    override fun getItemCount() = bakimlar.size
}
