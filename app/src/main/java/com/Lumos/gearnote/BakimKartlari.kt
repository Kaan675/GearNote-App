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
        // Araç adı her seferinde araçtan okunur; araç güncellenirse kartta da yeni adı görünür
        holder.tvArac.text = AracDeposu.bul(bakim.aracId)?.model.orEmpty()
        holder.tvIslem.text = bakim.islem
        holder.tvTarih.text = "Son Tarih: ${bakim.sonTarih.format(tarihBicimi)}"
        holder.btnTamamlandi.setOnClickListener { tamamlandiTiklaninca(bakim) }
    }

    override fun getItemCount() = bakimlar.size
}
