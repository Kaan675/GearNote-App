package com.Lumos.gearnote

import java.time.LocalDate

// Bir aracın yapılması gereken (yaklaşan) bakımı. Room aşamasında veritabanı tablosu (@Entity) olacak.
data class Bakim(
    val id: Long,
    val aracId: Long,
    val islem: String,       // Yağ değişimi, Termostat değişimi ...
    val sonTarih: LocalDate
)

// Yapılmış bakım: "Tamamlandı" işaretlenince oluşur, aracın Bakım Geçmişi'nde görünür.
data class GecmisBakim(
    val id: Long,
    val aracId: Long,
    val islem: String,
    val tarih: LocalDate,
    val km: Int,
    val tutar: Int? = null,     // ₺
    val servisYeri: String = "",
    val not: String = ""
)

// GEÇİCİ: Bakımlar şimdilik bellekte tutulur, uygulama kapanınca silinir.
// Room aşamasında bu nesnenin yerini veritabanı alacak, yaklaşan bakımlar kitapçıktan hesaplanacak.
object BakimDeposu {

    private val yaklasan = mutableListOf<Bakim>()
    private val gecmis = mutableListOf<GecmisBakim>()
    private var sonId = 0L

    // GEÇİCİ: Ekranlar denenebilsin diye her yeni araca 2 örnek bakım eklenir.
    // Room aşamasında silinecek; bakımlar servis kitapçığından gelecek.
    fun ornekBakimlarEkle(arac: Arac) {
        val bugun = LocalDate.now()
        yaklasan.add(Bakim(++sonId, arac.id, "Yağ değişimi", bugun.plusDays(20)))
        val ikinci = if (arac.tip == AracTipi.MOTOSIKLET) "Zincir bakımı" else "Hava filtresi değişimi"
        yaklasan.add(Bakim(++sonId, arac.id, ikinci, bugun.plusDays(45)))
    }

    // Tüm araçların yaklaşan bakımları, en yakın tarihli en üstte
    fun yaklasanlar(): List<Bakim> = yaklasan.sortedBy { it.sonTarih }

    // Sadece verilen araca ait yaklaşan bakımlar
    fun yaklasanlar(aracId: Long): List<Bakim> = yaklasanlar().filter { it.aracId == aracId }

    // Aracın bakım geçmişi, en yeni en üstte
    fun gecmis(aracId: Long): List<GecmisBakim> =
        gecmis.filter { it.aracId == aracId }.sortedByDescending { it.tarih }

    // Bakımı yaklaşanlardan çıkarır, aracın geçmişine ekler.
    // Girilen km aracın kayıtlı km'sinden büyükse aracın km'si de güncellenir.
    fun tamamla(bakim: Bakim, tarih: LocalDate, km: Int, tutar: Int?, servisYeri: String, not: String) {
        yaklasan.removeAll { it.id == bakim.id }
        gecmis.add(GecmisBakim(++sonId, bakim.aracId, bakim.islem, tarih, km, tutar, servisYeri, not))

        AracDeposu.bul(bakim.aracId)?.let { arac ->
            if (km > arac.km) AracDeposu.guncelle(arac.copy(km = km))
        }
    }
}
