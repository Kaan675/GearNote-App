package com.Lumos.gearnote

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.time.format.DateTimeFormatter

// Araç detayındaki Bakım Geçmişi listesi. Karta dokununca kayıt düzenlenebilir / silinebilir.
// belgeler: kayıt id -> o kayda bağlı fişler. Fişi olan kartta "📎 n" çıkar; dokununca belgeAc çağrılır.
class GecmisBakimKartlari(
    private val kayitlar: List<GecmisBakim>,
    private val belgeler: Map<Long, List<Kitapcik>> = emptyMap(),
    private val belgeAc: (List<Kitapcik>) -> Unit = {},
    private val tiklaninca: (GecmisBakim) -> Unit
) : RecyclerView.Adapter<GecmisBakimKartlari.GecmisKarti>() {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    class GecmisKarti(view: View) : RecyclerView.ViewHolder(view) {
        val tvIslem: TextView = view.findViewById(R.id.tvGecmisIslem)
        val tvTarihKm: TextView = view.findViewById(R.id.tvGecmisTarihKm)
        val tvServisTutar: TextView = view.findViewById(R.id.tvGecmisServisTutar)
        val tvNot: TextView = view.findViewById(R.id.tvGecmisNot)
        val tvBelge: TextView = view.findViewById(R.id.tvGecmisBelge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GecmisKarti {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.kart_gecmis_bakim, parent, false)
        return GecmisKarti(view)
    }

    override fun onBindViewHolder(holder: GecmisKarti, position: Int) {
        val kayit = kayitlar[position]
        // "✓ Fren balatası" + "Kontrol edildi • 12.03.2026 • 145.000 km"
        val (kalem, kontrol) = islemiAyir(kayit.islem)
        holder.tvIslem.text = "✓ $kalem"
        val durum = if (kontrol) "Kontrol edildi" else "Değiştirildi"
        holder.tvTarihKm.text = "$durum • ${kayit.tarih.format(tarihBicimi)} • ${kayit.km.binlikNokta()} km"

        // "Yetkili Servis • 2.500 ₺" — ikisi de boşsa satır gizlenir
        val servisTutar = listOfNotNull(
            kayit.servisYeri.ifBlank { null },
            kayit.tutar?.let { "${it.binlikNokta()} ₺" }
        ).joinToString(" • ")
        holder.tvServisTutar.text = servisTutar
        holder.tvServisTutar.visibility = if (servisTutar.isEmpty()) View.GONE else View.VISIBLE

        holder.tvNot.text = kayit.not
        holder.tvNot.visibility = if (kayit.not.isBlank()) View.GONE else View.VISIBLE

        holder.itemView.setOnClickListener { tiklaninca(kayit) }
        val fisler = belgeler[kayit.id].orEmpty()
        holder.tvBelge.visibility = if (fisler.isEmpty()) View.GONE else View.VISIBLE
        holder.tvBelge.text = "📎 ${fisler.size}"
        holder.tvBelge.setOnClickListener { belgeAc(fisler) }
    }

    override fun getItemCount() = kayitlar.size
}
