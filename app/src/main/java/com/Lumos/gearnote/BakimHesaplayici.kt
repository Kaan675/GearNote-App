package com.Lumos.gearnote

import java.time.LocalDate

// Yaklaşan bakımları otomatik hesaplar:
//  - Kitapçıktaki bakım planlarından (her X km / her Y ayda bir)
//  - Parçaların değişim ömründen (Parça Ekle formundaki "Her ... km / Her ... ay")
// Son km ve son tarihten hangisi önce gelirse o geçerlidir.
object BakimHesaplayici {

    // ---------------- Kitapçık planları ----------------

    // Aracın kitapçık planlarından gelen yaklaşan bakımlarını baştan kurar.
    // Araç eklenince ve aracın kasası/motoru değişince çağrılır.
    suspend fun aracinPlanlariniKur(db: Veritabani, aracId: Long) {
        val arac = db.araclar().kayit(aracId) ?: return
        db.bakimlar().planliYaklasanlariSil(aracId)
        val kasaId = arac.kasaId ?: return // Katalogda kasa bilgisi yok: otomatik bakım yok

        // Motor bilinmiyorsa sadece bütün motorlar için geçerli planlar (motor_id boş olanlar) gelir
        val planlar = db.katalog().bakimPlanlari(kasaId, arac.motorId)
        val bugun = LocalDate.now()
        val bakimlar = planlar.mapNotNull { plan -> plandanBakim(aracId, plan, arac.km, bugun, ilkKez = true) }
        db.bakimlar().yaklasanlariEkle(bakimlar)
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
    suspend fun sonraki(db: Veritabani, bakim: Bakim, yapildigiKm: Int, yapildigiTarih: LocalDate): Bakim? {
        bakim.planId?.let { id ->
            val plan = db.katalog().bakimPlani(id) ?: return null
            return plandanBakim(bakim.aracId, plan, yapildigiKm, yapildigiTarih, ilkKez = false)
        }
        bakim.parcaId?.let { id ->
            val parca = db.parcalar().parca(id) ?: return null
            return parcadanBakim(parca, yapildigiKm, yapildigiTarih)
        }
        return null
    }
}
