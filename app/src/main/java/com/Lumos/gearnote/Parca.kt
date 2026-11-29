package com.Lumos.gearnote

import androidx.annotation.ColorRes
import java.time.LocalDate

// Parçanın türü. Kartın solundaki şeridin rengi türe göre değişir.
enum class ParcaTuru(val etiket: String, @ColorRes val renk: Int) {
    ORIJINAL("Orijinal", R.color.gn_parca_orijinal),
    OEM("OEM", R.color.gn_parca_oem),
    YAN_SANAYI("Yan sanayi", R.color.gn_parca_yan_sanayi),
    PERFORMANS("Performans", R.color.gn_parca_performans);

    companion object {
        fun etiketten(etiket: String): ParcaTuru? = entries.find { it.etiket == etiket }
    }
}

// Araca takılan bir parça. Room aşamasında veritabanı tablosu (@Entity) olacak.
data class Parca(
    val id: Long,
    val aracId: Long,
    val ad: String,                 // Turbo, Amortisör (ön) ...
    val kategori: String,           // PARCA_KATEGORILERI'nden biri
    val tur: ParcaTuru,
    val markaModel: String = "",    // Garrett GT2860
    val araclaGeldi: Boolean = false, // Araç alındığında zaten takılıydı (tarih/km bilinmiyor)
    val takilmaTarihi: LocalDate? = null,
    val takildigiKm: Int? = null,
    val fiyat: Int? = null,         // ₺, parça + işçilik
    val servisYeri: String = "",
    val omurKm: Int? = null,        // Değişim ömrü: kaç km'de bir
    val omurAy: Int? = null,        // Değişim ömrü: kaç ayda bir
    val not: String = "",
    val sokulmeTarihi: LocalDate? = null, // Doluysa parça söküldü, geçmişte kalır
    val sokulduguKm: Int? = null
) {
    val takili: Boolean get() = sokulmeTarihi == null
}

val PARCA_KATEGORILERI = listOf(
    "Motor / Performans",
    "Süspansiyon",
    "Fren",
    "Egzoz",
    "Elektrik",
    "Kaporta / Dış",
    "İç",
    "Diğer"
)

// GEÇİCİ: Parçalar şimdilik bellekte tutulur, uygulama kapanınca silinir.
// Room aşamasında bu nesnenin yerini veritabanı alacak.
object ParcaDeposu {

    private val parcalar = mutableListOf<Parca>()
    private var sonId = 0L

    fun ekle(parca: Parca): Parca {
        val yeni = parca.copy(id = ++sonId)
        parcalar.add(yeni)
        return yeni
    }

    fun guncelle(parca: Parca) {
        val sira = parcalar.indexOfFirst { it.id == parca.id }
        if (sira >= 0) parcalar[sira] = parca
    }

    fun bul(id: Long): Parca? = parcalar.find { it.id == id }

    // Aracın parçaları: önce takılı olanlar kategori sırasıyla, sonra sökülenler
    fun aracinParcalari(aracId: Long): List<Parca> =
        parcalar.filter { it.aracId == aracId }
            .sortedWith(compareBy({ !it.takili }, { PARCA_KATEGORILERI.indexOf(it.kategori) }, { it.ad }))
}
