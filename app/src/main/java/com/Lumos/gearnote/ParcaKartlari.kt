package com.Lumos.gearnote

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

// Parça listesi. kategoriBasliklari = true ise parçalar kategori başlıklarıyla gruplanır
// (Parçalar ekranı); false ise düz liste olur (araç detayındaki özet).
// belgeler: parça id -> o parçanın belgeleri. Belgesi olan kartta "📎 n" çıkar; dokununca belgeAc çağrılır,
// kartın geri kalanına dokununca tiklaninca (parça düzenle).
class ParcaKartlari(
    parcalar: List<Parca>,
    kategoriBasliklari: Boolean,
    private val belgeler: Map<Long, List<Kitapcik>> = emptyMap(),
    private val belgeAc: (List<Kitapcik>) -> Unit = {},
    private val tiklaninca: (Parca) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Satir {
        data class Baslik(val metin: String) : Satir()
        data class ParcaSatiri(val parca: Parca) : Satir()
    }

    private val satirlar: List<Satir> = if (!kategoriBasliklari) {
        parcalar.map { Satir.ParcaSatiri(it) }
    } else {
        buildList {
            var oncekiBaslik: String? = null
            for (parca in parcalar) {
                val baslik = if (parca.takili) parca.kategori else "Sökülen Parçalar"
                if (baslik != oncekiBaslik) {
                    add(Satir.Baslik(baslik))
                    oncekiBaslik = baslik
                }
                add(Satir.ParcaSatiri(parca))
            }
        }
    }

    private class BaslikSatiri(view: View) : RecyclerView.ViewHolder(view) {
        val tvBaslik: TextView = view.findViewById(R.id.tvKategoriBaslik)
    }

    private class ParcaKarti(view: View) : RecyclerView.ViewHolder(view) {
        val vSerit: View = view.findViewById(R.id.vParcaSerit)
        val tvAd: TextView = view.findViewById(R.id.tvParcaAdi)
        val tvMarka: TextView = view.findViewById(R.id.tvParcaMarka)
        val tvBilgi: TextView = view.findViewById(R.id.tvParcaBilgi)
        val tvBelge: TextView = view.findViewById(R.id.tvParcaBelge)
    }

    override fun getItemViewType(position: Int) = if (satirlar[position] is Satir.Baslik) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) {
            BaslikSatiri(inflater.inflate(R.layout.satir_parca_baslik, parent, false))
        } else {
            ParcaKarti(inflater.inflate(R.layout.kart_parca, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val satir = satirlar[position]) {
            is Satir.Baslik -> (holder as BaslikSatiri).tvBaslik.text = satir.metin
            is Satir.ParcaSatiri -> {
                val h = holder as ParcaKarti
                val parca = satir.parca
                h.vSerit.setBackgroundColor(ContextCompat.getColor(h.itemView.context, parca.tur.renk))
                h.tvAd.text = parca.ad
                // "Garrett GT2860 • No: 06H115562" (ikisi de boşsa satır gizlenir)
                val markaNo = listOfNotNull(parca.markaModel.ifBlank { null }, parca.parcaNo?.let { "No: $it" })
                    .joinToString(" • ")
                h.tvMarka.text = markaNo
                h.tvMarka.visibility = if (markaNo.isEmpty()) View.GONE else View.VISIBLE
                h.tvBilgi.text = bilgiYazisi(parca)
                h.itemView.alpha = if (parca.takili) 1f else 0.5f // Sökülen parçalar soluk
                h.itemView.setOnClickListener { tiklaninca(parca) }
                val parcaBelgeleri = belgeler[parca.id].orEmpty()
                h.tvBelge.visibility = if (parcaBelgeleri.isEmpty()) View.GONE else View.VISIBLE
                h.tvBelge.text = "📎 ${parcaBelgeleri.size}"
                h.tvBelge.setOnClickListener { belgeAc(parcaBelgeleri) }
            }
        }
    }

    // "OEM • 120.000 km'de takıldı", "Orijinal • Araçla geldi", "Performans • Söküldü (145.000 km)"
    private fun bilgiYazisi(parca: Parca): String {
        val durum = when {
            !parca.takili -> "Söküldü" + (parca.sokulduguKm?.let { " (${it.binlikNokta()} km)" } ?: "")
            parca.araclaGeldi -> "Araçla geldi"
            parca.takildigiKm != null -> "${parca.takildigiKm.binlikNokta()} km'de takıldı"
            else -> "Takılı"
        }
        return "${parca.tur.etiket} • $durum"
    }

    override fun getItemCount() = satirlar.size
}
