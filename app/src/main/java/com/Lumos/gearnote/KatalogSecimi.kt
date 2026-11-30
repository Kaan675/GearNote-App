package com.Lumos.gearnote

import java.time.LocalDate

// Araç ekleme formunun katalog yardımcıları
object KatalogSecimi {

    // Kasa bilgisi olmayan araçlar için tipe göre genel çekiş listesi
    val OTOMOBIL_CEKISLERI = listOf("Önden Çekiş", "Arkadan İtiş", "4x4")
    val MOTOSIKLET_CEKISLERI = listOf("Zincir", "Kayış", "Şaft")

    fun genelCekisler(tip: String): List<String> =
        if (tip == AracTipleri.MOTOSIKLET) MOTOSIKLET_CEKISLERI else OTOMOBIL_CEKISLERI

    // Modelin kasalarının kapsadığı yıllar, yeniden eskiye. Örn. 2015-2024 + 2025-... -> 2026, 2025, ..., 2015
    fun kasaYillari(kasalar: List<Kasa>): List<Int> {
        val buYil = LocalDate.now().year
        return kasalar.flatMap { it.baslangicYili..(it.bitisYili ?: buYil) }.distinct().sortedDescending()
    }

    val EN_ESKI_YIL = 1900
    val EN_YENI_YIL: Int get() = LocalDate.now().year + 1
}
