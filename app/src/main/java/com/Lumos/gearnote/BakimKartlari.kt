package com.Lumos.gearnote

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import java.time.format.DateTimeFormatter

// Yaklaşan bakım kartlarını listeler. 5. ekranda ve araç detayında kullanılır.
class BakimKartlari(
    private val bakimlar: List<Bakim>,
    private val araclar: Map<Long, AracBilgisi>, // arac_id -> araç (ad ve km için)
    private val parcalar: Map<Long, Parca> = emptyMap(), // parca_id -> parça (eklenen parça kartında tür etiketi için)
    private val tamamlandiTiklaninca: (Bakim) -> Unit
) : RecyclerView.Adapter<BakimKartlari.BakimKarti>() {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    class BakimKarti(view: View) : RecyclerView.ViewHolder(view) {
        val tvArac: TextView = view.findViewById(R.id.tvBakimArac)
        val tvIslem: TextView = view.findViewById(R.id.tvBakimIslem)
        val tvParca: TextView = view.findViewById(R.id.tvBakimParca)
        val tvTarih: TextView = view.findViewById(R.id.tvBakimTarih)
        val tvGenel: TextView = view.findViewById(R.id.tvBakimGenel)
        val tvAralik: TextView = view.findViewById(R.id.tvBakimAralik)
        val tvUyari: TextView = view.findViewById(R.id.tvBakimUyari)
        val btnTamamlandi: MaterialButton = view.findViewById(R.id.btnTamamlandi)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BakimKarti {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.kart_bakim, parent, false)
        return BakimKarti(view)
    }

    override fun onBindViewHolder(holder: BakimKarti, position: Int) {
        val bakim = bakimlar[position]
        val arac = araclar[bakim.aracId]
        holder.tvArac.text = arac?.gorunenAd.orEmpty()
        holder.tvIslem.text = bakim.islem
        // Eklenen parçanın değişimiyse: "Performans parça · Bilstein B6" (türün renginde)
        val parca = bakim.parcaId?.let { parcalar[it] }
        holder.tvParca.visibility = if (parca != null) View.VISIBLE else View.GONE
        if (parca != null) {
            holder.tvParca.text = listOfNotNull("${parca.tur.etiket} parça", parca.markaModel.ifBlank { null })
                .joinToString(" · ")
            holder.tvParca.setTextColor(ContextCompat.getColor(holder.itemView.context, parca.tur.renk))
        }
        // Genel kontrol: aralık, gerekiyorsa servis uyarısı ve "Genel öneri" etiketi
        val genel = bakim.genelId?.let { GenelBakimlar.bul(it) }
        holder.tvGenel.text = GenelBakimlar.ETIKET
        holder.tvGenel.visibility = if (genel != null) View.VISIBLE else View.GONE
        holder.tvAralik.text = genel?.aralik
        holder.tvAralik.visibility = if (genel != null) View.VISIBLE else View.GONE
        val uyari = arac?.let { GenelBakimlar.servisUyarisi(bakim, it.km) }
        holder.tvUyari.text = uyari
        holder.tvUyari.visibility = if (uyari != null) View.VISIBLE else View.GONE
        // Kontrol hatırlatmasında "Kontrol edildi", değişimlerde (üretici planı, parça ömrü, şanzıman yağı) "Değiştirildi"
        val kontrol = genel != null || islemiAyir(bakim.islem).second
        holder.btnTamamlandi.text = if (kontrol) "✓ Kontrol edildi" else "✓ Değiştirildi"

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
