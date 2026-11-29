package com.Lumos.gearnote

// GEÇİCİ: Araçlar şimdilik bellekte tutulur, uygulama kapanınca silinir.
// Room aşamasında bu nesnenin yerini veritabanı alacak.
object AracDeposu {

    private val araclar = mutableListOf<Arac>()
    private var sonId = 0L

    fun ekle(marka: String, model: String, yil: Int, km: Int, motorHacmi: String, cekis: String): Arac {
        val arac = Arac(++sonId, marka, model, yil, km, motorHacmi, cekis)
        araclar.add(arac)
        return arac
    }

    fun bul(id: Long): Arac? = araclar.find { it.id == id }

    // Aynı id'li aracın bilgilerini yenisiyle değiştirir.
    fun guncelle(arac: Arac) {
        val sira = araclar.indexOfFirst { it.id == arac.id }
        if (sira >= 0) araclar[sira] = arac
    }

    fun tipeGore(tip: AracTipi): List<Arac> = araclar.filter { it.tip == tip }

    fun hepsi(): List<Arac> = araclar.toList()
}
