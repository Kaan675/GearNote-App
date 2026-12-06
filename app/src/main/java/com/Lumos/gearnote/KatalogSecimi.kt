package com.Lumos.gearnote

import java.time.LocalDate

// Araç ekleme formunun katalog yardımcıları
object KatalogSecimi {

    // Kasa bilgisi olmayan araçlar için tipe göre genel çekiş listesi
    val OTOMOBIL_CEKISLERI = listOf("Önden Çekiş", "Arkadan İtiş", "4x4")
    val MOTOSIKLET_CEKISLERI = listOf("Zincir", "Kayış", "Şaft")

    fun genelCekisler(tip: String): List<String> =
        if (tip == AracTipleri.MOTOSIKLET) MOTOSIKLET_CEKISLERI else OTOMOBIL_CEKISLERI

    // Modelin üretildiği yıllar, yeniden eskiye: ilk kasanın başlangıcından son kasanın bitişine kadar.
    // Örn. Fiat Albea (2002–2012) -> 2012, 2011, ..., 2002. Bitiş yılı olmayan kasa hâlâ üretiliyor demektir;
    // o zaman liste bu yıla kadar uzanır. Üretimi bitmiş bir modele sonraki bir yıl seçilemez.
    fun kasaYillari(kasalar: List<Kasa>): List<Int> {
        val buYil = LocalDate.now().year
        val ilk = kasalar.minOfOrNull { it.baslangicYili } ?: return emptyList()
        val son = kasalar.maxOf { it.bitisYili ?: buYil }.coerceAtMost(buYil)
        return (son downTo ilk).toList()
    }

    val EN_ESKI_YIL = 1900
    val EN_YENI_YIL: Int get() = LocalDate.now().year + 1
}
