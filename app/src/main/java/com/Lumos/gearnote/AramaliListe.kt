package com.Lumos.gearnote

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import android.widget.TextView
import java.util.Locale

// Listedeki özel satırlar (gerçek bir seçenek değil, bir işlem)
enum class OzelSecenek {
    BILMIYORUM, LISTEDE_YOK,
    OTOMOBILLER, MOTOSIKLETLER, // Marka listesindeki başlıklar
    GERI                        // Başlıktan girilen listeden geri dönüş
}

// Listedeki bir seçenek. deger == null ise özel bir satırdır (ozel alanı hangisi olduğunu söyler).
data class Secenek<T>(val etiket: String, val deger: T?, val ozel: OzelSecenek? = null) {
    override fun toString() = etiket // Seçilince kutuya bu yazı yazılır
}

// Yazdıkça daralan açılır liste.
//  - Büyük/küçük harf ve Türkçe karakter farkı gözetmez: "citroen" -> "Citroën", "SKODA" -> "Skoda"
//  - Kelimenin ortasından da bulur: "rover" -> "Land Rover"
//  - geri / bilmiyorum verilirse en üstte, listedeYok verilirse en altta her zaman o satır görünür
//  - basliklar verilirse: kutu boşken SADECE başlıklar görünür (örn. "Otomobiller ›", "Motosikletler ›");
//    kullanıcı yazmaya başlayınca bütün seçeneklerde arar
class AramaliListe<T>(
    private val context: Context,
    tumu: List<T>,
    private val etiket: (T) -> String,
    private val listedeYok: String? = null,
    private val bilmiyorum: String? = null,
    private val basliklar: List<Pair<String, OzelSecenek>> = emptyList(),
    private val geri: String? = null
) : BaseAdapter(), Filterable {

    private val hepsi: List<Secenek<T>> = tumu.map { Secenek(etiket(it), it) }
    private var gorunen: List<Secenek<T>> = duzenle(hepsi, aramaVar = false)

    private fun duzenle(liste: List<Secenek<T>>, aramaVar: Boolean): List<Secenek<T>> {
        if (basliklar.isNotEmpty() && !aramaVar) {
            return basliklar.map { (yazi, ozel) -> Secenek<T>(yazi, null, ozel) }
        }
        val ust = listOfNotNull(
            geri?.let { Secenek<T>(it, null, OzelSecenek.GERI) },
            bilmiyorum?.let { Secenek<T>(it, null, OzelSecenek.BILMIYORUM) }
        )
        val alt = listedeYok?.let { listOf(Secenek<T>(it, null, OzelSecenek.LISTEDE_YOK)) }.orEmpty()
        return ust + liste + alt
    }

    override fun getCount() = gorunen.size
    override fun getItem(position: Int): Secenek<T> = gorunen[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val satir = (convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.satir_acilir_liste, parent, false)) as TextView
        val secenek = gorunen[position]
        satir.text = secenek.etiket
        // Başlıklar normal renkte, diğer özel satırlar ("Listede yok", "Geri") soluk
        val baslik = secenek.ozel == OzelSecenek.OTOMOBILLER || secenek.ozel == OzelSecenek.MOTOSIKLETLER
        val soluk = secenek.deger == null && !baslik
        satir.setTextColor(context.getColor(if (soluk) R.color.gn_ipucu else R.color.gn_yazi))
        return satir
    }

    override fun getFilter() = object : Filter() {
        override fun performFiltering(aranan: CharSequence?): FilterResults {
            val anahtar = sadele(aranan?.toString().orEmpty())
            val sonuc = if (anahtar.isEmpty()) hepsi else hepsi.filter { sadele(it.etiket).contains(anahtar) }
            return FilterResults().apply { values = sonuc; count = sonuc.size }
        }

        @Suppress("UNCHECKED_CAST")
        override fun publishResults(aranan: CharSequence?, sonuc: FilterResults?) {
            val aramaVar = sadele(aranan?.toString().orEmpty()).isNotEmpty()
            gorunen = duzenle((sonuc?.values as? List<Secenek<T>>) ?: hepsi, aramaVar)
            notifyDataSetChanged()
        }

        override fun convertResultToString(sonuc: Any?) = (sonuc as? Secenek<*>)?.etiket ?: ""
    }

    companion object {
        private val TR = Locale.forLanguageTag("tr")

        // "Citroën Ş" -> "citroen s"
        fun sadele(metin: String): String = metin.lowercase(TR)
            .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i').replace('ö', 'o')
            .replace('ş', 's').replace('ü', 'u').replace('ë', 'e').replace('é', 'e')
            .replace('â', 'a').replace('î', 'i').replace('û', 'u')
            .trim()
    }
}
