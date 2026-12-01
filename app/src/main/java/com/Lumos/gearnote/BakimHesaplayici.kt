package com.Lumos.gearnote

import java.time.LocalDate

// Yaklaşan bakımları otomatik hesaplar:
//  - Kitapçıktaki bakım planlarından (her X km / her Y ayda bir)
//  - Plan yoksa genel önerilerden (GenelBakimlar; kartta "Genel öneri" etiketiyle)
//  - Parçaların değişim ömründen (Parça Ekle formundaki "Her ... km / Her ... ay")
// Son km ve son tarihten hangisi önce gelirse o geçerlidir.
object BakimHesaplayici {

    // ---------------- Kitapçık planları ----------------

    // Aracın kitapçık planlarından gelen yaklaşan bakımlarını baştan kurar.
    // Araç eklenince ve aracın kasası/motoru değişince çağrılır.
    suspend fun aracinPlanlariniKur(db: Veritabani, aracId: Long) {
        val arac = db.araclar().kayit(aracId) ?: return
        db.bakimlar().planliYaklasanlariSil(aracId)
        val kasaId = arac.kasaId
        val bugun = LocalDate.now()

        // Motor bilinmiyorsa sadece bütün motorlar için geçerli planlar (motor_id boş olanlar) gelir
        val planlar = if (kasaId != null) db.katalog().bakimPlanlari(kasaId, arac.motorId) else emptyList()
        val bakimlar = planlar.mapNotNull { plan -> plandanBakim(aracId, plan, arac.km, bugun, ilkKez = true) }
        db.bakimlar().yaklasanlariEkle(bakimlar)

        // Şanzıman yağı: sadece aracın şanzımanı tek olarak belliyse (tip + yıl + motor ile tek eşleşme)
        val sanzimanBakimi = kasaId?.let { k ->
            val tip = arac.sanzimanTipi ?: return@let null
            db.katalog().eslesenSanzimanlar(k, tip, arac.yil, arac.motorId).singleOrNull()
                ?.let { sanzimandanBakim(aracId, it, arac.km, bugun, ilkKez = true) }
        }
        sanzimanBakimi?.let { db.bakimlar().yaklasanEkle(it) }

        // Üretici planında olmayan kalemler için genel kontroller (katalogda olmayan araçlar dahil)
        val olanlar = planlar.map { it.islem }.toSet() + listOfNotNull(sanzimanBakimi?.islem)
        db.bakimlar().yaklasanlariEkle(genelKontroller(db, arac, olanlar, emptySet(), bugun))
    }

    // ---------------- Genel kontroller ----------------

    // Sadece otomobillerde. Üretici planı (olanlar) ya da zaten kurulu genel kontrolü (kuruluIdler) olan kalem eklenmez.
    // Yakıta / şanzımana bağlı kalemler sadece o bilgi biliniyorsa eklenir (GenelBakimlar.Sart).
    private suspend fun genelKontroller(
        db: Veritabani, arac: AracKaydi, olanlar: Set<String>, kuruluIdler: Set<Int>, bugun: LocalDate
    ): List<Bakim> {
        if (db.araclar().bilgileriyle(arac.id)?.tip != AracTipleri.OTOMOBIL) return emptyList()
        val yakit = arac.motorId?.let { db.katalog().motor(it) }?.yakit
        val elektrikli = yakit == "Elektrik"
        return GenelBakimlar.LISTE
            .filter { it.planAdi !in olanlar && it.id !in kuruluIdler }
            .filter { g ->
                when (g.sart) {
                    GenelBakimlar.Sart.HEPSI -> true
                    GenelBakimlar.Sart.ICTEN_YANMALI -> !elektrikli
                    GenelBakimlar.Sart.DIZEL -> yakit == "Dizel"
                    GenelBakimlar.Sart.BENZINLI -> yakit in setOf("Benzin", "Hibrit", "Plug-in Hibrit")
                    GenelBakimlar.Sart.OTOMATIK -> !elektrikli && arac.sanzimanTipi == SanzimanTipleri.OTOMATIK
                }
            }
            .mapNotNull { genelden(arac.id, it, arac.km, bugun, takipKm = arac.km, takipTarihi = bugun, kontrolSayisi = 0, ilkKez = true) }
    }

    // Bu sürüm yüklenmeden önce eklenmiş araçlar için: bakımlarını silmeden eksik genel kontrolleri ekler.
    // AnaAktivite ilk açılışta bir kez çağırır.
    suspend fun genelOnerileriTamamla(db: Veritabani) {
        val bugun = LocalDate.now()
        for (bilgi in db.araclar().hepsiBilgileriyle()) {
            val arac = db.araclar().kayit(bilgi.id) ?: continue
            val planlar = arac.kasaId?.let { db.katalog().bakimPlanlari(it, arac.motorId) }.orEmpty()
            // Önceki sürümün genel kayıtları ("Fren hidroliği") yeni ada ("Fren hidroliği kontrolü") ve takibe çevrilir
            val yaklasanlar = db.bakimlar().aracinYaklasanlari(arac.id).map { b ->
                val g = b.genelId?.let { GenelBakimlar.bul(it) } ?: return@map b
                if (b.islem == g.kontrolAdi && b.takipKm != null) return@map b
                b.copy(islem = g.kontrolAdi, takipKm = b.takipKm ?: arac.km, takipTarihi = b.takipTarihi ?: bugun)
                    .also { db.bakimlar().yaklasanGuncelle(it) }
            }
            val olanlar = planlar.map { it.islem }.toSet() + yaklasanlar.map { it.islem }
            val kurulu = yaklasanlar.mapNotNull { it.genelId }.toSet()
            db.bakimlar().yaklasanlariEkle(genelKontroller(db, arac, olanlar, kurulu, bugun))
        }
    }

    private fun genelden(
        aracId: Long, g: GenelBakimlar.GenelBakim, bazKm: Int, bazTarih: LocalDate,
        takipKm: Int, takipTarihi: LocalDate, kontrolSayisi: Int, ilkKez: Boolean
    ): Bakim? {
        val sonKm = g.herKm?.let { aralik -> if (ilkKez) (bazKm / aralik + 1) * aralik else bazKm + aralik }
        val sonTarih = g.herAy?.let { bazTarih.plusMonths(it.toLong()) }
        if (sonKm == null && sonTarih == null) return null
        return Bakim(0, aracId, g.kontrolAdi, sonTarih, sonKm, genelId = g.id,
            takipKm = takipKm, takipTarihi = takipTarihi, kontrolSayisi = kontrolSayisi)
    }

    private fun sanzimandanBakim(aracId: Long, s: Sanziman, bazKm: Int, bazTarih: LocalDate, ilkKez: Boolean): Bakim? {
        val sonKm = s.degisimKm?.let { aralik -> if (ilkKez) (bazKm / aralik + 1) * aralik else bazKm + aralik }
        val sonTarih = s.degisimAy?.let { bazTarih.plusMonths(it.toLong()) }
        if (sonKm == null && sonTarih == null) return null
        return Bakim(0, aracId, "Şanzıman yağı değişimi", sonTarih, sonKm, sanzimanId = s.id)
    }

    // ilkKez = true: aracın geçmişini bilmiyoruz, km'yi planın bir sonraki katına yuvarlarız.
    //   Örn. araç 47.000 km, plan her 15.000 km -> 60.000 km
    // ilkKez = false: bakım az önce yapıldı, yapıldığı km'nin üstüne eklenir.
    //   Örn. 61.200 km'de yapıldı, her 15.000 km -> 76.200 km
    private fun plandanBakim(aracId: Long, plan: BakimPlani, bazKm: Int, bazTarih: LocalDate, ilkKez: Boolean): Bakim? {
        val sonKm = plan.herKm?.let { aralik -> if (ilkKez) (bazKm / aralik + 1) * aralik else bazKm + aralik }
        val sonTarih = plan.herAy?.let { bazTarih.plusMonths(it.toLong()) }
        if (sonKm == null && sonTarih == null) return null
        return Bakim(0, aracId, plan.islem, sonTarih, sonKm, planId = plan.id)
    }

    // ---------------- Parça ömürleri ----------------

    // Parçanın yaklaşan değişimini baştan kurar. Parça eklenince, güncellenince, sökülünce çağrılır.
    suspend fun parcaninBakiminiKur(db: Veritabani, parca: Parca) {
        db.bakimlar().parcaninYaklasaniniSil(parca.id)
        parcadanBakim(parca, parca.takildigiKm, parca.takilmaTarihi)?.let { db.bakimlar().yaklasanEkle(it) }
    }

    // Takılı ve ömrü girilmiş parça için bir sonraki değişim.
    // "Araçla geldi" parçalarda takıldığı km/tarih bilinmediği için hesaplanamaz.
    private fun parcadanBakim(parca: Parca, bazKm: Int?, bazTarih: LocalDate?): Bakim? {
        if (!parca.takili) return null
        val sonKm = if (parca.omurKm != null && bazKm != null) bazKm + parca.omurKm else null
        val sonTarih = if (parca.omurAy != null && bazTarih != null) bazTarih.plusMonths(parca.omurAy.toLong()) else null
        if (sonKm == null && sonTarih == null) return null
        return Bakim(0, parca.aracId, "${parca.ad} değişimi", sonTarih, sonKm, parcaId = parca.id)
    }

    // ---------------- Tamamlandı ----------------

    // Bakım yapılınca bir sonrakini hesaplar (plan ya da parça ömründen). Elle girilmiş bakımlarda null.
    // degistirildi: genel kontrollerde kullanıcı "Değiştirildi" dediyse takip sıfırlanır; "Kontrol edildi"de
    // takip sürer ve kontrol sayısı artar (üst sınır geçilince kartta servis uyarısı çıkar).
    suspend fun sonraki(db: Veritabani, bakim: Bakim, yapildigiKm: Int, yapildigiTarih: LocalDate,
                        degistirildi: Boolean = false): Bakim? {
        bakim.planId?.let { id ->
            val plan = db.katalog().bakimPlani(id) ?: return null
            return plandanBakim(bakim.aracId, plan, yapildigiKm, yapildigiTarih, ilkKez = false)
        }
        bakim.sanzimanId?.let { id ->
            val s = db.katalog().sanziman(id) ?: return null
            return sanzimandanBakim(bakim.aracId, s, yapildigiKm, yapildigiTarih, ilkKez = false)
        }
        bakim.genelId?.let { id ->
            val g = GenelBakimlar.bul(id) ?: return null
            return if (degistirildi)
                genelden(bakim.aracId, g, yapildigiKm, yapildigiTarih, yapildigiKm, yapildigiTarih, 0, ilkKez = false)
            else
                genelden(bakim.aracId, g, yapildigiKm, yapildigiTarih,
                    takipKm = bakim.takipKm ?: yapildigiKm, takipTarihi = bakim.takipTarihi ?: yapildigiTarih,
                    kontrolSayisi = bakim.kontrolSayisi + 1, ilkKez = false)
        }
        bakim.parcaId?.let { id ->
            val parca = db.parcalar().parca(id) ?: return null
            return parcadanBakim(parca, yapildigiKm, yapildigiTarih)
        }
        return null
    }
}
