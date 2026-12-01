package com.Lumos.gearnote

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Üretici bakım planı bilinmeyen otomobiller için GENEL KONTROL hatırlatmaları.
// "Değiştirin" demez, "kontrol ettirin" der: hatırlatma aralığın alt ucunda gelir, aralığın tamamı kartta yazar.
// Takip başladığından (ya da son "Değiştirildi"den) beri gidilen yol/süre üst sınırı geçerse kart
// "yetkili servise veya ustaya götürüp kontrol ettirin" uyarısına döner.
// Değerlerin kaynakları: katalog_kontrol/genel_bakim_kaynaklari.md
//
// id'ler yaklasan_bakimlar.genel_id'de saklanır: DEĞİŞTİRMEYİN, yeni kalem yeni id ile eklenir.
object GenelBakimlar {

    enum class Sart {
        HEPSI,          // Bütün otomobiller
        ICTEN_YANMALI,  // Elektrikli olduğu bilinenler hariç
        DIZEL,          // Sadece motoru Dizel olduğu bilinenler
        BENZINLI,       // Sadece benzinli/hibrit olduğu bilinenler
        OTOMATIK        // Otomatik şanzımanlı, elektrikli olmayanlar
    }

    class GenelBakim(
        val id: Int,
        val kalem: String,        // "Fren balatası"
        val planAdi: String,      // Katalogdaki üretici planının adı; araçta bu plan varsa genel kontrol eklenmez
        val herKm: Int?, val herAy: Int?,     // Kontrol aralığı
        val ustKm: Int?, val ustAy: Int?,     // Takip başından beri bu kadar olunca servis uyarısı
        val aralik: String,       // Kartta yazan: "Genelde 25.000–50.000 km dayanır"
        val sart: Sart = Sart.HEPSI
    ) {
        val kontrolAdi get() = "$kalem kontrolü"
        val degisimAdi get() = "$kalem değişimi"
    }

    val LISTE = listOf(
        GenelBakim(1, "Motor yağı ve yağ filtresi", "Motor yağı ve yağ filtresi", 10_000, 12, 15_000, 12,
            "Genelde 10.000–15.000 km ya da 12 ayda bir değişir", Sart.ICTEN_YANMALI),
        GenelBakim(2, "Polen (kabin) filtresi", "Polen (kabin) filtresi", 15_000, 12, 15_000, 12,
            "Genelde 15.000 km ya da yılda bir değişir"),
        GenelBakim(3, "Fren hidroliği", "Fren hidroliği", null, 24, null, 24,
            "Nem çektiği için genelde 2 yılda bir değişir"),
        GenelBakim(4, "Hava filtresi", "Hava filtresi", 15_000, 12, 30_000, null,
            "Genelde 15.000–30.000 km arası değişir; tozlu yolda daha erken", Sart.ICTEN_YANMALI),
        GenelBakim(5, "Yakıt filtresi", "Yakıt filtresi", 20_000, null, 30_000, null,
            "Dizelde genelde 20.000–30.000 km arası değişir", Sart.DIZEL),
        GenelBakim(6, "Buji", "Buji değişimi", 30_000, 36, 60_000, null,
            "Standart bujide 30.000 km, iridyumda 60.000 km ve üzeri", Sart.BENZINLI),
        GenelBakim(7, "V kayışı", "V kayışı", 95_000, null, 145_000, null,
            "Genelde 95.000 km'de kontrol, 145.000 km'ye kadar değişim", Sart.ICTEN_YANMALI),
        GenelBakim(8, "Antifriz", "Antifriz", 50_000, 36, null, 60,
            "Antifriz tipine göre genelde 3–5 yılda bir değişir", Sart.ICTEN_YANMALI),
        GenelBakim(9, "Fren balatası", "Fren balatası", 15_000, null, 50_000, null,
            "Ön balata genelde 25.000–50.000 km dayanır"),
        GenelBakim(10, "Akü", "Akü", null, 12, null, 48,
            "Ömrü genelde 3–5 yıl; 3. yıldan sonra yılda bir test ettirin"),
        GenelBakim(11, "Otomatik şanzıman yağı", "Şanzıman yağı değişimi", 80_000, null, 150_000, null,
            "Genelde 80.000–150.000 km arası değişir", Sart.OTOMATIK),
        GenelBakim(12, "Triger", "Triger kayışı", 40_000, 72, 120_000, 72,
            "Kayışlıda 40.000–120.000 km, en geç 6 yıl; zincirli olabilir, kılavuzunuza bakın", Sart.ICTEN_YANMALI)
    )

    fun bul(id: Int): GenelBakim? = LISTE.find { it.id == id }

    const val ETIKET = "Genel öneri – kılavuzunuzu kontrol edin"

    // Liste değişince 1 artırın: daha önce eklenmiş araçlara yeni kalemler bir kez eklenir (AnaAktivite)
    const val SURUM = 3

    // Takip başından beri üst sınır geçildiyse uyarı yazısı, geçilmediyse null
    fun servisUyarisi(bakim: Bakim, aracKm: Int, bugun: LocalDate = LocalDate.now()): String? {
        val g = bakim.genelId?.let { bul(it) } ?: return null
        val gidilen = bakim.takipKm?.let { aracKm - it }
        val gecenAy = bakim.takipTarihi?.let { ChronoUnit.MONTHS.between(it, bugun).toInt() }
        val kmAsildi = g.ustKm != null && gidilen != null && gidilen >= g.ustKm
        val ayAsildi = g.ustAy != null && gecenAy != null && gecenAy >= g.ustAy
        if (!kmAsildi && !ayAsildi) return null
        val ne = if (kmAsildi) "${gidilen!!.binlikNokta()} km" else sureYazisi(gecenAy!!)
        val kez = if (bakim.kontrolSayisi > 0) " (${bakim.kontrolSayisi} kez kontrol edildi)" else ""
        return "⚠ Takip başladığından beri $ne oldu$kez. Lütfen yetkili servise veya ustaya götürüp " +
            "${g.kalem.lowercase()} kontrolü yaptırınız."
    }

    private fun sureYazisi(ay: Int) = if (ay >= 12 && ay % 12 == 0) "${ay / 12} yıl" else "$ay ay"
}
