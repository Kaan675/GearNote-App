package com.Lumos.gearnote

enum class AracTipi { OTOMOBIL, MOTOSIKLET }

// Bir aracın bilgileri. Room aşamasında bu sınıf veritabanı tablosu (@Entity) olacak.
data class Arac(
    val id: Long,
    val marka: String,
    val model: String,
    val yil: Int,
    val km: Int,
    val motorHacmi: String,
    val cekis: String
) {
    // Araç tipi çekişten anlaşılır: Zincir, Kayış ve Şaft motosiklettir, gerisi otomobil.
    val tip: AracTipi
        get() = if (cekis in MOTOSIKLET_CEKISLERI) AracTipi.MOTOSIKLET else AracTipi.OTOMOBIL

    companion object {
        val MOTOSIKLET_CEKISLERI = setOf("Zincir", "Kayış", "Şaft")
    }
}
