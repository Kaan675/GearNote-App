package com.Lumos.gearnote

import java.time.LocalDate

// Araç ekleme formunun katalog yardımcıları
object KatalogSecimi {

    // Kasa bilgisi olmayan araçlar için tipe göre genel çekiş listesi
    val OTOMOBIL_CEKISLERI = listOf("Önden Çekiş", "Arkadan İtiş", "4x4")
    val MOTOSIKLET_CEKISLERI = listOf("Zincir", "Kayış", "Şaft")

    fun genelCekisler(tip: String): List<String> =
        if (tip == AracTipleri.MOTOSIKLET) MOTOSIKLET_CEKISLERI else OTOMOBIL_CEKISLERI

    // Modelin ilk kasasından bu yıla kadar bütün yıllar, yeniden eskiye. Örn. ilk kasa 2015 -> 2026, 2025, ..., 2015
    // Kasası olmayan yıllar da listede (katalogda eksik nesil olabilir); o yıl seçilince motor elle yazılır.
    fun kasaYillari(kasalar: List<Kasa>): List<Int> {
        val buYil = LocalDate.now().year
        val ilk = kasalar.minOfOrNull { it.baslangicYili } ?: return emptyList()
        return (buYil downTo ilk).toList()
    }

    val EN_ESKI_YIL = 1900
    val EN_YENI_YIL: Int get() = LocalDate.now().year + 1
}
