package com.Lumos.gearnote

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

// 3. ekrandaki araç kartlarını listeler.
class AracKartlari(
    private val araclar: List<Arac>,
    private val tiklaninca: (Arac) -> Unit = {}
) : RecyclerView.Adapter<AracKartlari.AracKarti>() {

    class AracKarti(view: View) : RecyclerView.ViewHolder(view) {
        val imgArac: ImageView = view.findViewById(R.id.imgArac)
        val tvAracAdi: TextView = view.findViewById(R.id.tvAracAdi)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AracKarti {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.kart_arac, parent, false)
        return AracKarti(view)
    }

    override fun onBindViewHolder(holder: AracKarti, position: Int) {
        val arac = araclar[position]
        holder.tvAracAdi.text = arac.model

        // Şimdilik tipine göre ikon. Room aşamasında kasa kataloğundaki fotoğraf buraya gelecek.
        val ikon = if (arac.tip == AracTipi.MOTOSIKLET) R.drawable.motosiklet else R.drawable.otomobil
        holder.imgArac.setImageResource(ikon)
        holder.imgArac.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(holder.itemView.context, R.color.gn_yazi_soluk)
        )

        holder.itemView.setOnClickListener { tiklaninca(arac) }
    }

    override fun getItemCount() = araclar.size
}
